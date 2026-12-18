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
	public static final ResourceKey<EntityType<?>> HOLLOW_PURPLE_KEY = ResourceKey.create(
		Registries.ENTITY_TYPE,
		JjkcraftMod.id("hollow_purple")
	);
	public static final ResourceKey<EntityType<?>> SUKUNA_SLASH_KEY = ResourceKey.create(Registries.ENTITY_TYPE, JjkcraftMod.id("sukuna_slash"));
	public static final ResourceKey<EntityType<?>> SEVERED_CORPSE_KEY = ResourceKey.create(Registries.ENTITY_TYPE, JjkcraftMod.id("severed_corpse"));
	public static final ResourceKey<EntityType<?>> SLICED_BLOCK_KEY = ResourceKey.create(Registries.ENTITY_TYPE, JjkcraftMod.id("sliced_block"));
	public static final ResourceKey<EntityType<?>> GASHED_BLOCK_KEY = ResourceKey.create(Registries.ENTITY_TYPE, JjkcraftMod.id("gashed_block"));
	public static final ResourceKey<EntityType<?>> DOMAIN_EXPANSION_KEY = ResourceKey.create(
		Registries.ENTITY_TYPE,
		JjkcraftMod.id("domain_expansion")
	);
	public static final ResourceKey<EntityType<?>> MALEVOLENT_SHRINE_KEY = ResourceKey.create(
		Registries.ENTITY_TYPE,
		JjkcraftMod.id("malevolent_shrine")
	);
	public static final ResourceKey<EntityType<?>> SUKUNA_DOMAIN_SLASH_KEY = ResourceKey.create(
		Registries.ENTITY_TYPE,
		JjkcraftMod.id("sukuna_domain_slash")
	);
	public static final ResourceKey<EntityType<?>> EAGLE_FEATHER_KEY = ResourceKey.create(
		Registries.ENTITY_TYPE,
		JjkcraftMod.id("eagle_feather")
	);
	public static final ResourceKey<EntityType<?>> EAGLE_VFX_KEY = ResourceKey.create(
		Registries.ENTITY_TYPE,
		JjkcraftMod.id("eagle_vfx")
	);

	public static final ResourceKey<EntityType<?>> CUTTING_DASH_FX_KEY = ResourceKey.create(
		Registries.ENTITY_TYPE,
		JjkcraftMod.id("cutting_dash_fx")
	);
	public static final ResourceKey<EntityType<?>> SPIDER_CUT_FX_KEY = ResourceKey.create(
		Registries.ENTITY_TYPE,
		JjkcraftMod.id("spider_cut_fx")
	);
	public static final ResourceKey<EntityType<?>> FUGA_ARROW_KEY = ResourceKey.create(
		Registries.ENTITY_TYPE,
		JjkcraftMod.id("fuga_arrow")
	);
	public static final ResourceKey<EntityType<?>> BLACK_KNIFE_CONE_KEY = ResourceKey.create(
		Registries.ENTITY_TYPE,
		JjkcraftMod.id("black_knife_cone")
	);
	public static final ResourceKey<EntityType<?>> BLACK_KNIFE_STAR_KEY = ResourceKey.create(
		Registries.ENTITY_TYPE,
		JjkcraftMod.id("black_knife_star")
	);
	public static final ResourceKey<EntityType<?>> BLACK_KNIFE_SHARD_KEY = ResourceKey.create(
		Registries.ENTITY_TYPE,
		JjkcraftMod.id("black_knife_shard")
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

	public static final EntityType<HollowPurpleEntity> HOLLOW_PURPLE = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		HOLLOW_PURPLE_KEY,
		EntityType.Builder.<HollowPurpleEntity>of(HollowPurpleEntity::new, MobCategory.MISC)
			.sized(4.6f, 3.0f)
			.fireImmune()
			.clientTrackingRange(24)
			.updateInterval(1)
			.build(HOLLOW_PURPLE_KEY)
	);

	public static final EntityType<DomainExpansionEntity> DOMAIN_EXPANSION = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		DOMAIN_EXPANSION_KEY,
		EntityType.Builder.<DomainExpansionEntity>of(DomainExpansionEntity::new, MobCategory.MISC)
			.sized(1.0f, 1.0f)
			.fireImmune()
			.clientTrackingRange(32)
			.updateInterval(1)
			.build(DOMAIN_EXPANSION_KEY)
	);

	public static final EntityType<SukunaSlashEntity> SUKUNA_SLASH = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		SUKUNA_SLASH_KEY,
		EntityType.Builder.<SukunaSlashEntity>of(SukunaSlashEntity::new, MobCategory.MISC)
			.sized(2.6f, 2.6f)
			.fireImmune()
			.clientTrackingRange(24)
			.updateInterval(1)
			.build(SUKUNA_SLASH_KEY)
	);

	public static final EntityType<SeveredCorpseEntity> SEVERED_CORPSE = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		SEVERED_CORPSE_KEY,
		EntityType.Builder.<SeveredCorpseEntity>of(SeveredCorpseEntity::new, MobCategory.MISC)
			.sized(0.8f, 0.6f)
			.fireImmune()
			.clientTrackingRange(16)
			.updateInterval(1)
			.build(SEVERED_CORPSE_KEY)
	);

	public static final EntityType<SlicedBlockEntity> SLICED_BLOCK = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		SLICED_BLOCK_KEY,
		EntityType.Builder.<SlicedBlockEntity>of(SlicedBlockEntity::new, MobCategory.MISC)
			.sized(1.0f, 1.0f)
			.fireImmune()
			.clientTrackingRange(24)
			.updateInterval(1)
			.build(SLICED_BLOCK_KEY)
	);

	public static final EntityType<GashedBlockEntity> GASHED_BLOCK = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		GASHED_BLOCK_KEY,
		EntityType.Builder.<GashedBlockEntity>of(GashedBlockEntity::new, MobCategory.MISC)
			.sized(1.0f, 1.0f)
			.fireImmune()
			.clientTrackingRange(24)
			.updateInterval(1)
			.build(GASHED_BLOCK_KEY)
	);

	public static final EntityType<MalevolentShrineEntity> MALEVOLENT_SHRINE = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		MALEVOLENT_SHRINE_KEY,
		EntityType.Builder.<MalevolentShrineEntity>of(MalevolentShrineEntity::new, MobCategory.MISC)
			.sized(8.0f, 14.0f)
			.fireImmune()
			.clientTrackingRange(64)
			.updateInterval(1)
			.build(MALEVOLENT_SHRINE_KEY)
	);

	public static final EntityType<SukunaDomainSlashEntity> SUKUNA_DOMAIN_SLASH = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		SUKUNA_DOMAIN_SLASH_KEY,
		EntityType.Builder.<SukunaDomainSlashEntity>of(SukunaDomainSlashEntity::new, MobCategory.MISC)
			.sized(2.5f, 2.5f)
			.fireImmune()
			.clientTrackingRange(64)
			.updateInterval(1)
			.build(SUKUNA_DOMAIN_SLASH_KEY)
	);

	public static final EntityType<EagleFeatherEntity> EAGLE_FEATHER = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		EAGLE_FEATHER_KEY,
		EntityType.Builder.<EagleFeatherEntity>of(EagleFeatherEntity::new, MobCategory.MISC)
			.sized(0.45f, 0.45f)
			.fireImmune()
			.clientTrackingRange(24)
			.updateInterval(1)
			.build(EAGLE_FEATHER_KEY)
	);

	public static final EntityType<EagleVfxEntity> EAGLE_VFX = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		EAGLE_VFX_KEY,
		EntityType.Builder.<EagleVfxEntity>of(EagleVfxEntity::new, MobCategory.MISC)
			.sized(1.2f, 1.2f)
			.fireImmune()
			.clientTrackingRange(32)
			.updateInterval(1)
			.build(EAGLE_VFX_KEY)
	);

	public static final EntityType<CuttingDashFxEntity> CUTTING_DASH_FX = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		CUTTING_DASH_FX_KEY,
		EntityType.Builder.<CuttingDashFxEntity>of(CuttingDashFxEntity::new, MobCategory.MISC)
			.sized(1.0f, 1.0f)
			.fireImmune()
			.clientTrackingRange(32)
			.updateInterval(1)
			.build(CUTTING_DASH_FX_KEY)
	);
	public static final EntityType<SpiderCutFxEntity> SPIDER_CUT_FX = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		SPIDER_CUT_FX_KEY,
		EntityType.Builder.<SpiderCutFxEntity>of(SpiderCutFxEntity::new, MobCategory.MISC)
			.sized(1.0f, 1.0f)
			.fireImmune()
			.clientTrackingRange(32)
			.updateInterval(1)
			.build(SPIDER_CUT_FX_KEY)
	);
	public static final EntityType<FugaArrowEntity> FUGA_ARROW = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		FUGA_ARROW_KEY,
		EntityType.Builder.<FugaArrowEntity>of(FugaArrowEntity::new, MobCategory.MISC)
			.sized(0.35f, 0.35f)
			.fireImmune()
			.clientTrackingRange(48)
			.updateInterval(1)
			.build(FUGA_ARROW_KEY)
	);
	public static final EntityType<BlackKnifeConeEntity> BLACK_KNIFE_CONE = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		BLACK_KNIFE_CONE_KEY,
		EntityType.Builder.<BlackKnifeConeEntity>of(BlackKnifeConeEntity::new, MobCategory.MISC)
			.sized(1.0f, 1.0f)
			.fireImmune()
			.clientTrackingRange(64)
			.updateInterval(1)
			.build(BLACK_KNIFE_CONE_KEY)
	);
	public static final EntityType<BlackKnifeStarEntity> BLACK_KNIFE_STAR = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		BLACK_KNIFE_STAR_KEY,
		EntityType.Builder.<BlackKnifeStarEntity>of(BlackKnifeStarEntity::new, MobCategory.MISC)
			.sized(0.85f, 0.85f)
			.fireImmune()
			.clientTrackingRange(64)
			.updateInterval(1)
			.build(BLACK_KNIFE_STAR_KEY)
	);
	public static final EntityType<BlackKnifeShardEntity> BLACK_KNIFE_SHARD = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		BLACK_KNIFE_SHARD_KEY,
		EntityType.Builder.<BlackKnifeShardEntity>of(BlackKnifeShardEntity::new, MobCategory.MISC)
			.sized(0.42f, 0.42f)
			.fireImmune()
			.clientTrackingRange(64)
			.updateInterval(1)
			.build(BLACK_KNIFE_SHARD_KEY)
	);

	private ModEntityTypes() {
	}

	public static void initialize() {
	}
}
