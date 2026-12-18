package com.jjkcraft.client.render;

import net.minecraft.resources.Identifier;

/**
 * Interface injectée sur AvatarRenderState pour transporter l'état d'animation
 * des 8 techniques Gojo, de Sukuna, d'Eagle et du personnage 74.
 */
public interface AvatarRenderStateDuck {
	float jjkcraft$getChannelBlend();
	boolean jjkcraft$isChannelRed();
	float jjkcraft$getChannelAgeTicks();
	void jjkcraft$setChannelState(float blend, boolean red, float ageTicks);

	float jjkcraft$getDomainSignBlend();
	float jjkcraft$getDomainSignAgeTicks();
	void jjkcraft$setDomainSignState(float blend, float ageTicks);

	int jjkcraft$getSukunaMode();
	float jjkcraft$getSukunaProgress();
	float jjkcraft$getSukunaRoll();
	float jjkcraft$getSukunaHoldBlend();
	float jjkcraft$getSukunaHoldTicks();
	void jjkcraft$setSukunaState(int mode, float progress, float roll, float holdBlend, float holdTicks);

	boolean jjkcraft$isSukuna();
	int jjkcraft$getSukunaEntityId();
	boolean jjkcraft$isSukunaSprinting();
	boolean jjkcraft$isSukunaOnGround();
	float jjkcraft$getSukunaAgeTicks();
	float jjkcraft$getSukunaMoveSpeed();
	float jjkcraft$getSukunaM1Progress();
	int jjkcraft$getSukunaM1ComboIndex();
	void jjkcraft$setSukunaAnimState(boolean active, int entityId, boolean sprinting, boolean onGround, float ageTicks, float moveSpeed, float m1Progress, int m1ComboIndex);
	Identifier jjkcraft$getSukunaSkinTexture();
	void jjkcraft$setSukunaSkinTexture(Identifier texture);

	boolean jjkcraft$isCharacter74();
	int jjkcraft$getEntityId74();
	float jjkcraft$getBodyYawDeg74();
	float jjkcraft$getAgeTicks74();
	float jjkcraft$getMoveSpeed74();
	void jjkcraft$setCharacter74State(boolean active, int entityId, float bodyYawDeg, float ageTicks, float moveSpeed);

	boolean jjkcraft$isEagle();
	boolean jjkcraft$isEagleFlying();
	int jjkcraft$getEagleEntityId();
	float jjkcraft$getEagleAgeTicks();
	float jjkcraft$getEagleMoveSpeed();
	float jjkcraft$getEagleForward();
	float jjkcraft$getEagleStrafe();
	int jjkcraft$getEagleActionMode();
	void jjkcraft$setEagleState(boolean active, boolean flying, int entityId, float ageTicks, float moveSpeed, float forward, float strafe, int actionMode);

	boolean jjkcraft$isGojo();
	int jjkcraft$getGojoEntityId();
	boolean jjkcraft$isGojoSprinting();
	boolean jjkcraft$isGojoOnGround();
	float jjkcraft$getGojoAgeTicks();
	float jjkcraft$getGojoMoveSpeed();
	float jjkcraft$getGojoM1Progress();
	int jjkcraft$getGojoM1ComboIndex();
	void jjkcraft$setGojoState(boolean active, int entityId, boolean sprinting, boolean onGround, float ageTicks, float moveSpeed, float m1Progress, int m1ComboIndex);

	int jjkcraft$getGojoSkillId();
	int jjkcraft$getGojoSkillPhase();
	float jjkcraft$getGojoSkillAge();
	int jjkcraft$getGojoSkillTotal();
	boolean jjkcraft$hasGojoTarget();
	float jjkcraft$getGojoTargetRelX();
	float jjkcraft$getGojoTargetRelY();
	float jjkcraft$getGojoTargetRelZ();
	float jjkcraft$getGojoOriginRelX();
	float jjkcraft$getGojoOriginRelY();
	float jjkcraft$getGojoOriginRelZ();
	boolean jjkcraft$isBlackKnife();
	int jjkcraft$getBlackKnifeEntityId();
	float jjkcraft$getBlackKnifeAgeTicks();
	float jjkcraft$getBlackKnifeMoveSpeed();
	float jjkcraft$getBlackKnifeHoverLift();
	void jjkcraft$setBlackKnifeState(boolean active, int entityId, float ageTicks, float moveSpeed, float hoverLift);
	float jjkcraft$getBlackKnifeM1Progress();
	int jjkcraft$getBlackKnifeM1ComboIndex();
	float jjkcraft$getBlackKnifeIntroElapsed();
	float jjkcraft$getBlackKnifeStarProgress();
	void jjkcraft$setBlackKnifeCombatState(float m1Progress, int m1ComboIndex, float introElapsed, float starProgress);

	float jjkcraft$getGojoIntroElapsed();
	void jjkcraft$setGojoIntroElapsed(float elapsed);

	void jjkcraft$setGojoSkillState(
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
	);
}
