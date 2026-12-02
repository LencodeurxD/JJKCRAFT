package com.jjkcraft.client.render;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityType;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class ClientMobRigCache {
	public record CapturedRig(Identifier texture, ModelPart root) {}

	private static final Map<String, CapturedRig> BY_TYPE = new ConcurrentHashMap<>();

	private ClientMobRigCache() {}

	public static void record(EntityType<?> type, Identifier texture, EntityModel<?> model) {
		if (type == null || texture == null || model == null) {
			return;
		}
		ModelPart root = model.root();
		if (root == null) {
			return;
		}
		String key = BuiltInRegistries.ENTITY_TYPE.getKey(type).toString();
		BY_TYPE.put(key, new CapturedRig(texture, root));
	}

	public static CapturedRig get(String mobTypeId) {
		if (mobTypeId == null || mobTypeId.isEmpty()) {
			return null;
		}
		return BY_TYPE.get(mobTypeId);
	}
}
