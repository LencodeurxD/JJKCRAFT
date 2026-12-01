package com.jjkcraft.client.render;

import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

public class SlicedBlockRenderState extends EntityRenderState {
	public BlockState blockState = Blocks.AIR.defaultBlockState();
	public BlockPos blockPos = BlockPos.ZERO;
	public String cutsEncoded = "";
	public float ageTicks;
	public boolean airborne;
	public boolean domainStyle = false;
	public int worldLightCoords = 0x00F000F0;
}
