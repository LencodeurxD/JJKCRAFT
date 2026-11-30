package com.jjkcraft.mixin;

import com.jjkcraft.client.render.AvatarRenderStateDuck;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(AvatarRenderState.class)
public abstract class AvatarRenderStateFieldsMixin implements AvatarRenderStateDuck {
	@Unique private float jjkcraft$blend = 0.0f;
	@Unique private boolean jjkcraft$red = false;
	@Unique private float jjkcraft$ageTicks = 0.0f;

	@Unique private float jjkcraft$domainSignBlend = 0.0f;
	@Unique private float jjkcraft$domainSignAgeTicks = 0.0f;

	@Override public float jjkcraft$getChannelBlend() { return this.jjkcraft$blend; }
	@Override public boolean jjkcraft$isChannelRed() { return this.jjkcraft$red; }
	@Override public float jjkcraft$getChannelAgeTicks() { return this.jjkcraft$ageTicks; }

	@Override
	public void jjkcraft$setChannelState(float blend, boolean red, float ageTicks) {
		this.jjkcraft$blend = blend;
		this.jjkcraft$red = red;
		this.jjkcraft$ageTicks = ageTicks;
	}

	@Override public float jjkcraft$getDomainSignBlend() { return this.jjkcraft$domainSignBlend; }
	@Override public float jjkcraft$getDomainSignAgeTicks() { return this.jjkcraft$domainSignAgeTicks; }

	@Override
	public void jjkcraft$setDomainSignState(float blend, float ageTicks) {
		this.jjkcraft$domainSignBlend = blend;
		this.jjkcraft$domainSignAgeTicks = ageTicks;
	}
}
