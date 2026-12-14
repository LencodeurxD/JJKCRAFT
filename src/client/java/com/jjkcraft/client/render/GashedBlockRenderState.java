package com.jjkcraft.client.render;

import net.minecraft.client.renderer.entity.state.EntityRenderState;

public class GashedBlockRenderState extends EntityRenderState {
	public String gashesEncoded = "";
	public float ageTicks;
	public boolean closing;
	public final int[] faceLightCoords = new int[6];
}
