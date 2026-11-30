package com.jjkcraft.client.render;

/**
 * Interface injectée sur AvatarRenderState pour transporter l'état d'animation du Sort 1
 * et du mudra de Domain Expansion entre extractRenderState, HumanoidModelMixin et HandOrbRenderLayer.
 */
public interface AvatarRenderStateDuck {
	float jjkcraft$getChannelBlend();
	boolean jjkcraft$isChannelRed();
	float jjkcraft$getChannelAgeTicks();
	void jjkcraft$setChannelState(float blend, boolean red, float ageTicks);

	float jjkcraft$getDomainSignBlend();
	float jjkcraft$getDomainSignAgeTicks();
	void jjkcraft$setDomainSignState(float blend, float ageTicks);
}
