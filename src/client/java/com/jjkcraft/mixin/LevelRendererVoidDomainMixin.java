package com.jjkcraft.mixin;

import com.jjkcraft.client.combat.DomainClientState;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.chunk.ChunkSectionLayerGroup;
import net.minecraft.client.renderer.chunk.ChunkSectionsToRender;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Supprime le rendu du terrain du monde exterieur quand le joueur se trouve
 * a l'interieur de Muryokusho, afin de ne voir que l'espace infini a 360 degres.
 */
@Mixin(LevelRenderer.class)
public abstract class LevelRendererVoidDomainMixin {
	@Redirect(
		method = {"executeSolid", "executeClassicTransparency"},
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/chunk/ChunkSectionsToRender;renderGroup(Lnet/minecraft/client/renderer/chunk/ChunkSectionLayerGroup;Lcom/mojang/renderpearl/api/commands/RenderPass;Lcom/mojang/renderpearl/api/textures/GpuSampler;Lcom/mojang/renderpearl/api/textures/GpuTextureView;Z)V"
		)
	)
	private void jjkcraft$skipWorldTerrainInVoidDomain(
		ChunkSectionsToRender chunkSectionsToRender,
		ChunkSectionLayerGroup group,
		RenderPass renderPass,
		GpuSampler sampler,
		GpuTextureView atlas,
		boolean renderWireframeTerrain
	) {
		if (DomainClientState.isViewerInsideVoidDomain()) {
			return;
		}
		chunkSectionsToRender.renderGroup(group, renderPass, sampler, atlas, renderWireframeTerrain);
	}

	@Redirect(
		method = "executeOit",
		require = 0,
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/chunk/ChunkSectionsToRender;renderGroup(Lnet/minecraft/client/renderer/chunk/ChunkSectionLayerGroup;Lcom/mojang/renderpearl/api/commands/RenderPass;Lcom/mojang/renderpearl/api/textures/GpuSampler;Lcom/mojang/renderpearl/api/textures/GpuTextureView;Z)V"
		)
	)
	private void jjkcraft$skipOitWorldTerrainInVoidDomain(
		ChunkSectionsToRender chunkSectionsToRender,
		ChunkSectionLayerGroup group,
		RenderPass renderPass,
		GpuSampler sampler,
		GpuTextureView atlas,
		boolean renderWireframeTerrain
	) {
		if (DomainClientState.isViewerInsideVoidDomain()) {
			return;
		}
		chunkSectionsToRender.renderGroup(group, renderPass, sampler, atlas, renderWireframeTerrain);
	}
}
