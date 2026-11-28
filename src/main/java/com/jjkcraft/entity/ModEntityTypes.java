package com.jjkcraft.entity;

import com.jjkcraft.JjkcraftMod;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;

public final class ModEntityTypes {
	public static final ResourceKey<EntityType<?>> BLUE_ORB_KEY = ResourceKey.create(
		Registries.ENTITY_TYPE,
		JjkcraftMod.id("blueorb")
	);

	public static final ResourceKey<EntityType<?>> RED_ORB_KEY = ResourceKey.create(
		Registries.ENTITY_TYPE,
		JjkcraftMod.id("redorb")
	);

	public static final EntityType<BlueOrbEntity> BLUE_ORB = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		BLUE_ORB_KEY,
		EntityType.Builder.<BlueOrbEntity>of(BlueOrbEntity::new, MobCategory.MISC)
			.sized(0.85f, 0.85f)
			.fireImmune()
			.clientTrackingRange(16)
			.updateInterval(1)
			.build(BLUE_ORB_KEY)
	);

	public static final EntityType<RedOrbEntity> RED_ORB = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		RED_ORB_KEY,
		EntityType.Builder.<RedOrbEntity>of(RedOrbEntity::new, MobCategory.MISC)
			.sized(0.75f, 0.75f)
			.fireImmune()
			.clientTrackingRange(16)
			.updateInterval(1)
			.build(RED_ORB_KEY)
	);

	private ModEntityTypes() {
	}

	public static void initialize() {
	}
}
