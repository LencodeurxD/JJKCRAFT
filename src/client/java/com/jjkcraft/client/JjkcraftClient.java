package com.jjkcraft.client;

import com.jjkcraft.client.render.BlueOrbEntityRenderer;
import com.jjkcraft.client.render.RedOrbEntityRenderer;
import com.jjkcraft.entity.ModEntityTypes;
import net.fabricmc.api.ClientModInitializer;
import net.minecraft.client.renderer.entity.EntityRenderers;

public class JjkcraftClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		EntityRenderers.register(ModEntityTypes.BLUE_ORB, BlueOrbEntityRenderer::new);
		EntityRenderers.register(ModEntityTypes.RED_ORB, RedOrbEntityRenderer::new);
	}
}
