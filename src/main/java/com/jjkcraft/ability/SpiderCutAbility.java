package com.jjkcraft.ability;

import com.jjkcraft.combat.CuttingDashManager;
import com.jjkcraft.combat.HitstunManager;
import com.jjkcraft.combat.SukunaM1Timing;
import com.jjkcraft.effect.SpiderCutStunEffect;
import com.jjkcraft.mixin.EntityInvulnerabilityAccessor;
import com.jjkcraft.network.SukunaM1ImpactPayload;
import com.jjkcraft.parameter.SukunaParameters;
import com.jjkcraft.sound.ModSounds;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

public final class SpiderCutAbility {
	public static final double HALF_SIZE = SukunaParameters.SPIDER_CUT_HALF_SIZE; // 6x6 blocs
	public static final float DAMAGE = SukunaParameters.SPIDER_CUT_DAMAGE;       // 4 points de dégâts
	public static final int STUN_TICKS = SukunaParameters.SPIDER_CUT_STUN_TICKS; // 0,5 seconde (10 ticks)

	// Séparation stricte des 5 phases (20 TPS)
	public static final int TICK_STOMP_IMPACT = 6;
	public static final int TICK_TELEGRAPH_START = 17;
	public static final int TICK_GUILLOTINE_TRIGGER = 19;
	public static final int TICK_PHASE5_DISSIPATE = 25;
	public static final int TOTAL_TICKS = SukunaParameters.SPIDER_CUT_TOTAL_TICKS;

	/** Index d'animation (canal M1 de Sukuna) : juste après Cutting Dash (5). */
	public static final int ANIM_SPIDER_CUT = SukunaM1Timing.COMBO_LENGTH + 2;

	private Vec3 origin;
	private final Set<UUID> hitEntities = new HashSet<>();
	private int tick = 0;
	private boolean finished = false;

	public SpiderCutAbility(Vec3 origin) {
		this.origin = origin;
	}

	public void setOrigin(Vec3 origin) {
		this.origin = origin;
	}

	public boolean isFinished() {
		return finished;
	}

	public int getTick() {
		return tick;
	}

	public void onServerTick(ServerLevel level, LivingEntity sukuna) {
		if (finished) return;

		// Phase 1 : Impact violent du pied au sol
		if (tick == TICK_STOMP_IMPACT) {
			level.playSound(
				null, origin.x, origin.y, origin.z,
				SoundEvents.DEEPSLATE_BREAK, SoundSource.PLAYERS, 1.3F, 0.65F
			);
			level.playSound(
				null, origin.x, origin.y, origin.z,
				ModSounds.SUKUNA_HIT_HEAVY, SoundSource.PLAYERS, 0.85F, 0.72F
			);
			level.sendParticles(
				ParticleTypes.SMOKE,
				origin.x, origin.y + 0.08, origin.z,
				24, 0.55, 0.05, 0.55, 0.07
			);
			level.sendParticles(
				ParticleTypes.CAMPFIRE_COSY_SMOKE,
				origin.x, origin.y + 0.06, origin.z,
				10, 0.45, 0.03, 0.45, 0.02
			);
		}

		// Phase 2 (ticks 6..17) : la toile est uniquement au sol côté client (aucune lame !)

		// Phase 3 & 4 : Jaillissement des guillotines verticales + dégâts uniques dans 6x6
		if (tick == TICK_GUILLOTINE_TRIGGER) {
			level.playSound(
				null, origin.x, origin.y, origin.z,
				SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.4F, 0.70F
			);
			level.playSound(
				null, origin.x, origin.y, origin.z,
				ModSounds.SUKUNA_SWING_FINISHER, SoundSource.PLAYERS, 1.05F, 0.85F
			);
			level.sendParticles(
				ParticleTypes.CRIT,
				origin.x, origin.y + 0.85, origin.z,
				28, 2.2, 0.9, 2.2, 0.25
			);

			AABB zone = new AABB(
				origin.x - HALF_SIZE, origin.y - 0.5, origin.z - HALF_SIZE,
				origin.x + HALF_SIZE, origin.y + 3.0, origin.z + HALF_SIZE
			);

			boolean hitAny = false;
			DamageSource source = sukuna instanceof ServerPlayer sp
				? level.damageSources().playerAttack(sp)
				: level.damageSources().mobAttack(sukuna);

			for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, zone)) {
				if (target == sukuna || !target.isAlive() || target.isSpectator()) continue;
				if (!hitEntities.add(target.getUUID())) continue;

				((EntityInvulnerabilityAccessor) target).jjkcraft$setInvulnerableTime(0);
				if (!target.hurtServer(level, source, DAMAGE)) continue;

				hitAny = true;
				Vec3 c = target.position().add(0.0, target.getBbHeight() * 0.55, 0.0);
				level.sendParticles(ParticleTypes.SWEEP_ATTACK, c.x, c.y, c.z, 1, 0.0, 0.0, 0.0, 0.0);

				if (!CuttingDashManager.hasSuperArmor(target)) {
					if (SpiderCutStunEffect.HOLDER != null) {
						target.addEffect(new MobEffectInstance(
							SpiderCutStunEffect.HOLDER,
							STUN_TICKS, 0, false, true
						));
					}
					HitstunManager.apply(target, STUN_TICKS, level.getGameTime());
					if (target instanceof ServerPlayer victim) {
						ServerPlayNetworking.send(victim, new SukunaM1ImpactPayload(0.75f));
					}
				}
			}

			if (hitAny && sukuna instanceof ServerPlayer caster) {
				ServerPlayNetworking.send(caster, new SukunaM1ImpactPayload(0.45f));
			}
		}

		tick++;
		if (tick >= TOTAL_TICKS) {
			finished = true;
		}
	}
}
