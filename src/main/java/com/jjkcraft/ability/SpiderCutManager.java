package com.jjkcraft.ability;

import com.jjkcraft.effect.SpiderCutStunEffect;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

/**
 * Gestionnaire serveur prêt à brancher sur le Pouvoir 3 de Sukuna (Minecraft 26.3).
 * 1) Appeler SpiderCutManager.register() dans ModInitializer.onInitialize()
 * 2) Appeler SpiderCutManager.trigger(serverLevel, sukuna) lors du Pouvoir 3
 */
public final class SpiderCutManager {
    private static final List<ActiveCast> ACTIVE_CASTS = new ArrayList<>();
    private static boolean registered = false;

    private record ActiveCast(ServerLevel level, UUID casterId, SpiderCutAbility ability) {}

    public static void register() {
        if (registered) return;
        registered = true;

        if (SpiderCutStunEffect.HOLDER == null) {
            SpiderCutStunEffect.HOLDER = Registry.registerForHolder(
                BuiltInRegistries.MOB_EFFECT,
                Identifier.fromNamespaceAndPath("jjkcraft", "spider_cut_stun"),
                new SpiderCutStunEffect()
            );
        }

        ServerTickEvents.END_LEVEL_TICK.register(SpiderCutManager::tickLevel);
    }

    public static void trigger(ServerLevel level, LivingEntity sukuna) {
        ACTIVE_CASTS.add(new ActiveCast(level, sukuna.getUUID(), new SpiderCutAbility(sukuna.position())));
    }

    private static void tickLevel(ServerLevel level) {
        if (ACTIVE_CASTS.isEmpty()) return;

        Iterator<ActiveCast> it = ACTIVE_CASTS.iterator();
        while (it.hasNext()) {
            ActiveCast cast = it.next();
            if (cast.level() != level) continue;

            Entity entity = level.getEntity(cast.casterId());
            if (!(entity instanceof LivingEntity sukuna) || !sukuna.isAlive()) {
                it.remove();
                continue;
            }

            cast.ability().onServerTick(level, sukuna);
            if (cast.ability().isFinished()) {
                it.remove();
            }
        }
    }
}
