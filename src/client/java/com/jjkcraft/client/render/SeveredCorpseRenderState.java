package com.jjkcraft.client.render;

import net.minecraft.client.renderer.entity.state.EntityRenderState;

public class SeveredCorpseRenderState extends EntityRenderState {
	public String mobTypeId = "";
	public float bodyYaw;
	public float corpseWidth = 0.6f;
	public float corpseHeight = 1.95f;
	public float ageTicks;
	public int worldLightCoords = 0x00F000F0;
}
