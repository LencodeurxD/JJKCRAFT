package com.jjkcraft.client.render;

/**
 * Interface injectee sur AvatarRenderState pour transporter l'etat d'animation du Sort 1,
 * du mudra de Domain Expansion, des animations de coupure de Sukuna et du personnage 74.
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
}
