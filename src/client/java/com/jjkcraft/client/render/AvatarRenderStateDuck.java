package com.jjkcraft.client.render;

/**
 * Interface injectée sur AvatarRenderState pour transporter l'état d'animation du Sort 1,
 * du mudra de Domain Expansion et des animations de coupure de Sukuna.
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
}
