package com.jjkcraft.client.combat;

import com.jjkcraft.network.GojoSkillAnimPayload;
import com.jjkcraft.spell.GojoSkillManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * État client synchronisé pour les animations 1P/3P, les images rémanentes,
 * le faisceau de Blue: Grasp et le tremblement de caméra des 8 techniques Gojo.
 */
public final class ClientGojoActionState {
	private static final DustParticleOptions FLASH_BLUE_DUST = new DustParticleOptions(0x7DD3FC, 1.35f);
	private static final DustParticleOptions FLASH_WHITE_DUST = new DustParticleOptions(0xFFFFFF, 1.15f);
	private static final DustParticleOptions GRASP_TETHER_DUST = new DustParticleOptions(0x38BDF8, 1.15f);

	public static final class GojoAnimState {
		public int skillId;
		public int phase;
		public int ageTicks;
		public int totalTicks;
		public int targetEntityId;
		public Vec3 origin = Vec3.ZERO;
		public Vec3 dir = new Vec3(0.0, 0.0, 1.0);
		public int ticksSinceSync = 0;

		public float smoothAge(float partialTick) {
			return Math.max(0.0f, this.ageTicks + this.ticksSinceSync + partialTick);
		}

		public float progress(float partialTick) {
			if (this.totalTicks <= 0) {
				return 0.0f;
			}
			return Mth.clamp(smoothAge(partialTick) / (float) this.totalTicks, 0.0f, 1.0f);
		}
	}

	private static final Map<Integer, GojoAnimState> STATES = new ConcurrentHashMap<>();
	private static float cameraShakeStrength = 0.0f;
	private static int shakeTicks = 0;

	private ClientGojoActionState() {}

	public static void onPayload(GojoSkillAnimPayload p) {
		if (p.skillId() <= 0 || (p.skillId() == GojoSkillManager.SKILL_UNLIMITED_VOID && p.phase() >= 3)) {
			STATES.remove(p.entityId());
			return;
		}
		GojoAnimState st = STATES.computeIfAbsent(p.entityId(), id -> new GojoAnimState());
		st.skillId = p.skillId();
		st.phase = p.phase();
		st.ageTicks = p.ageTicks();
		st.totalTicks = Math.max(1, p.totalTicks());
		st.targetEntityId = p.targetEntityId();
		st.origin = new Vec3(p.originX(), p.originY(), p.originZ());
		Vec3 d = new Vec3(p.dirX(), p.dirY(), p.dirZ());
		st.dir = d.lengthSqr() > 1.0e-5 ? d.normalize() : new Vec3(0.0, 0.0, 1.0);
		st.ticksSinceSync = 0;

		if (p.shakeStrength() > 0.01f) {
			Minecraft mc = Minecraft.getInstance();
			if (mc != null && mc.player != null) {
				double dist = mc.player.getId() == p.entityId()
					? 0.0
					: mc.player.position().distanceTo(st.origin);
				if (dist <= 26.0) {
					float atten = (float) Mth.clamp(1.0 - dist / 28.0, 0.15, 1.0);
					cameraShakeStrength = Math.max(cameraShakeStrength, p.shakeStrength() * atten);
				}
			}
		}
	}

	@Nullable
	public static GojoAnimState get(int entityId) {
		return STATES.get(entityId);
	}

	public static boolean isSkillActive(int entityId, int skillId) {
		GojoAnimState st = STATES.get(entityId);
		return st != null && st.skillId == skillId;
	}

	public static boolean isWalkingSuppressed(int entityId) {
		GojoAnimState st = STATES.get(entityId);
		return st != null && st.skillId == GojoSkillManager.SKILL_INFINITY_FLASH;
	}

	public static void tick(Minecraft mc) {
		shakeTicks++;
		cameraShakeStrength *= 0.72f;
		if (cameraShakeStrength < 0.01f) {
			cameraShakeStrength = 0.0f;
		}

		ClientLevel level = mc != null ? mc.level : null;
		STATES.entrySet().removeIf(entry -> {
			GojoAnimState st = entry.getValue();
			st.ticksSinceSync++;
			if (st.ageTicks + st.ticksSinceSync > st.totalTicks + 12) {
				return true;
			}
			if (level != null) {
				Entity caster = level.getEntity(entry.getKey());
				if (caster == null || !caster.isAlive()) {
					return true;
				}
				spawnClientAmbientEffects(level, caster, st);
			}
			return false;
		});
	}

	private static void spawnClientAmbientEffects(ClientLevel level, Entity caster, GojoAnimState st) {
		if (st.skillId == GojoSkillManager.SKILL_INFINITY_FLASH) {
			Vec3 dest = caster.position().add(0.0, caster.getBbHeight() * 0.5, 0.0);
			if (st.phase == 1) {
				Vec3 orig = st.origin.add(0.0, caster.getBbHeight() * 0.5, 0.0);
				for (int i = 0; i < 6; i++) {
					double k = (i + 0.4) / 6.0;
					Vec3 p = orig.lerp(dest, k);
					level.addParticle(FLASH_BLUE_DUST, p.x, p.y, p.z, 0.0, 0.015, 0.0);
					if (i % 2 == 0) {
						level.addParticle(FLASH_WHITE_DUST, p.x, p.y + 0.18, p.z, 0.0, 0.025, 0.0);
					}
				}
				// Lignes de vitesse convergentes autour de la trajectoire
				for (int j = 0; j < 4; j++) {
					double ang = (st.ticksSinceSync + j * 1.57) * 0.85;
					double r = 1.45;
					Vec3 start = dest.add(Math.cos(ang) * r, (j % 2 == 0 ? 0.35 : -0.25), Math.sin(ang) * r);
					Vec3 vel = dest.subtract(start).scale(0.28);
					level.addParticle(FLASH_BLUE_DUST, start.x, start.y, start.z, vel.x, vel.y, vel.z);
				}
			} else if (st.phase == 2 && st.ticksSinceSync <= 2) {
				// Onde de distorsion spatiale à l'arrivée
				for (int k = 0; k < 10; k++) {
					double ang = (Math.PI * 2.0 * k) / 10.0;
					double rx = Math.cos(ang) * 0.95;
					double rz = Math.sin(ang) * 0.95;
					level.addParticle(k % 2 == 0 ? FLASH_WHITE_DUST : FLASH_BLUE_DUST,
						dest.x + rx, dest.y, dest.z + rz, rx * 0.06, 0.02, rz * 0.06);
				}
			}
		} else if (st.skillId == GojoSkillManager.SKILL_BLUE_GRASP && (st.phase == 1 || st.phase == 2) && st.targetEntityId >= 0) {
			Entity target = level.getEntity(st.targetEntityId);
			if (target != null && target.isAlive()) {
				Vec3 hand = caster.getEyePosition().add(caster.getLookAngle().scale(0.85)).subtract(0.0, 0.25, 0.0);
				Vec3 tgt = target.position().add(0.0, target.getBbHeight() * 0.55, 0.0);
				for (int i = 1; i <= 5; i++) {
					Vec3 p = hand.lerp(tgt, i / 6.0);
					level.addParticle(GRASP_TETHER_DUST, p.x, p.y, p.z, 0.0, 0.0, 0.0);
				}
			}
		}
	}

	/** Ajoute une secousse de camera (utilisee aussi par les impacts de M1 de Sukuna). */
	public static void addCameraShake(float strength) {
		if (strength > 0.0f) {
			cameraShakeStrength = Math.max(cameraShakeStrength, strength);
		}
	}

	public static float getCameraShakeYaw(float partialTick) {
		if (cameraShakeStrength <= 0.005f) {
			return 0.0f;
		}
		float t = shakeTicks + partialTick;
		return Mth.sin(t * 2.4f) * cameraShakeStrength * 2.6f;
	}

	public static float getCameraShakePitch(float partialTick) {
		if (cameraShakeStrength <= 0.005f) {
			return 0.0f;
		}
		float t = shakeTicks + partialTick;
		return Mth.cos(t * 3.1f) * cameraShakeStrength * 2.1f;
	}

	public static void reset() {
		STATES.clear();
		cameraShakeStrength = 0.0f;
		shakeTicks = 0;
	}
}
