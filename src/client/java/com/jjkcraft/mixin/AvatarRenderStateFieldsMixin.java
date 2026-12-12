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
	@Unique private int jjkcraft$sukunaMode = -1;
	@Unique private float jjkcraft$sukunaProgress = 0.0f;
	@Unique private float jjkcraft$sukunaRoll = 0.0f;
	@Unique private float jjkcraft$sukunaHoldBlend = 0.0f;
	@Unique private float jjkcraft$sukunaHoldTicks = 0.0f;
	@Unique private boolean jjkcraft$is74 = false;
	@Unique private int jjkcraft$entityId74 = -1;
	@Unique private float jjkcraft$bodyYawDeg74 = 0.0f;
	@Unique private float jjkcraft$ageTicks74 = 0.0f;
	@Unique private float jjkcraft$moveSpeed74 = 0.0f;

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

	@Override public int jjkcraft$getSukunaMode() { return this.jjkcraft$sukunaMode; }
	@Override public float jjkcraft$getSukunaProgress() { return this.jjkcraft$sukunaProgress; }
	@Override public float jjkcraft$getSukunaRoll() { return this.jjkcraft$sukunaRoll; }
	@Override public float jjkcraft$getSukunaHoldBlend() { return this.jjkcraft$sukunaHoldBlend; }
	@Override public float jjkcraft$getSukunaHoldTicks() { return this.jjkcraft$sukunaHoldTicks; }

	@Override
	public void jjkcraft$setSukunaState(int mode, float progress, float roll, float holdBlend, float holdTicks) {
		this.jjkcraft$sukunaMode = mode;
		this.jjkcraft$sukunaProgress = progress;
		this.jjkcraft$sukunaRoll = roll;
		this.jjkcraft$sukunaHoldBlend = holdBlend;
		this.jjkcraft$sukunaHoldTicks = holdTicks;
	}

	@Override public boolean jjkcraft$isCharacter74() { return this.jjkcraft$is74; }
	@Override public int jjkcraft$getEntityId74() { return this.jjkcraft$entityId74; }
	@Override public float jjkcraft$getBodyYawDeg74() { return this.jjkcraft$bodyYawDeg74; }
	@Override public float jjkcraft$getAgeTicks74() { return this.jjkcraft$ageTicks74; }
	@Override public float jjkcraft$getMoveSpeed74() { return this.jjkcraft$moveSpeed74; }

	@Override
	public void jjkcraft$setCharacter74State(boolean active, int entityId, float bodyYawDeg, float ageTicks, float moveSpeed) {
		this.jjkcraft$is74 = active;
		this.jjkcraft$entityId74 = entityId;
		this.jjkcraft$bodyYawDeg74 = bodyYawDeg;
		this.jjkcraft$ageTicks74 = ageTicks;
		this.jjkcraft$moveSpeed74 = moveSpeed;
	}
}
