package com.jjkcraft.ability;

import com.jjkcraft.effect.SpiderCutStunEffect;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

public final class SpiderCutAbility {
    public static final double HALF_SIZE = 3.0; // Zone carrée 6×6 blocs centrée sur Sukuna
    public static final float DAMAGE = 4.0F;    // 4 points de dégâts exacts
    public static final int STUN_TICKS = 10;    // 0,5 seconde d'étourdissement

    // Séparation stricte des 5 phases (en ticks à 20 TPS)
    public static final int TICK_STOMP_IMPACT = 6;
    public static final int TICK_TELEGRAPH_START = 17;
    public static final int TICK_GUILLOTINE_TRIGGER = 19;
    public static final int TICK_PHASE5_DISSIPATE = 25;
    public static final int TOTAL_TICKS = 32;

    private final Vec3 origin;
    private final Set<UUID> hitEntities = new HashSet<>();
    private int tick = 0;
    private boolean finished = false;

    public SpiderCutAbility(Vec3 origin) {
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
            level.sendParticles(
                ParticleTypes.SMOKE,
                origin.x, origin.y + 0.08, origin.z,
                22, 0.45, 0.05, 0.45, 0.06
            );
        }

        // Phase 2 (ticks 6..17) : la toile est uniquement au sol côté client (aucune lame !)

        // Phase 3 & 4 : Jaillissement des guillotines verticales + dégâts uniques dans 6×6
        if (tick == TICK_GUILLOTINE_TRIGGER) {
            level.playSound(
                null, origin.x, origin.y, origin.z,
                SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.4F, 0.7F
            );

            AABB zone = new AABB(
                origin.x - HALF_SIZE, origin.y - 0.5, origin.z - HALF_SIZE,
                origin.x + HALF_SIZE, origin.y + 3.0, origin.z + HALF_SIZE
            );

            for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, zone)) {
                if (target == sukuna) continue;
                // Appliquer une seule fois par activation
                if (!hitEntities.add(target.getUUID())) continue;

                target.hurtServer(level, level.damageSources().mobAttack(sukuna), DAMAGE);
                if (SpiderCutStunEffect.HOLDER != null) {
                    target.addEffect(new MobEffectInstance(
                        SpiderCutStunEffect.HOLDER,
                        STUN_TICKS, 0, false, true
                    ));
                }
            }
        }

        tick++;
        if (tick >= TOTAL_TICKS) {
            finished = true;
        }
    }
}
