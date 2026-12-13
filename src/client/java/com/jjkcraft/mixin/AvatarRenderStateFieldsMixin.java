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
	@Unique private boolean jjkcraft$isEagle = false;
	@Unique private boolean jjkcraft$eagleFlying = false;
	@Unique private int jjkcraft$eagleEntityId = -1;
	@Unique private float jjkcraft$eagleAgeTicks = 0.0f;
	@Unique private float jjkcraft$eagleMoveSpeed = 0.0f;
	@Unique private float jjkcraft$eagleForward = 0.0f;
	@Unique private float jjkcraft$eagleStrafe = 0.0f;
	@Unique private int jjkcraft$eagleActionMode = 0;
	@Unique private boolean jjkcraft$isGojo = false;
	@Unique private int jjkcraft$gojoEntityId = -1;
	@Unique private boolean jjkcraft$gojoSprinting = false;
	@Unique private boolean jjkcraft$gojoOnGround = true;
	@Unique private float jjkcraft$gojoAgeTicks = 0.0f;
	@Unique private float jjkcraft$gojoMoveSpeed = 0.0f;
	@Unique private float jjkcraft$gojoM1Progress = -1.0f;
	@Unique private int jjkcraft$gojoM1ComboIndex = 0;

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

	@Override public boolean jjkcraft$isEagle() { return this.jjkcraft$isEagle; }
	@Override public boolean jjkcraft$isEagleFlying() { return this.jjkcraft$eagleFlying; }
	@Override public int jjkcraft$getEagleEntityId() { return this.jjkcraft$eagleEntityId; }
	@Override public float jjkcraft$getEagleAgeTicks() { return this.jjkcraft$eagleAgeTicks; }
	@Override public float jjkcraft$getEagleMoveSpeed() { return this.jjkcraft$eagleMoveSpeed; }
	@Override public float jjkcraft$getEagleForward() { return this.jjkcraft$eagleForward; }
	@Override public float jjkcraft$getEagleStrafe() { return this.jjkcraft$eagleStrafe; }
	@Override public int jjkcraft$getEagleActionMode() { return this.jjkcraft$eagleActionMode; }

	@Override
	public void jjkcraft$setEagleState(boolean active, boolean flying, int entityId, float ageTicks, float moveSpeed, float forward, float strafe, int actionMode) {
		this.jjkcraft$isEagle = active;
		this.jjkcraft$eagleFlying = flying;
		this.jjkcraft$eagleEntityId = entityId;
		this.jjkcraft$eagleAgeTicks = ageTicks;
		this.jjkcraft$eagleMoveSpeed = moveSpeed;
		this.jjkcraft$eagleForward = forward;
		this.jjkcraft$eagleStrafe = strafe;
		this.jjkcraft$eagleActionMode = actionMode;
	}

	@Override public boolean jjkcraft$isGojo() { return this.jjkcraft$isGojo; }
	@Override public int jjkcraft$getGojoEntityId() { return this.jjkcraft$gojoEntityId; }
	@Override public boolean jjkcraft$isGojoSprinting() { return this.jjkcraft$gojoSprinting; }
	@Override public boolean jjkcraft$isGojoOnGround() { return this.jjkcraft$gojoOnGround; }
	@Override public float jjkcraft$getGojoAgeTicks() { return this.jjkcraft$gojoAgeTicks; }
	@Override public float jjkcraft$getGojoMoveSpeed() { return this.jjkcraft$gojoMoveSpeed; }
	@Override public float jjkcraft$getGojoM1Progress() { return this.jjkcraft$gojoM1Progress; }
	@Override public int jjkcraft$getGojoM1ComboIndex() { return this.jjkcraft$gojoM1ComboIndex; }
	@Override
	public void jjkcraft$setGojoState(boolean active, int entityId, boolean sprinting, boolean onGround, float ageTicks, float moveSpeed, float m1Progress, int m1ComboIndex) {
		this.jjkcraft$isGojo = active;
		this.jjkcraft$gojoEntityId = entityId;
		this.jjkcraft$gojoSprinting = sprinting;
		this.jjkcraft$gojoOnGround = onGround;
		this.jjkcraft$gojoAgeTicks = ageTicks;
		this.jjkcraft$gojoMoveSpeed = moveSpeed;
		this.jjkcraft$gojoM1Progress = m1Progress;
		this.jjkcraft$gojoM1ComboIndex = m1ComboIndex;
	}
}
