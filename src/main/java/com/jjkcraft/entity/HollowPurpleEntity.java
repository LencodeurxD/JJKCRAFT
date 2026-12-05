package com.jjkcraft.entity;

import com.jjkcraft.network.ImpactFramePayload;
import com.jjkcraft.sound.ModSounds;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;

public class HollowPurpleEntity extends Entity implements SpellOrb {
	public static final int PHASE_IDLE = 0;
	public static final int PHASE_HOLD_RED = 1;
	public static final int PHASE_HOLD_BLUE = 2;
	public static final int PHASE_CONVERGING = 3;
	public static final int PHASE_EMERGING = 4;
	public static final int PHASE_READY_HOLD = 5;
	public static final int PHASE_IMPACT_FREEZE = 6;
	public static final int PHASE_TRAVELING = 7;

	// Tailles comparées aux sorts existants : Sort 2 = 0.58/0.68, Sort 4 = 3.50
	public static final float COMPONENT_SCALE = 1.20f;
	public static final float PURPLE_FINAL_SCALE = 2.40f; // 2x plus grosse que Rouge et Bleue

	public static final int CONVERGE_TICKS = 25;  // ~1.25s lutte des deux infinis
	public static final int EMERGE_TICKS = 28;    // ~1.40s apparition lente et progressive
	public static final int FREEZE_TICKS = 10;    // 0.50 seconde complète d'Impact Frame Freeze au relâchement
	public static final double MAX_TRAVEL_BLOCKS = 100.0;
	public static final double TRAVEL_SPEED_PER_TICK = 2.2; // ~44 blocs/s
	public static final int TUNNEL_HALF_EXTENT = 3; // [-3..+3] => section 7x7 blocs
	public static final double TUNNEL_RADIUS = 3.65; // ~7 blocs de diamètre, sans trous en diagonale
	// 2 = UPDATE_CLIENTS, 16 = UPDATE_KNOWN_SHAPE, 32 = UPDATE_SUPPRESS_DROPS
	private static final int SILENT_ERASE_FLAGS = 2 | 16 | 32;

	private static final EntityDataAccessor<Integer> DATA_PHASE =
		SynchedEntityData.defineId(HollowPurpleEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_PHASE_TICKS =
		SynchedEntityData.defineId(HollowPurpleEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Float> DATA_PURPLE_FORMATION =
		SynchedEntityData.defineId(HollowPurpleEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Integer> DATA_OWNER_ID =
		SynchedEntityData.defineId(HollowPurpleEntity.class, EntityDataSerializers.INT);

	private static final DustParticleOptions PURPLE_DUST = new DustParticleOptions(0xC026D3, 1.5f);
	private static final DustParticleOptions VOID_DUST = new DustParticleOptions(0xE9D5FF, 1.2f);
	private static final DustParticleOptions RED_DUST = new DustParticleOptions(0xFF1E42, 1.2f);
	private static final DustParticleOptions BLUE_DUST = new DustParticleOptions(0x38BDF8, 1.2f);

	@Nullable
	private UUID ownerUuid;
	private Vec3 anchorOrigin = Vec3.ZERO;
	private Vec3 forwardDir = new Vec3(0.0, 0.0, 1.0);
	private Vec3 rightAxis = new Vec3(1.0, 0.0, 0.0);
	private Vec3 upAxis = new Vec3(0.0, 1.0, 0.0);
	private double distanceTraveled = 0.0;
	private int phaseTicks = 0;

	// Horloge locale client sans à-coups réseau (se fige à 0 delta pendant PHASE_IMPACT_FREEZE)
	private int clientPhaseTicks = 0;
	private int clientVisualTicks = 0;
	private int lastClientPhase = PHASE_IDLE;

	public HollowPurpleEntity(EntityType<? extends HollowPurpleEntity> type, Level level) {
		super(type, level);
		this.noPhysics = true;
		this.setNoGravity(true);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(DATA_PHASE, PHASE_IDLE);
		builder.define(DATA_PHASE_TICKS, 0);
		builder.define(DATA_PURPLE_FORMATION, 0.0f);
		builder.define(DATA_OWNER_ID, -1);
	}

	@Override
	@Nullable
	public UUID getOwnerUuid() {
		return this.ownerUuid;
	}

	@Override
	public boolean isSpellMode() {
		return true;
	}

	public int getPhase() { return this.entityData.get(DATA_PHASE); }
	public int getPhaseTicks() { return this.entityData.get(DATA_PHASE_TICKS); }
	public float getPurpleFormation() { return this.entityData.get(DATA_PURPLE_FORMATION); }
	public int getOwnerEntityId() { return this.entityData.get(DATA_OWNER_ID); }
	public int getClientPhaseTicks() { return this.clientPhaseTicks; }
	public int getClientVisualTicks() { return this.clientVisualTicks; }
	public boolean isFusing() { int p = getPhase(); return p == PHASE_CONVERGING || p == PHASE_EMERGING; }
	public boolean isReadyHold() { return getPhase() == PHASE_READY_HOLD; }
	public boolean isFired() { return getPhase() >= PHASE_IMPACT_FREEZE; }

	@Override
	public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
		super.onSyncedDataUpdated(key);
		if (this.level().isClientSide() && DATA_PHASE.equals(key)) {
			int p = getPhase();
			if (p != this.lastClientPhase) {
				this.lastClientPhase = p;
				this.clientPhaseTicks = 0;
			}
		}
	}

	public void initCaster(ServerPlayer owner, boolean leftHeld, boolean rightHeld) {
		this.ownerUuid = owner.getUUID();
		this.entityData.set(DATA_OWNER_ID, owner.getId());
		OrbSafety.track(this);
		updateBasisFromPlayer(owner);
		this.setPos(this.anchorOrigin.x, this.anchorOrigin.y, this.anchorOrigin.z);
		if (leftHeld && rightHeld) {
			enterPhase(PHASE_CONVERGING);
		} else if (leftHeld) {
			enterPhase(PHASE_HOLD_RED);
		} else if (rightHeld) {
			enterPhase(PHASE_HOLD_BLUE);
		}
	}

	public void updateHoldInputs(boolean leftHeld, boolean rightHeld) {
		if (isFusing() || isReadyHold() || isFired()) return;
		if (leftHeld && rightHeld) {
			enterPhase(PHASE_CONVERGING);
		} else if (leftHeld) {
			enterPhase(PHASE_HOLD_RED);
		} else if (rightHeld) {
			enterPhase(PHASE_HOLD_BLUE);
		}
	}

	public void releaseToFire() {
		if (getPhase() != PHASE_READY_HOLD) return;
		enterPhase(PHASE_IMPACT_FREEZE);
		if (this.level() instanceof ServerLevel serverLevel) {
			sendPurpleImpactFrame(serverLevel, this.anchorOrigin, ImpactFramePayload.PHASE_PURPLE_FREEZE);
			serverLevel.playSound(null, this.anchorOrigin.x, this.anchorOrigin.y, this.anchorOrigin.z, ModSounds.HOLLOW_PURPLE_FREEZE, SoundSource.PLAYERS, 1.3f, 1.0f);
		}
	}

	private void enterPhase(int phase) {
		this.phaseTicks = 0;
		this.entityData.set(DATA_PHASE, phase);
		this.entityData.set(DATA_PHASE_TICKS, 0);
		if (this.level() instanceof ServerLevel serverLevel) {
			if (phase == PHASE_CONVERGING) {
				playAtAnchor(serverLevel, ModSounds.HOLLOW_PURPLE_CONVERGE, 1.1f, 1.0f);
			} else if (phase == PHASE_EMERGING) {
				playAtAnchor(serverLevel, ModSounds.HOLLOW_PURPLE_EMERGE, 1.25f, 1.0f);
			}
		}
	}

	private void playAtAnchor(ServerLevel level, net.minecraft.sounds.SoundEvent sound, float volume, float pitch) {
		level.playSound(null, this.anchorOrigin.x, this.anchorOrigin.y, this.anchorOrigin.z, sound, SoundSource.PLAYERS, volume, pitch);
	}

	private void updateBasisFromPlayer(ServerPlayer owner) {
		Vec3 look = owner.getLookAngle().normalize();
		Vec3 worldUp = Math.abs(look.y) < 0.92 ? new Vec3(0, 1, 0) : new Vec3(1, 0, 0);
		Vec3 right = look.cross(worldUp).normalize();
		Vec3 up = right.cross(look).normalize();
		this.forwardDir = look;
		this.rightAxis = right;
		this.upAxis = up;
		this.anchorOrigin = owner.getEyePosition().add(look.scale(2.5)).subtract(0.0, 0.15, 0.0);
	}

	@Override
	public void tick() {
		super.tick();
		if (this.level().isClientSide()) {
			int p = getPhase();
			if (p != this.lastClientPhase) {
				this.lastClientPhase = p;
				this.clientPhaseTicks = 0;
			}
			this.clientPhaseTicks++;
			if (p != PHASE_IMPACT_FREEZE) {
				this.clientVisualTicks++;
			}
			return;
		}
		ServerLevel serverLevel = (ServerLevel) this.level();
		ServerPlayer owner = this.ownerUuid != null ? serverLevel.getServer().getPlayerList().getPlayer(this.ownerUuid) : null;

		int phase = getPhase();
		this.phaseTicks++;
		this.entityData.set(DATA_PHASE_TICKS, this.phaseTicks);

		if (phase < PHASE_IMPACT_FREEZE && owner != null) {
			updateBasisFromPlayer(owner);
			this.setPos(this.anchorOrigin.x, this.anchorOrigin.y, this.anchorOrigin.z);
		}

		switch (phase) {
			case PHASE_HOLD_RED -> {
				Vec3 leftPos = this.anchorOrigin.subtract(this.rightAxis.scale(1.55));
				serverLevel.sendParticles(RED_DUST, leftPos.x, leftPos.y, leftPos.z, 2, 0.25, 0.25, 0.25, 0.02);
			}
			case PHASE_HOLD_BLUE -> {
				Vec3 rightPos = this.anchorOrigin.add(this.rightAxis.scale(1.55));
				serverLevel.sendParticles(BLUE_DUST, rightPos.x, rightPos.y, rightPos.z, 2, 0.25, 0.25, 0.25, 0.02);
			}
			case PHASE_CONVERGING -> {
				float p = Mth.clamp(this.phaseTicks / (float) CONVERGE_TICKS, 0.0f, 1.0f);
				double sep = 1.55 * (1.0 - p);
				Vec3 leftPos = this.anchorOrigin.subtract(this.rightAxis.scale(sep));
				Vec3 rightPos = this.anchorOrigin.add(this.rightAxis.scale(sep));
				serverLevel.sendParticles(RED_DUST, leftPos.x, leftPos.y, leftPos.z, 2, 0.25, 0.25, 0.25, 0.04);
				serverLevel.sendParticles(BLUE_DUST, rightPos.x, rightPos.y, rightPos.z, 2, 0.25, 0.25, 0.25, 0.04);
				serverLevel.sendParticles(ParticleTypes.ELECTRIC_SPARK, this.anchorOrigin.x, this.anchorOrigin.y, this.anchorOrigin.z, 2 + (int) (p * 5.0f), 0.45, 0.45, 0.45, 0.14);

				// Spirales rouges / bleue qui s'enroulent autour de chaque sphère en se resserrant
				double spin = this.phaseTicks * 0.6;
				double armR = 0.3 + 1.2 * (1.0 - p);
				emitRing(serverLevel, RED_DUST, leftPos, this.rightAxis, this.upAxis, armR, 3, spin, 0.0);
				emitRing(serverLevel, BLUE_DUST, rightPos, this.rightAxis, this.upAxis, armR, 3, -spin, 0.0);

				// Étincelles blanches aspirées vers le point de fusion (de plus en plus nombreuses)
				emitInwardBurst(serverLevel, ParticleTypes.END_ROD, this.anchorOrigin, 2.6, 1 + (int) (p * 3.0f), 0.28);

				if (this.phaseTicks >= CONVERGE_TICKS) {
					// Éclair de fusion
					emitRing(serverLevel, ParticleTypes.END_ROD, this.anchorOrigin, this.rightAxis, this.upAxis, 0.5, 36, 0.0, 0.55);
					emitRing(serverLevel, ParticleTypes.WITCH, this.anchorOrigin, this.rightAxis, this.upAxis, 0.5, 24, 0.1, 0.3);
					enterPhase(PHASE_EMERGING);
				}
			}
			case PHASE_EMERGING -> {
				float p = Mth.clamp(this.phaseTicks / (float) EMERGE_TICKS, 0.0f, 1.0f);
				float ease = 1.0f - (float) Math.pow(1.0f - p, 4);
				this.entityData.set(DATA_PURPLE_FORMATION, ease);
				applyDualPushPullWind(serverLevel, this.anchorOrigin, 7.0, false);
				serverLevel.sendParticles(PURPLE_DUST, this.anchorOrigin.x, this.anchorOrigin.y, this.anchorOrigin.z, 4, 0.7, 0.7, 0.7, 0.08);

				// Pulsations d'énergie violette qui s'échappent, énergie blanche qui se condense
				if (this.phaseTicks % 4 == 1) {
					emitRing(serverLevel, ParticleTypes.WITCH, this.anchorOrigin, this.rightAxis, this.upAxis, 0.9, 20, this.phaseTicks * 0.3, 0.14);
				}
				emitRing(serverLevel, PURPLE_DUST, this.anchorOrigin, this.rightAxis, this.upAxis, 0.6 + 1.6 * ease, 4, this.phaseTicks * 0.5, 0.0);
				emitInwardBurst(serverLevel, ParticleTypes.END_ROD, this.anchorOrigin, 3.2, 2, 0.3);

				if (this.phaseTicks >= EMERGE_TICKS) {
					this.entityData.set(DATA_PURPLE_FORMATION, 1.0f);
					// Onde de naissance : anneau à plat + anneau vertical
					emitRing(serverLevel, ParticleTypes.END_ROD, this.anchorOrigin, this.rightAxis, this.upAxis, 0.7, 40, 0.0, 0.5);
					emitRing(serverLevel, ParticleTypes.WITCH, this.anchorOrigin, this.forwardDir, this.upAxis, 0.7, 30, 0.0, 0.32);
					enterPhase(PHASE_READY_HOLD);
					if (owner != null) {
						owner.sendOverlayMessage(net.minecraft.network.chat.Component.translatable("hud.jjkcraft.purple_ready"));
					}
				}
			}
			case PHASE_READY_HOLD -> {
				this.entityData.set(DATA_PURPLE_FORMATION, 1.0f);
				applyDualPushPullWind(serverLevel, this.anchorOrigin, 7.0, false);
				if (this.phaseTicks % 2 == 0) {
					serverLevel.sendParticles(PURPLE_DUST, this.anchorOrigin.x, this.anchorOrigin.y, this.anchorOrigin.z, 3, 0.75, 0.75, 0.75, 0.06);
					serverLevel.sendParticles(VOID_DUST, this.anchorOrigin.x, this.anchorOrigin.y, this.anchorOrigin.z, 2, 0.65, 0.65, 0.65, 0.05);
				}

				// Orbites en sens opposés, dont une inclinée
				double spin = this.phaseTicks * 0.22;
				Vec3 tiltB = this.upAxis.scale(0.5).add(this.forwardDir.scale(0.866));
				emitRing(serverLevel, PURPLE_DUST, this.anchorOrigin, this.rightAxis, this.upAxis, 1.7, 3, spin, 0.0);
				emitRing(serverLevel, VOID_DUST, this.anchorOrigin, this.rightAxis, tiltB, 2.3, 2, -spin * 0.7, 0.0);
				if (this.phaseTicks % 3 == 0) {
					emitInwardBurst(serverLevel, ParticleTypes.END_ROD, this.anchorOrigin, 3.0, 1, 0.22);
				}
				if (this.phaseTicks % 6 == 0) {
					serverLevel.sendParticles(ParticleTypes.ELECTRIC_SPARK, this.anchorOrigin.x, this.anchorOrigin.y, this.anchorOrigin.z, 2, 1.1, 1.1, 1.1, 0.2);
				}

				// Bourdonnement sombre, rejoué toutes les 2 s (recouvrement de 0.25 s dans le fichier)
				if (this.phaseTicks % 40 == 1) {
					playAtAnchor(serverLevel, ModSounds.HOLLOW_PURPLE_READY_LOOP, 0.9f, 1.0f);
				}
			}
			case PHASE_IMPACT_FREEZE -> {
				freezeNearbyEntities(serverLevel, this.anchorOrigin, 18.0);
				if (owner != null) {
					owner.setDeltaMovement(Vec3.ZERO);
					owner.setPos(owner.xo, owner.yo, owner.zo);
				}

				if (this.phaseTicks == 1) {
					// Onde de gel : trois anneaux qui dessinent une sphère
					emitRing(serverLevel, ParticleTypes.END_ROD, this.anchorOrigin, this.rightAxis, this.upAxis, 0.8, 48, 0.0, 0.6);
					emitRing(serverLevel, ParticleTypes.END_ROD, this.anchorOrigin, this.forwardDir, this.upAxis, 0.8, 48, 0.0, 0.6);
					emitRing(serverLevel, ParticleTypes.WITCH, this.anchorOrigin, this.rightAxis, this.forwardDir, 0.8, 48, 0.0, 0.6);
				}
				// Toute l'énergie se contracte vers l'orbe avant le tir
				double gather = Math.max(0.8, 5.0 - this.phaseTicks * 0.4);
				emitInwardBurst(serverLevel, ParticleTypes.END_ROD, this.anchorOrigin, gather, 8, 0.45);
				emitInwardBurst(serverLevel, ParticleTypes.ELECTRIC_SPARK, this.anchorOrigin, gather, 3, 0.35);

				if (this.phaseTicks >= FREEZE_TICKS) {
					this.distanceTraveled = 0.0;
					enterPhase(PHASE_TRAVELING);
					sendPurpleImpactFrame(serverLevel, this.anchorOrigin, ImpactFramePayload.PHASE_PURPLE_BOOM);
					serverLevel.playSound(null, this.anchorOrigin.x, this.anchorOrigin.y, this.anchorOrigin.z, ModSounds.HOLLOW_PURPLE_LAUNCH, SoundSource.PLAYERS, 2.0f, 1.0f);
					serverLevel.sendParticles(ParticleTypes.SONIC_BOOM, this.anchorOrigin.x, this.anchorOrigin.y, this.anchorOrigin.z, 1, 0.0, 0.0, 0.0, 0.0);
					serverLevel.sendParticles(ParticleTypes.EXPLOSION_EMITTER, this.anchorOrigin.x, this.anchorOrigin.y, this.anchorOrigin.z, 1, 0.0, 0.0, 0.0, 0.0);

					// Déflagration : anneaux d'onde de choc dans les deux plans + cône de lumière vers l'avant
					emitRing(serverLevel, ParticleTypes.END_ROD, this.anchorOrigin, this.rightAxis, this.upAxis, 0.6, 48, 0.0, 0.7);
					emitRing(serverLevel, ParticleTypes.WITCH, this.anchorOrigin, this.rightAxis, this.upAxis, 0.6, 40, 0.05, 1.1);
					emitRing(serverLevel, ParticleTypes.ELECTRIC_SPARK, this.anchorOrigin, this.rightAxis, this.upAxis, 0.6, 32, 0.1, 1.6);
					emitRing(serverLevel, ParticleTypes.WITCH, this.anchorOrigin, this.forwardDir, this.upAxis, 0.6, 40, 0.0, 0.8);
					RandomSource rng = serverLevel.getRandom();
					for (int i = 0; i < 45; i++) {
						Vec3 spread = this.rightAxis.scale(rng.nextGaussian() * 0.12).add(this.upAxis.scale(rng.nextGaussian() * 0.12));
						Vec3 v = this.forwardDir.add(spread);
						serverLevel.sendParticles(ParticleTypes.END_ROD, this.anchorOrigin.x, this.anchorOrigin.y, this.anchorOrigin.z, 0, v.x, v.y, v.z, 1.2 + rng.nextDouble() * 0.8);
					}
				}
			}
			case PHASE_TRAVELING -> {
				double prevDist = this.distanceTraveled;
				this.distanceTraveled = Math.min(MAX_TRAVEL_BLOCKS, prevDist + TRAVEL_SPEED_PER_TICK);
				Vec3 pos = this.anchorOrigin.add(this.forwardDir.scale(this.distanceTraveled));
				this.setPos(pos.x, pos.y, pos.z);

				carve7x7TunnelSegment(serverLevel, prevDist, this.distanceTraveled);
				applyDualPushPullWind(serverLevel, pos, 9.5, true);
				damageEntitiesIn7x7(serverLevel, pos);

				serverLevel.sendParticles(PURPLE_DUST, pos.x, pos.y, pos.z, 8, 1.4, 1.4, 1.4, 0.14);
				serverLevel.sendParticles(VOID_DUST, pos.x, pos.y, pos.z, 5, 1.0, 1.0, 1.0, 0.1);
				serverLevel.sendParticles(ParticleTypes.ELECTRIC_SPARK, pos.x, pos.y, pos.z, 6, 1.2, 1.2, 1.2, 0.22);

				// Anneaux d'onde de choc le long du tunnel
				emitRing(serverLevel, ParticleTypes.WITCH, pos, this.rightAxis, this.upAxis, 3.4, 20, this.distanceTraveled * 0.5, 0.16);
				emitRing(serverLevel, ParticleTypes.END_ROD, pos, this.rightAxis, this.upAxis, 1.2, 10, this.distanceTraveled * 0.8, 0.35);

				// Double hélice qui s'enroule autour de la trajectoire
				for (int k = 0; k < 3; k++) {
					double d = prevDist + (this.distanceTraveled - prevDist) * (k / 3.0);
					Vec3 c = this.anchorOrigin.add(this.forwardDir.scale(d));
					emitRing(serverLevel, PURPLE_DUST, c, this.rightAxis, this.upAxis, 2.4, 2, d * 0.9, 0.0);
					emitRing(serverLevel, VOID_DUST, c, this.rightAxis, this.upAxis, 1.6, 2, -d * 0.9, 0.0);
				}

				// Grondement qui accompagne la sphère (fenêtre de 0.4 s rejouée toutes les 4 ticks)
				if (this.phaseTicks % 4 == 1) {
					serverLevel.playSound(null, pos.x, pos.y, pos.z, ModSounds.HOLLOW_PURPLE_TRAVEL, SoundSource.PLAYERS, 1.8f, 1.0f);
				}

				if (this.distanceTraveled >= MAX_TRAVEL_BLOCKS) {
					// Dissipation au bout du tunnel
					emitRing(serverLevel, ParticleTypes.END_ROD, pos, this.rightAxis, this.upAxis, 0.8, 40, 0.0, 0.7);
					emitRing(serverLevel, ParticleTypes.WITCH, pos, this.rightAxis, this.upAxis, 0.8, 30, 0.0, 0.4);
					emitRing(serverLevel, ParticleTypes.WITCH, pos, this.forwardDir, this.upAxis, 0.8, 30, 0.0, 0.4);
					serverLevel.playSound(null, pos.x, pos.y, pos.z, ModSounds.HOLLOW_PURPLE_END, SoundSource.PLAYERS, 1.6f, 1.0f);
					this.discard();
				}
			}
		}
	}

	/**
	* Anneau de particules dans le plan (a, b) autour de center.
	* outwardSpeed != 0 : les particules partent radialement (count = 0 => le décalage sert de vitesse).
	* outwardSpeed == 0 : points fixes (poussière).
	*/
	private static void emitRing(ServerLevel level, ParticleOptions particle, Vec3 center, Vec3 a, Vec3 b,
								double radius, int points, double angleOffset, double outwardSpeed) {
		for (int i = 0; i < points; i++) {
			double ang = angleOffset + (Math.PI * 2.0 * i) / points;
			Vec3 dir = a.scale(Math.cos(ang)).add(b.scale(Math.sin(ang)));
			double px = center.x + dir.x * radius;
			double py = center.y + dir.y * radius;
			double pz = center.z + dir.z * radius;
			if (outwardSpeed != 0.0) {
				level.sendParticles(particle, px, py, pz, 0, dir.x, dir.y, dir.z, outwardSpeed);
			} else {
				level.sendParticles(particle, px, py, pz, 1, 0.0, 0.0, 0.0, 0.0);
			}
		}
	}

	/** Particules apparaissant sur une sphère de rayon donné et filant vers le centre. */
	private static void emitInwardBurst(ServerLevel level, ParticleOptions particle, Vec3 center,
										double radius, int count, double speed) {
		RandomSource rng = level.getRandom();
		for (int i = 0; i < count; i++) {
			Vec3 dir = new Vec3(rng.nextGaussian(), rng.nextGaussian(), rng.nextGaussian());
			double len = dir.length();
			if (len < 1.0e-4) continue;
			dir = dir.scale(1.0 / len);
			level.sendParticles(particle,
				center.x + dir.x * radius, center.y + dir.y * radius, center.z + dir.z * radius,
				0, -dir.x, -dir.y, -dir.z, speed);
		}
	}

	private void carve7x7TunnelSegment(ServerLevel level, double prevDist, double nextDist) {
		Vec3 segStart = this.anchorOrigin.add(this.forwardDir.scale(prevDist));
		Vec3 segEnd = this.anchorOrigin.add(this.forwardDir.scale(nextDist));

		double segDx = segEnd.x - segStart.x;
		double segDy = segEnd.y - segStart.y;
		double segDz = segEnd.z - segStart.z;
		double segLenSqr = segDx * segDx + segDy * segDy + segDz * segDz;
		double radiusSqr = TUNNEL_RADIUS * TUNNEL_RADIUS;

		int minX = Mth.floor(Math.min(segStart.x, segEnd.x) - TUNNEL_RADIUS - 0.5);
		int maxX = Mth.floor(Math.max(segStart.x, segEnd.x) + TUNNEL_RADIUS + 0.5);
		int minY = Math.max(level.getMinY(), Mth.floor(Math.min(segStart.y, segEnd.y) - TUNNEL_RADIUS - 0.5));
		int maxY = Math.min(level.getMaxY() - 1, Mth.floor(Math.max(segStart.y, segEnd.y) + TUNNEL_RADIUS + 0.5));
		int minZ = Mth.floor(Math.min(segStart.z, segEnd.z) - TUNNEL_RADIUS - 0.5);
		int maxZ = Mth.floor(Math.max(segStart.z, segEnd.z) + TUNNEL_RADIUS + 0.5);

		BlockState air = Blocks.AIR.defaultBlockState();
		BlockPos.MutableBlockPos bp = new BlockPos.MutableBlockPos();
		RandomSource rng = level.getRandom();

		for (int bx = minX; bx <= maxX; bx++) {
			for (int bz = minZ; bz <= maxZ; bz++) {
				if (!level.hasChunk(bx >> 4, bz >> 4)) continue;

				double cx = bx + 0.5;
				double cz = bz + 0.5;

				for (int by = minY; by <= maxY; by++) {
					double cy = by + 0.5;

					double t = 0.0;
					if (segLenSqr > 1.0e-9) {
						t = Mth.clamp(
							((cx - segStart.x) * segDx + (cy - segStart.y) * segDy + (cz - segStart.z) * segDz) / segLenSqr,
							0.0,
							1.0
						);
					}

					double px = segStart.x + segDx * t;
					double py = segStart.y + segDy * t;
					double pz = segStart.z + segDz * t;
					double d2 = (cx - px) * (cx - px) + (cy - py) * (cy - py) + (cz - pz) * (cz - pz);
					if (d2 > radiusSqr) continue;

					bp.set(bx, by, bz);
					BlockState state = level.getBlockState(bp);
					if (state.isAir() && state.getFluidState().isEmpty()) continue;
					if (isInvincibleBlock(level, bp, state)) continue;

					if (state.hasBlockEntity()) {
						level.removeBlockEntity(bp);
					}
					level.setBlock(bp, air, SILENT_ERASE_FLAGS);

					if (state.getFluidState().isEmpty() && rng.nextFloat() < 0.06f) {
						level.sendParticles(
							new BlockParticleOption(ParticleTypes.BLOCK, state),
							cx, cy, cz,
							2, 0.25, 0.25, 0.25, 0.12
						);
					}
				}
			}
		}
	}

	private static boolean isInvincibleBlock(ServerLevel level, BlockPos pos, BlockState state) {
		return state.is(Blocks.BEDROCK)
			|| state.is(Blocks.BARRIER)
			|| state.is(Blocks.COMMAND_BLOCK)
			|| state.is(Blocks.CHAIN_COMMAND_BLOCK)
			|| state.is(Blocks.REPEATING_COMMAND_BLOCK)
			|| state.is(Blocks.STRUCTURE_BLOCK)
			|| state.is(Blocks.JIGSAW)
			|| state.is(Blocks.END_PORTAL)
			|| state.is(Blocks.END_PORTAL_FRAME)
			|| state.is(Blocks.END_GATEWAY)
			|| state.is(Blocks.NETHER_PORTAL)
			|| state.is(Blocks.LIGHT)
			|| state.getDestroySpeed(level, pos) < 0.0f;
	}

	private void applyDualPushPullWind(ServerLevel level, Vec3 center, double radius, boolean violent) {
		AABB box = new AABB(center.x - radius, center.y - radius, center.z - radius, center.x + radius, center.y + radius, center.z + radius);
		List<Entity> targets = level.getEntities(this, box, e -> !(e instanceof HollowPurpleEntity) && !e.isSpectator() && !(ownerUuid != null && ownerUuid.equals(e.getUUID())));
		for (Entity e : targets) {
			Vec3 toCenter = center.subtract(e.position());
			double dist = toCenter.length();
			if (dist < 0.2 || dist > radius) continue;
			Vec3 dir = toCenter.scale(1.0 / dist);
			// Extérieur = aspiré; Intérieur (< 3.8b) = repoussé
			double strength = (dist > 3.8 ? 0.36 : -0.82) * (violent ? 1.45 : 0.72);
			e.setDeltaMovement(e.getDeltaMovement().scale(0.6).add(dir.scale(strength)));
		}
	}

	private void freezeNearbyEntities(ServerLevel level, Vec3 center, double radius) {
		AABB box = new AABB(center.x - radius, center.y - radius, center.z - radius, center.x + radius, center.y + radius, center.z + radius);
		for (Entity e : level.getEntities(this, box, ent -> !(ent instanceof HollowPurpleEntity) && !(ownerUuid != null && ownerUuid.equals(ent.getUUID())))) {
			e.setDeltaMovement(Vec3.ZERO);
			e.setPos(e.xo, e.yo, e.zo);
		}
	}

	private void damageEntitiesIn7x7(ServerLevel level, Vec3 center) {
		AABB box = new AABB(center.x - 4.2, center.y - 4.2, center.z - 4.2, center.x + 4.2, center.y + 4.2, center.z + 4.2);
		Entity owner = ownerUuid != null ? level.getEntity(ownerUuid) : null;
		DamageSource ds = level.damageSources().indirectMagic(this, owner);
		for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class, box, e -> e.isAlive() && !(ownerUuid != null && ownerUuid.equals(e.getUUID())))) {
			victim.hurtServer(level, ds, 1000.0f);
		}
	}

	private void sendPurpleImpactFrame(ServerLevel level, Vec3 center, byte phase) {
		for (ServerPlayer player : level.players()) {
			if (player.position().distanceTo(center) <= 48.0) {
				ServerPlayNetworking.send(player, new ImpactFramePayload(1.0f, phase));
			}
		}
	}

	@Override
	public void remove(RemovalReason reason) {
		OrbSafety.untrack(this);
		super.remove(reason);
	}

	@Override public boolean hurtServer(ServerLevel level, DamageSource source, float amount) { return false; }
	@Override protected void readAdditionalSaveData(ValueInput input) {}
	@Override protected void addAdditionalSaveData(ValueOutput output) {}
	@Override public boolean shouldBeSaved() { return false; }
	@Override public boolean shouldRenderAtSqrDistance(double distSqr) { return distSqr < 32768.0; }
}