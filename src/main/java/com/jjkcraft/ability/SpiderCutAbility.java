package com.jjkcraft.ability;

import com.jjkcraft.combat.CuttingDashManager;
import com.jjkcraft.combat.HitstunManager;
import com.jjkcraft.combat.SukunaM1Timing;
import com.jjkcraft.effect.SpiderCutStunEffect;
import com.jjkcraft.mixin.EntityInvulnerabilityAccessor;
import com.jjkcraft.parameter.SukunaParameters;
import com.jjkcraft.sound.ModSounds;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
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
	public static final double HALF_SIZE = SukunaParameters.SPIDER_CUT_HALF_SIZE; // 12x12 blocs (6.0)
	public static final float DAMAGE = SukunaParameters.SPIDER_CUT_DAMAGE;
	public static final int STUN_TICKS = SukunaParameters.SPIDER_CUT_STUN_TICKS;

	// Séquence anime combat (20 TPS) : 0..4 stomp, 4..10 toile 12x12, 10..12 tension, 12..20 guillotine, 18..24 dissipation
	public static final int TICK_STOMP_IMPACT = 4;
	public static final int TICK_TELEGRAPH_START = 10;
	public static final int TICK_GUILLOTINE_TRIGGER = 12;
	public static final int TICK_PHASE5_DISSIPATE = 18;
	public static final int TOTAL_TICKS = SukunaParameters.SPIDER_CUT_TOTAL_TICKS;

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

	public boolean isFinished() { return finished; }
	public int getTick() { return tick; }

	public void onServerTick(ServerLevel level, LivingEntity sukuna) {
		if (finished) return;

		// Phase 1 : Stomp sec au sol + tension de la toile 12x12
		if (tick == TICK_STOMP_IMPACT) {
			level.playSound(null, origin.x, origin.y, origin.z,
				ModSounds.SPIDER_CUT_STOMP, SoundSource.PLAYERS, 1.25F, 1.0F);
			level.playSound(null, origin.x, origin.y, origin.z,
				ModSounds.SPIDER_CUT_WEB, SoundSource.PLAYERS, 0.95F, 1.02F);
			level.sendParticles(ParticleTypes.SMOKE, origin.x, origin.y + 0.08, origin.z, 18, 0.85, 0.05, 0.85, 0.06);
		}

		// Phase 4 : Rupture Guillotine verticale sur toute la zone 12x12 (sans impact frame écran)
		if (tick == TICK_GUILLOTINE_TRIGGER) {
			level.playSound(null, origin.x, origin.y, origin.z,
				ModSounds.SPIDER_CUT_GUILLOTINE, SoundSource.PLAYERS, 1.35F, 1.0F);

			level.sendParticles(ParticleTypes.CRIT, origin.x, origin.y + 1.2, origin.z, 40, 4.2, 1.4, 4.2, 0.30);
			level.sendParticles(ParticleTypes.ELECTRIC_SPARK, origin.x, origin.y + 1.0, origin.z, 24, 4.4, 1.2, 4.4, 0.12);

			AABB zone = new AABB(
				origin.x - HALF_SIZE, origin.y - 0.75, origin.z - HALF_SIZE,
				origin.x + HALF_SIZE, origin.y + 3.85, origin.z + HALF_SIZE
			);

			DamageSource source = sukuna instanceof ServerPlayer sp
				? level.damageSources().playerAttack(sp)
				: level.damageSources().mobAttack(sukuna);

			for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, zone)) {
				if (target == sukuna || !target.isAlive() || target.isSpectator()) continue;
				if (!hitEntities.add(target.getUUID())) continue;

				((EntityInvulnerabilityAccessor) target).jjkcraft$setInvulnerableTime(0);
				if (!target.hurtServer(level, source, DAMAGE)) continue;

				Vec3 c = target.position().add(0.0, target.getBbHeight() * 0.55, 0.0);
				level.playSound(null, c.x, c.y, c.z, ModSounds.SPIDER_CUT_HIT, SoundSource.PLAYERS, 0.95F, 1.0F);
				level.sendParticles(ParticleTypes.SWEEP_ATTACK, c.x, c.y, c.z, 2, 0.2, 0.2, 0.2, 0.0);
				level.sendParticles(ParticleTypes.ELECTRIC_SPARK, c.x, c.y, c.z, 12, 0.3, 0.4, 0.3, 0.25);

				if (!CuttingDashManager.hasSuperArmor(target)) {
					if (SpiderCutStunEffect.HOLDER != null) {
						target.addEffect(new MobEffectInstance(
							SpiderCutStunEffect.HOLDER, STUN_TICKS, 0, false, true));
					}
					HitstunManager.apply(target, STUN_TICKS, level.getGameTime());
				}
			}
		}

		tick++;
		if (tick >= TOTAL_TICKS) {
			finished = true;
		}
	}
}