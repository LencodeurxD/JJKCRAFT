package com.jjkcraft.mixin;

import com.jjkcraft.client.render.AvatarRenderStateDuck;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.resources.Identifier;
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
	@Unique private boolean jjkcraft$isSukuna = false;
	@Unique private int jjkcraft$sukunaEntityId = -1;
	@Unique private boolean jjkcraft$sukunaSprinting = false;
	@Unique private boolean jjkcraft$sukunaOnGround = true;
	@Unique private float jjkcraft$sukunaAgeTicks = 0.0f;
	@Unique private float jjkcraft$sukunaMoveSpeed = 0.0f;
	@Unique private float jjkcraft$sukunaM1Progress = -1.0f;
	@Unique private int jjkcraft$sukunaM1ComboIndex = 0;
	@Unique private Identifier jjkcraft$sukunaSkinTexture = null;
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

	@Unique private boolean jjkcraft$isBlackKnife = false;
	@Unique private int jjkcraft$blackKnifeEntityId = -1;
	@Unique private float jjkcraft$blackKnifeAgeTicks = 0.0f;
	@Unique private float jjkcraft$blackKnifeMoveSpeed = 0.0f;
	@Unique private float jjkcraft$blackKnifeHoverLift = 0.0f;
	@Unique private float jjkcraft$blackKnifeM1Progress = -1.0f;
	@Unique private int jjkcraft$blackKnifeM1ComboIndex = 0;
	@Unique private float jjkcraft$blackKnifeIntroElapsed = -1.0f;
	@Unique private float jjkcraft$blackKnifeStarProgress = -1.0f;

	@Unique private float jjkcraft$gojoIntroElapsed = -1.0f;
	@Unique private int jjkcraft$gojoSkillId = 0;
	@Unique private int jjkcraft$gojoSkillPhase = 0;
	@Unique private float jjkcraft$gojoSkillAge = 0.0f;
	@Unique private int jjkcraft$gojoSkillTotal = 0;
	@Unique private boolean jjkcraft$hasGojoTarget = false;
	@Unique private float jjkcraft$gojoTargetRelX = 0.0f;
	@Unique private float jjkcraft$gojoTargetRelY = 0.0f;
	@Unique private float jjkcraft$gojoTargetRelZ = 0.0f;
	@Unique private float jjkcraft$gojoOriginRelX = 0.0f;
	@Unique private float jjkcraft$gojoOriginRelY = 0.0f;
	@Unique private float jjkcraft$gojoOriginRelZ = 0.0f;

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

	@Override public boolean jjkcraft$isSukuna() { return this.jjkcraft$isSukuna; }
	@Override public int jjkcraft$getSukunaEntityId() { return this.jjkcraft$sukunaEntityId; }
	@Override public boolean jjkcraft$isSukunaSprinting() { return this.jjkcraft$sukunaSprinting; }
	@Override public boolean jjkcraft$isSukunaOnGround() { return this.jjkcraft$sukunaOnGround; }
	@Override public float jjkcraft$getSukunaAgeTicks() { return this.jjkcraft$sukunaAgeTicks; }
	@Override public float jjkcraft$getSukunaMoveSpeed() { return this.jjkcraft$sukunaMoveSpeed; }
	@Override public float jjkcraft$getSukunaM1Progress() { return this.jjkcraft$sukunaM1Progress; }
	@Override public int jjkcraft$getSukunaM1ComboIndex() { return this.jjkcraft$sukunaM1ComboIndex; }

	@Override
	public void jjkcraft$setSukunaAnimState(boolean active, int entityId, boolean sprinting, boolean onGround, float ageTicks, float moveSpeed, float m1Progress, int m1ComboIndex) {
		this.jjkcraft$isSukuna = active;
		this.jjkcraft$sukunaEntityId = entityId;
		this.jjkcraft$sukunaSprinting = sprinting;
		this.jjkcraft$sukunaOnGround = onGround;
		this.jjkcraft$sukunaAgeTicks = ageTicks;
		this.jjkcraft$sukunaMoveSpeed = moveSpeed;
		this.jjkcraft$sukunaM1Progress = m1Progress;
		this.jjkcraft$sukunaM1ComboIndex = m1ComboIndex;
	}

	@Override public Identifier jjkcraft$getSukunaSkinTexture() { return this.jjkcraft$sukunaSkinTexture; }
	@Override public void jjkcraft$setSukunaSkinTexture(Identifier texture) { this.jjkcraft$sukunaSkinTexture = texture; }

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

	@Override public boolean jjkcraft$isBlackKnife() { return this.jjkcraft$isBlackKnife; }
	@Override public int jjkcraft$getBlackKnifeEntityId() { return this.jjkcraft$blackKnifeEntityId; }
	@Override public float jjkcraft$getBlackKnifeAgeTicks() { return this.jjkcraft$blackKnifeAgeTicks; }
	@Override public float jjkcraft$getBlackKnifeMoveSpeed() { return this.jjkcraft$blackKnifeMoveSpeed; }
	@Override public float jjkcraft$getBlackKnifeHoverLift() { return this.jjkcraft$blackKnifeHoverLift; }
	@Override
	public void jjkcraft$setBlackKnifeState(boolean active, int entityId, float ageTicks, float moveSpeed, float hoverLift) {
		this.jjkcraft$isBlackKnife = active;
		this.jjkcraft$blackKnifeEntityId = entityId;
		this.jjkcraft$blackKnifeAgeTicks = ageTicks;
		this.jjkcraft$blackKnifeMoveSpeed = moveSpeed;
		this.jjkcraft$blackKnifeHoverLift = hoverLift;
	}

	@Override public float jjkcraft$getBlackKnifeM1Progress() { return this.jjkcraft$blackKnifeM1Progress; }
	@Override public int jjkcraft$getBlackKnifeM1ComboIndex() { return this.jjkcraft$blackKnifeM1ComboIndex; }
	@Override public float jjkcraft$getBlackKnifeIntroElapsed() { return this.jjkcraft$blackKnifeIntroElapsed; }
	@Override public float jjkcraft$getBlackKnifeStarProgress() { return this.jjkcraft$blackKnifeStarProgress; }
	@Override
	public void jjkcraft$setBlackKnifeCombatState(float m1Progress, int m1ComboIndex, float introElapsed, float starProgress) {
		this.jjkcraft$blackKnifeM1Progress = m1Progress;
		this.jjkcraft$blackKnifeM1ComboIndex = m1ComboIndex;
		this.jjkcraft$blackKnifeIntroElapsed = introElapsed;
		this.jjkcraft$blackKnifeStarProgress = starProgress;
	}

	@Override public float jjkcraft$getGojoIntroElapsed() { return this.jjkcraft$gojoIntroElapsed; }
	@Override public void jjkcraft$setGojoIntroElapsed(float elapsed) { this.jjkcraft$gojoIntroElapsed = elapsed; }

	@Override public int jjkcraft$getGojoSkillId() { return this.jjkcraft$gojoSkillId; }
	@Override public int jjkcraft$getGojoSkillPhase() { return this.jjkcraft$gojoSkillPhase; }
	@Override public float jjkcraft$getGojoSkillAge() { return this.jjkcraft$gojoSkillAge; }
	@Override public int jjkcraft$getGojoSkillTotal() { return this.jjkcraft$gojoSkillTotal; }
	@Override public boolean jjkcraft$hasGojoTarget() { return this.jjkcraft$hasGojoTarget; }
	@Override public float jjkcraft$getGojoTargetRelX() { return this.jjkcraft$gojoTargetRelX; }
	@Override public float jjkcraft$getGojoTargetRelY() { return this.jjkcraft$gojoTargetRelY; }
	@Override public float jjkcraft$getGojoTargetRelZ() { return this.jjkcraft$gojoTargetRelZ; }
	@Override public float jjkcraft$getGojoOriginRelX() { return this.jjkcraft$gojoOriginRelX; }
	@Override public float jjkcraft$getGojoOriginRelY() { return this.jjkcraft$gojoOriginRelY; }
	@Override public float jjkcraft$getGojoOriginRelZ() { return this.jjkcraft$gojoOriginRelZ; }

	@Override
	public void jjkcraft$setGojoSkillState(
		int skillId,
		int phase,
		float age,
		int total,
		boolean hasTarget,
		float targetRelX,
		float targetRelY,
		float targetRelZ,
		float originRelX,
		float originRelY,
		float originRelZ
	) {
		this.jjkcraft$gojoSkillId = skillId;
		this.jjkcraft$gojoSkillPhase = phase;
		this.jjkcraft$gojoSkillAge = age;
		this.jjkcraft$gojoSkillTotal = total;
		this.jjkcraft$hasGojoTarget = hasTarget;
		this.jjkcraft$gojoTargetRelX = targetRelX;
		this.jjkcraft$gojoTargetRelY = targetRelY;
		this.jjkcraft$gojoTargetRelZ = targetRelZ;
		this.jjkcraft$gojoOriginRelX = originRelX;
		this.jjkcraft$gojoOriginRelY = originRelY;
		this.jjkcraft$gojoOriginRelZ = originRelZ;
	}
}
