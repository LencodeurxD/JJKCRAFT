package com.jjkcraft.client.render;

import com.jjkcraft.JjkcraftMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class BlockTextureResolver {
	public static final Identifier WHITE_PIXEL = JjkcraftMod.id("textures/entity/severed_white.png");

	public record ResolvedTextures(
		Identifier topTex,
		Identifier bottomTex,
		Identifier sideTex,
		Identifier cutTex,
		boolean tintTop,
		boolean tintAll,
		int fallbackRgb
	) {}

	private static final Map<BlockState, ResolvedTextures> CACHE = new ConcurrentHashMap<>();

	private BlockTextureResolver() {}

	public static ResolvedTextures resolve(BlockState state, BlockPos pos) {
		ResolvedTextures cached = CACHE.get(state);
		if (cached != null) {
			return cached;
		}

		Minecraft mc = Minecraft.getInstance();
		ResourceManager rm = mc.getResourceManager();
		Identifier blockId = BuiltInRegistries.BLOCK.getKey(state.getBlock());
		String ns = blockId.getNamespace();
		String path = blockId.getPath();

		int fallbackRgb = 0xFFFFFF;
		if (mc.level != null) {
			int mapCol = state.getMapColor(mc.level, pos).col;
			if (mapCol != 0) {
				fallbackRgb = mapCol;
			}
		}

		if (state.is(Blocks.GRASS_BLOCK)) {
			Identifier top = firstExisting(rm, ns, "grass_block_top", "grass_block_side");
			Identifier dirt = firstExisting(rm, ns, "dirt");
			ResolvedTextures res = new ResolvedTextures(top, dirt, dirt, dirt, true, false, fallbackRgb);
			CACHE.put(state, res);
			return res;
		}

		if (state.is(Blocks.PODZOL) || state.is(Blocks.MYCELIUM)) {
			Identifier top = firstExisting(rm, ns, path + "_top", path);
			Identifier side = firstExisting(rm, ns, path + "_side", path);
			Identifier dirt = firstExisting(rm, ns, "dirt");
			ResolvedTextures res = new ResolvedTextures(top, dirt, side, dirt, false, false, fallbackRgb);
			CACHE.put(state, res);
			return res;
		}

		if (state.is(Blocks.SNOW_BLOCK) || state.is(Blocks.SNOW)) {
			Identifier snow = firstExisting(rm, ns, "snow", "snow_block");
			ResolvedTextures res = new ResolvedTextures(snow, snow, snow, snow, false, false, fallbackRgb);
			CACHE.put(state, res);
			return res;
		}

		String base = stripVariantSuffix(path);
		Identifier top = firstExisting(rm, ns, path + "_top", path + "_up", path + "_end", path, base + "_top", base + "_planks", base);
		Identifier bottom = firstExisting(rm, ns, path + "_bottom", path + "_down", path + "_end", path, base + "_bottom", base + "_planks", base);
		Identifier side = firstExisting(rm, ns, path + "_side", path + "_front", path, base + "_side", base + "_planks", base);

		if (path.endsWith("_wood") || path.endsWith("_hyphae")) {
			String logName = path.replace("_wood", "_log").replace("_hyphae", "_stem");
			Identifier bark = firstExisting(rm, ns, logName, side.getPath());
			top = bark;
			bottom = bark;
			side = bark;
		}

		boolean tintAll = path.contains("leaves") || path.contains("vine") || path.equals("short_grass") || path.equals("tall_grass") || path.equals("fern");
		ResolvedTextures res = new ResolvedTextures(top, bottom, side, side, false, tintAll, fallbackRgb);
		CACHE.put(state, res);
		return res;
	}

	public static int getTintColor(BlockState state, BlockPos pos) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) {
			return 0xFFFFFF;
		}
		if (state.is(Blocks.SPRUCE_LEAVES)) {
			return 0x619961;
		}
		if (state.is(Blocks.BIRCH_LEAVES)) {
			return 0x80A755;
		}
		if (state.is(Blocks.CHERRY_LEAVES)
				|| state.is(Blocks.AZALEA_LEAVES)
				|| state.is(Blocks.FLOWERING_AZALEA_LEAVES)) {
			return 0xFFFFFF;
		}
		if (state.is(Blocks.GRASS_BLOCK)
				|| state.is(Blocks.SHORT_GRASS)
				|| state.is(Blocks.TALL_GRASS)
				|| state.is(Blocks.FERN)
				|| state.is(Blocks.LARGE_FERN)) {
			int grass = BiomeColors.getAverageGrassColor(mc.level, pos);
			return grass == 0 ? 0x79C05A : (grass & 0xFFFFFF);
		}
		int foliage = BiomeColors.getAverageFoliageColor(mc.level, pos);
		return foliage == 0 ? 0x59AE30 : (foliage & 0xFFFFFF);
	}

	private static String stripVariantSuffix(String path) {
		String[] suffixes = {"_stairs", "_slab", "_wall", "_fence_gate", "_fence", "_pressure_plate", "_button"};
		for (String s : suffixes) {
			if (path.endsWith(s)) {
				return path.substring(0, path.length() - s.length());
			}
		}
		return path;
	}

	private static Identifier firstExisting(ResourceManager rm, String ns, String... names) {
		for (String name : names) {
			if (name == null || name.isEmpty()) {
				continue;
			}
			String texPath = name.startsWith("textures/") ? name : "textures/block/" + name + ".png";
			Identifier id = Identifier.fromNamespaceAndPath(ns, texPath);
			if (rm.getResource(id).isPresent()) {
				return id;
			}
		}
		return WHITE_PIXEL;
	}
}
