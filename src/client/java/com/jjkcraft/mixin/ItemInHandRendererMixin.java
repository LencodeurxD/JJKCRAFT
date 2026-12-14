package com.jjkcraft.mixin;

import com.jjkcraft.character.JjkCharacter;
import com.jjkcraft.client.character.ClientCharacterState;
import com.jjkcraft.client.combat.ClientActionState;
import com.jjkcraft.client.combat.ClientGojoActionState;
import com.jjkcraft.client.combat.ClientSpellChannelState;
import com.jjkcraft.client.combat.ClientSukunaAnimState;
import com.jjkcraft.client.combat.DomainClientState;
import com.jjkcraft.client.combat.EagleClientState;
import com.jjkcraft.client.render.HandOrbRenderer;
import com.jjkcraft.network.SukunaAnimPayload;
import com.jjkcraft.spell.GojoSkillManager;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FirstPersonHandsAndItemsRenderer.class)
public abstract class ItemInHandRendererMixin {
	private static final int FULL_BRIGHT_LIGHT = 0x00F000F0;

	@Invoker("renderPlayerArm")
	protected abstract void jjkcraft$invokeRenderPlayerArm(
		PoseStack poseStack,
		SubmitNodeCollector submitNodeCollector,
		int packedLight,
		float inverseArmHeight,
		float attackValue,
		HumanoidArm arm,
		PlayerRenderState playerState
	);

	@Inject(method = "submitHandsWithItems", at = @At("HEAD"), cancellable = true)
	private void jjkcraft$renderFirstPersonOrbHands(
		float partialTick,
		PoseStack poseStack,
		SubmitNodeCollector submitNodeCollector,
		PlayerRenderState playerState,
		FirstPersonHandsAndItemsRenderState handState,
		CallbackInfo ci
	) {
		if (EagleClientState.isLocalVortexActive()) {
			ci.cancel();
			return;
		}
		if (DomainClientState.isLocalHandSignVisible()) {
			float blend = DomainClientState.getLocalSignBlend();
			float ageTicks = DomainClientState.getLocalSignTicks() + partialTick;
			float tremor = Mth.sin(ageTicks * 0.82f) * 0.008f * blend;
			float enterY = (1.0f - blend) * -0.45f;
			if (DomainClientState.isLocalSukunaDomain()) {
				jjkcraft$renderArmSwing(poseStack, submitNodeCollector, playerState, HumanoidArm.RIGHT, 0.35f * blend, 0.36f * blend + tremor, -0.32f * blend);
				jjkcraft$renderArmSwing(poseStack, submitNodeCollector, playerState, HumanoidArm.LEFT, -0.35f * blend, 0.36f * blend - tremor, 0.32f * blend);
			} else {
				poseStack.pushPose();
				poseStack.translate(-0.28f * blend + tremor, 0.22f * blend + enterY, -0.09f * blend);
				this.jjkcraft$invokeRenderPlayerArm(
					poseStack, submitNodeCollector, FULL_BRIGHT_LIGHT, 0.0f, 0.0f, HumanoidArm.RIGHT, playerState
				);
				poseStack.popPose();
			}
			ci.cancel();
			return;
		}
		if (ClientSukunaAnimState.isLocalFirstPersonVisible()) {
			renderSukunaFirstPersonHands(partialTick, poseStack, submitNodeCollector, playerState);
			ci.cancel();
			return;
		}
		if (ClientCharacterState.get() == JjkCharacter.GOJO) {
			Minecraft mc = Minecraft.getInstance();
			ClientGojoActionState.GojoAnimState gojoSkill = mc != null && mc.player != null
				? ClientGojoActionState.get(mc.player.getId())
				: null;
			if (gojoSkill != null && !(gojoSkill.skillId == GojoSkillManager.SKILL_UNLIMITED_VOID && gojoSkill.phase >= 3)) {
				renderGojoSkillFirstPerson(partialTick, poseStack, submitNodeCollector, playerState, gojoSkill);
				ci.cancel();
				return;
			}

			float m1 = ClientActionState.getLocalM1Progress(partialTick);
			if (m1 >= 0.0f && m1 < 1.0f) {
				int comboIdx = ClientActionState.getLocalM1ComboIndex();
				boolean leftHook = comboIdx == 1;
				boolean finisher = comboIdx == 2;
				float prepEnd = finisher ? 0.25f : 0.28f;
				float strikeEnd = finisher ? 0.44f : 0.56f;
				float impactEnd = finisher ? 0.60f : 0.70f;
				float[] pose;
				float sideSign = leftHook ? -1.0f : 1.0f;
				float windYaw = (finisher ? -0.30f : -0.22f) * sideSign;
				float windPitch = finisher ? -0.88f : -0.35f;
				float windRoll = (finisher ? 0.25f : 0.0f) * sideSign;
				float peakYaw = (finisher ? 1.25f : 0.85f) * sideSign;
				float peakPitch = finisher ? 1.05f : 0.45f;
				float peakRoll = (finisher ? -0.42f : -0.18f) * sideSign;
				if (m1 < prepEnd) {
					float k = m1 / prepEnd;
					k = k * k * (3.0f - 2.0f * k);
					pose = new float[] { Mth.lerp(k, 0.0f, windYaw), Mth.lerp(k, 0.0f, windPitch), Mth.lerp(k, 0.0f, windRoll) };
				} else if (m1 < strikeEnd) {
					float u = (m1 - prepEnd) / (strikeEnd - prepEnd);
					float k = 1.0f - (1.0f - u) * (1.0f - u) * (1.0f - u);
					pose = new float[] { Mth.lerp(k, windYaw, peakYaw), Mth.lerp(k, windPitch, peakPitch), Mth.lerp(k, windRoll, peakRoll) };
				} else if (m1 < impactEnd) {
					pose = new float[] { peakYaw, peakPitch, peakRoll };
				} else {
					float k = (m1 - impactEnd) / (1.0f - impactEnd);
					k = k * k * (3.0f - 2.0f * k);
					pose = new float[] { Mth.lerp(k, peakYaw, 0.0f), Mth.lerp(k, peakPitch, 0.0f), Mth.lerp(k, peakRoll, 0.0f) };
				}
				jjkcraft$renderArmSwing(
					poseStack,
					submitNodeCollector,
					playerState,
					leftHook ? HumanoidArm.LEFT : HumanoidArm.RIGHT,
					pose[0],
					pose[1],
					pose[2]
				);
				ci.cancel();
				return;
			}
		}
		if (!ClientSpellChannelState.isLocalVisible()) {
			return;
		}
		float blend = ClientSpellChannelState.getLocalBlend();
		boolean redMode = ClientSpellChannelState.isLocalRedMode();
		float ageTicks = ClientSpellChannelState.getLocalTicks() + partialTick;
		float tremor = Mth.sin(ageTicks * (redMode ? 0.90f : 0.48f)) * (redMode ? 0.010f : 0.005f) * blend;
		float bob = Mth.cos(ageTicks * 0.25f) * 0.008f * blend;
		float forwardPush = (redMode ? -0.05f : 0.0f) * blend;
		float enterY = (1.0f - blend) * -0.45f;

		poseStack.pushPose();
		poseStack.translate(0.24f * blend + tremor, 0.17f * blend + enterY + bob, -0.06f * blend + forwardPush);
		this.jjkcraft$invokeRenderPlayerArm(
			poseStack, submitNodeCollector, FULL_BRIGHT_LIGHT, 0.0f, 0.0f, HumanoidArm.LEFT, playerState
		);
		poseStack.popPose();

		poseStack.pushPose();
		poseStack.translate(-0.24f * blend - tremor, 0.17f * blend + enterY - bob * 0.6f, -0.06f * blend + forwardPush);
		this.jjkcraft$invokeRenderPlayerArm(
			poseStack, submitNodeCollector, FULL_BRIGHT_LIGHT, 0.0f, 0.0f, HumanoidArm.RIGHT, playerState
		);
		poseStack.popPose();

		poseStack.pushPose();
		poseStack.translate(0.0f, -0.10f + enterY * 0.5f + bob * 0.4f, -0.84f + forwardPush);
		HandOrbRenderer.submitHandOrb(
			poseStack,
			submitNodeCollector,
			redMode,
			ageTicks,
			blend,
			0.44f
		);
		poseStack.popPose();
		ci.cancel();
	}

	private void renderGojoSkillFirstPerson(
		float partialTick,
		PoseStack poseStack,
		SubmitNodeCollector collector,
		PlayerRenderState playerState,
		ClientGojoActionState.GojoAnimState st
	) {
		float age = st.smoothAge(partialTick);
		int phase = st.phase;
		float tremor = Mth.sin(age * 1.4f) * 0.012f;

		switch (st.skillId) {
			case GojoSkillManager.SKILL_RED_REPULSE -> {
				if (phase == 0) {
					// Phase 1 : Rapprochement progressif des mains devant le torse
					float k = Mth.clamp(age / 3.0f, 0.0f, 1.0f);
					float s = k * k * (3.0f - 2.0f * k);
					jjkcraft$renderArmSwing(poseStack, collector, playerState, HumanoidArm.RIGHT,
						Mth.lerp(s, 0.0f, 0.36f), Mth.lerp(s, -0.25f, 0.28f), Mth.lerp(s, 0.0f, -0.45f));
					jjkcraft$renderArmSwing(poseStack, collector, playerState, HumanoidArm.LEFT,
						Mth.lerp(s, 0.0f, -0.36f), Mth.lerp(s, -0.25f, 0.28f), Mth.lerp(s, 0.0f, 0.45f));
					if (age >= 2.2f) {
						float grow = Mth.clamp((age - 2.2f) / 6.0f, 0.0f, 1.0f);
						float blend = Mth.clamp((age - 2.2f) / 1.8f, 0.25f, 1.0f);
						poseStack.pushPose();
						poseStack.translate(0.0f, -0.06f, -0.78f);
						HandOrbRenderer.submitVolumetricHandOrb(poseStack, collector, HandOrbRenderer.OrbColor.RED, age, blend, 0.16f + 0.24f * grow);
						poseStack.popPose();
					}
				} else if (phase == 1) {
					// Phase 2 : Orbe rouge grandit ENTRE les deux paumes
					float k = Mth.clamp((age - 3.0f) / 5.5f, 0.0f, 1.0f);
					float s = k * k * (3.0f - 2.0f * k);
					jjkcraft$renderArmSwing(poseStack, collector, playerState, HumanoidArm.RIGHT,
						Mth.lerp(s, 0.36f, 0.24f), 0.28f + tremor, -0.42f);
					jjkcraft$renderArmSwing(poseStack, collector, playerState, HumanoidArm.LEFT,
						Mth.lerp(s, -0.36f, -0.24f), 0.28f - tremor, 0.42f);
					float grow = Mth.clamp((age - 2.2f) / 6.0f, 0.0f, 1.0f);
					poseStack.pushPose();
					poseStack.translate(0.0f, -0.06f, -0.78f);
					HandOrbRenderer.submitVolumetricHandOrb(poseStack, collector, HandOrbRenderer.OrbColor.RED, age, 1.0f, 0.16f + 0.24f * grow);
					poseStack.popPose();
				} else if (phase == 2) {
					// Phase 3 : Écartement violent des deux bras vers l'extérieur lors de l'explosion
					float k = Mth.clamp((age - 9.0f) / 2.2f, 0.0f, 1.0f);
					float s = 1.0f - (1.0f - k) * (1.0f - k);
					jjkcraft$renderArmSwing(poseStack, collector, playerState, HumanoidArm.RIGHT,
						Mth.lerp(s, 0.24f, -0.82f), Mth.lerp(s, 0.28f, 0.18f), Mth.lerp(s, -0.42f, -0.28f));
					jjkcraft$renderArmSwing(poseStack, collector, playerState, HumanoidArm.LEFT,
						Mth.lerp(s, -0.24f, 0.82f), Mth.lerp(s, 0.28f, 0.18f), Mth.lerp(s, 0.42f, 0.28f));
				} else {
					// Phase 4 : Récupération
					float k = Mth.clamp((age - 14.0f) / 4.0f, 0.0f, 1.0f);
					float s = k * k * (3.0f - 2.0f * k);
					jjkcraft$renderArmSwing(poseStack, collector, playerState, HumanoidArm.RIGHT,
						Mth.lerp(s, -0.82f, 0.0f), Mth.lerp(s, 0.18f, -0.35f), Mth.lerp(s, -0.28f, 0.0f));
					jjkcraft$renderArmSwing(poseStack, collector, playerState, HumanoidArm.LEFT,
						Mth.lerp(s, 0.82f, 0.0f), Mth.lerp(s, 0.18f, -0.35f), Mth.lerp(s, 0.28f, 0.0f));
				}
			}
			case GojoSkillManager.SKILL_BLUE_GRASP -> {
				if (phase <= 1) {
					float raiseK = Mth.clamp(age / 2.2f, 0.0f, 1.0f);
					float s = raiseK * raiseK * (3.0f - 2.0f * raiseK);
					jjkcraft$renderArmSwing(poseStack, collector, playerState, HumanoidArm.RIGHT,
						Mth.lerp(s, -0.08f, 0.24f), Mth.lerp(s, -0.22f, 0.28f) + tremor, -0.14f);
					float orbBlend = Mth.clamp(age / 1.5f, 0.45f, 1.0f);
					poseStack.pushPose();
					poseStack.translate(0.21f, -0.05f, -0.74f);
					HandOrbRenderer.submitVolumetricHandOrb(poseStack, collector, HandOrbRenderer.OrbColor.BLUE, age, orbBlend, 0.22f + 0.06f * s);
					poseStack.popPose();
				} else if (phase == 2) {
					float k = Mth.clamp((age - 4.0f) / 7.0f, 0.0f, 1.0f);
					float s = k * k * (3.0f - 2.0f * k);
					jjkcraft$renderArmSwing(poseStack, collector, playerState, HumanoidArm.RIGHT,
						Mth.lerp(s, 0.24f, -0.22f), Mth.lerp(s, 0.28f, -0.26f), Mth.lerp(s, -0.14f, 0.12f));
					float orbFade = Mth.clamp(1.0f - (k - 0.45f) * 2.0f, 0.0f, 1.0f);
					if (orbFade > 0.04f) {
						poseStack.pushPose();
						poseStack.translate(Mth.lerp(s, 0.21f, 0.06f), -0.04f, Mth.lerp(s, -0.74f, -0.52f));
						HandOrbRenderer.submitVolumetricHandOrb(poseStack, collector, HandOrbRenderer.OrbColor.BLUE, age, orbFade, 0.26f);
						poseStack.popPose();
					}
				} else if (phase == 3) {
					jjkcraft$renderArmSwing(poseStack, collector, playerState, HumanoidArm.RIGHT, 0.32f, 0.42f, -0.20f);
					jjkcraft$renderArmSwing(poseStack, collector, playerState, HumanoidArm.LEFT, -0.32f, 0.42f, 0.20f);
				} else {
					float slam = phase == 4 ? 0.95f : 0.25f;
					jjkcraft$renderArmSwing(poseStack, collector, playerState, HumanoidArm.RIGHT, 0.18f, slam, -0.12f);
					jjkcraft$renderArmSwing(poseStack, collector, playerState, HumanoidArm.LEFT, -0.18f, slam, 0.12f);
				}
			}
			case GojoSkillManager.SKILL_INFINITY_FLASH -> {
				float rush = phase == 0 ? 0.12f : (phase == 1 ? -0.38f : Mth.lerp(Mth.clamp((age - 7.0f) / 3.0f, 0.0f, 1.0f), -0.38f, 0.0f));
				poseStack.pushPose();
				poseStack.translate(-0.08f, -0.12f, -0.20f + rush * 0.28f);
				jjkcraft$renderArmSwing(poseStack, collector, playerState, HumanoidArm.LEFT, -0.18f, 0.24f, 0.12f);
				poseStack.popPose();
			}
			case GojoSkillManager.SKILL_RED_DETONATION -> {
				if (phase <= 1) {
					jjkcraft$renderArmSwing(poseStack, collector, playerState, HumanoidArm.LEFT, -0.22f, 0.26f, 0.06f);
					jjkcraft$renderArmSwing(poseStack, collector, playerState, HumanoidArm.RIGHT, -0.35f, -0.22f + tremor, 0.12f);
					poseStack.pushPose();
					poseStack.translate(0.36f, -0.12f, -0.68f);
					HandOrbRenderer.submitOrb(poseStack, collector, HandOrbRenderer.OrbColor.RED, age, 1.0f, 0.30f);
					poseStack.popPose();
				} else {
					jjkcraft$renderArmSwing(poseStack, collector, playerState, HumanoidArm.RIGHT, 0.24f, 0.55f, -0.08f);
				}
			}
			case GojoSkillManager.SKILL_BLUE_SINGULARITY -> {
				if (phase <= 1) {
					float grow = Mth.clamp(age / 7.5f, 0.25f, 1.0f);
					jjkcraft$renderArmSwing(poseStack, collector, playerState, HumanoidArm.RIGHT, 0.22f, 0.22f + tremor, -0.18f);
					jjkcraft$renderArmSwing(poseStack, collector, playerState, HumanoidArm.LEFT, -0.22f, 0.22f - tremor, 0.18f);
					poseStack.pushPose();
					poseStack.translate(0.0f, -0.06f, -0.92f);
					HandOrbRenderer.submitOrb(poseStack, collector, HandOrbRenderer.OrbColor.BLUE, age, 1.0f, 0.30f + grow * 0.42f);
					poseStack.popPose();
				} else {
					jjkcraft$renderArmSwing(poseStack, collector, playerState, HumanoidArm.RIGHT, 0.12f, 0.45f, -0.15f);
					jjkcraft$renderArmSwing(poseStack, collector, playerState, HumanoidArm.LEFT, -0.12f, 0.45f, 0.15f);
				}
			}
			case GojoSkillManager.SKILL_CRIMSON_ORBIT -> {
				if (phase <= 1) {
					poseStack.pushPose();
					poseStack.translate(-0.14f + tremor, 0.36f, -0.12f);
					this.jjkcraft$invokeRenderPlayerArm(poseStack, collector, FULL_BRIGHT_LIGHT, 0.0f, 0.0f, HumanoidArm.RIGHT, playerState);
					poseStack.popPose();
					poseStack.pushPose();
					poseStack.translate(0.24f, 0.24f, -0.78f);
					HandOrbRenderer.submitOrb(poseStack, collector, HandOrbRenderer.OrbColor.RED, age, 1.0f, 0.34f);
					poseStack.popPose();
				} else {
					jjkcraft$renderArmSwing(poseStack, collector, playerState, HumanoidArm.RIGHT, 0.08f, 0.15f, -0.08f);
				}
			}
			case GojoSkillManager.SKILL_HOLLOW_PURPLE -> {
				if (phase == 0) {
					float k = Mth.clamp(age / 5.0f, 0.30f, 1.0f);
					jjkcraft$renderArmSwing(poseStack, collector, playerState, HumanoidArm.LEFT, -0.45f, 0.20f, 0.22f);
					poseStack.pushPose();
					poseStack.translate(-0.92f, -0.02f, -1.35f);
					HandOrbRenderer.submitVolumetricHandOrb(poseStack, collector, HandOrbRenderer.OrbColor.BLUE, age, k, 1.14f);
					poseStack.popPose();
				} else if (phase == 1) {
					float k = Mth.clamp((age - 6.0f) / 5.0f, 0.30f, 1.0f);
					jjkcraft$renderArmSwing(poseStack, collector, playerState, HumanoidArm.LEFT, -0.45f, 0.20f, 0.22f);
					jjkcraft$renderArmSwing(poseStack, collector, playerState, HumanoidArm.RIGHT, 0.45f, 0.20f, -0.22f);
					poseStack.pushPose();
					poseStack.translate(-0.92f, -0.02f, -1.35f);
					HandOrbRenderer.submitVolumetricHandOrb(poseStack, collector, HandOrbRenderer.OrbColor.BLUE, age, 1.0f, 1.14f);
					poseStack.popPose();
					poseStack.pushPose();
					poseStack.translate(0.92f, -0.02f, -1.35f);
					HandOrbRenderer.submitVolumetricHandOrb(poseStack, collector, HandOrbRenderer.OrbColor.RED, age, k, 1.14f);
					poseStack.popPose();
				} else if (phase == 2) {
					float conv = Mth.clamp((age - 12.0f) / 8.0f, 0.0f, 1.0f);
					float xOff = Mth.lerp(conv, 0.92f, 0.0f);
					float zOff = Mth.lerp(conv, -1.35f, -1.25f);
					jjkcraft$renderArmSwing(poseStack, collector, playerState, HumanoidArm.LEFT, Mth.lerp(conv, -0.45f, -0.18f), 0.26f, 0.14f);
					jjkcraft$renderArmSwing(poseStack, collector, playerState, HumanoidArm.RIGHT, Mth.lerp(conv, 0.45f, 0.18f), 0.26f, -0.14f);
					poseStack.pushPose();
					poseStack.translate(-xOff, -0.02f, zOff);
					HandOrbRenderer.submitVolumetricHandOrb(poseStack, collector, HandOrbRenderer.OrbColor.BLUE, age, 1.0f - conv * 0.25f, 1.14f);
					poseStack.popPose();
					poseStack.pushPose();
					poseStack.translate(xOff, -0.02f, zOff);
					HandOrbRenderer.submitVolumetricHandOrb(poseStack, collector, HandOrbRenderer.OrbColor.RED, age, 1.0f - conv * 0.25f, 1.14f);
					poseStack.popPose();
				} else if (phase <= 5) {
					float push = phase == 5 ? -0.14f : 0.0f;
					float grow = Mth.clamp((age - 20.0f) / 6.0f, 0.40f, 1.0f);
					float pausePulse = phase == 4 ? 0.06f * Mth.sin((age - 26.0f) * 0.55f) : 0.0f;
					float fade = phase == 5 ? Mth.clamp(1.0f - (age - 46.0f) / 3.0f, 0.0f, 1.0f) : 1.0f;
					jjkcraft$renderArmSwing(poseStack, collector, playerState, HumanoidArm.RIGHT, 0.22f, 0.30f + tremor, -0.12f);
					jjkcraft$renderArmSwing(poseStack, collector, playerState, HumanoidArm.LEFT, -0.22f, 0.30f - tremor, 0.12f);
					if (fade > 0.03f) {
						poseStack.pushPose();
						poseStack.translate(0.0f, -0.04f, -1.25f + push);
						HandOrbRenderer.submitVolumetricHandOrb(
							poseStack,
							collector,
							HandOrbRenderer.OrbColor.PURPLE,
							age,
							fade,
							(0.55f + grow * 0.50f) + pausePulse
						);
						poseStack.popPose();
					}
				} else {
					// Contrecoup (2,0s) : mains basses et tremblantes
					float slump = Mth.sin(age * 0.35f) * 0.025f;
					poseStack.pushPose();
					poseStack.translate(0.10f, -0.28f + slump, 0.0f);
					this.jjkcraft$invokeRenderPlayerArm(poseStack, collector, FULL_BRIGHT_LIGHT, 0.0f, 0.0f, HumanoidArm.RIGHT, playerState);
					poseStack.popPose();
					poseStack.pushPose();
					poseStack.translate(-0.10f, -0.28f - slump, 0.0f);
					this.jjkcraft$invokeRenderPlayerArm(poseStack, collector, FULL_BRIGHT_LIGHT, 0.0f, 0.0f, HumanoidArm.LEFT, playerState);
					poseStack.popPose();
				}
			}
			case GojoSkillManager.SKILL_UNLIMITED_VOID -> {
				if (phase <= 1) {
					poseStack.pushPose();
					poseStack.translate(-0.28f + tremor, 0.22f, -0.09f);
					this.jjkcraft$invokeRenderPlayerArm(poseStack, collector, FULL_BRIGHT_LIGHT, 0.0f, 0.0f, HumanoidArm.RIGHT, playerState);
					poseStack.popPose();
				}
			}
			default -> {
				// no-op
			}
		}
	}

	private static final float SHOULDER_X = 0.45f;
	private static final float SHOULDER_Y = -0.95f;
	private static final float SHOULDER_Z = -0.15f;

	private void jjkcraft$renderArmSwing(
		PoseStack poseStack,
		SubmitNodeCollector submitNodeCollector,
		PlayerRenderState playerState,
		HumanoidArm arm,
		float yaw,
		float pitch,
		float roll
	) {
		float side = arm == HumanoidArm.RIGHT ? 1.0f : -1.0f;
		poseStack.pushPose();
		poseStack.translate(side * SHOULDER_X, SHOULDER_Y, SHOULDER_Z);
		poseStack.mulPose(new Matrix4f().rotateY(yaw).rotateX(pitch).rotateZ(roll));
		poseStack.translate(-side * SHOULDER_X, -SHOULDER_Y, -SHOULDER_Z);
		this.jjkcraft$invokeRenderPlayerArm(
			poseStack, submitNodeCollector, FULL_BRIGHT_LIGHT, 0.0f, 0.0f, arm, playerState
		);
		poseStack.popPose();
	}

	private float[] jjkcraft$strikePose(float u, float[] start, float[] end) {
		float[] out = new float[3];
		if (u <= 0.0f || u >= 1.0f) {
			return out;
		}
		for (int i = 0; i < 3; i++) {
			if (u < 0.28f) {
				float k = u / 0.28f;
				k = k * k * (3.0f - 2.0f * k);
				out[i] = Mth.lerp(k, 0.0f, start[i]);
			} else if (u < 0.72f) {
				float k = (u - 0.28f) / 0.44f;
				k = 1.0f - (1.0f - k) * (1.0f - k) * (1.0f - k);
				out[i] = Mth.lerp(k, start[i], end[i]);
			} else {
				float k = (u - 0.72f) / 0.28f;
				k = k * k * (3.0f - 2.0f * k);
				out[i] = Mth.lerp(k, end[i], 0.0f);
			}
		}
		return out;
	}

	private void renderSukunaFirstPersonHands(
		float partialTick,
		PoseStack poseStack,
		SubmitNodeCollector submitNodeCollector,
		PlayerRenderState playerState
	) {
		int slashMode = ClientSukunaAnimState.getLocalSlashMode();
		if (slashMode == SukunaAnimPayload.MODE_FUGA_CHARGE) {
			float p = ClientSukunaAnimState.getLocalSlashProgress(partialTick);
			float draw = Mth.clamp(p / 0.82f, 0.0f, 1.0f);
			float pulse = Mth.sin(draw * (float) Math.PI);
			jjkcraft$renderArmSwing(poseStack, submitNodeCollector, playerState, HumanoidArm.LEFT,
				-0.52f - 0.12f * draw, -1.08f - 0.18f * draw - 0.035f * pulse, -0.48f - 0.04f * draw);
			jjkcraft$renderArmSwing(poseStack, submitNodeCollector, playerState, HumanoidArm.RIGHT,
				-1.02f - 0.30f * draw, -0.92f - 0.46f * draw - 0.035f * pulse, 0.48f + 0.04f * draw);
			return;
		}
		if (slashMode == SukunaAnimPayload.MODE_FUGA_RELEASE) {
			float p = ClientSukunaAnimState.getLocalSlashProgress(partialTick);
			float release = p * p * (3.0f - 2.0f * p);
			float flick = Mth.sin(release * (float) Math.PI);
			jjkcraft$renderArmSwing(poseStack, submitNodeCollector, playerState, HumanoidArm.RIGHT,
				Mth.lerp(release, -1.28f, -0.22f), Mth.lerp(release, -1.36f, -0.48f) - 0.18f * flick, 0.42f * (1.0f - release));
			jjkcraft$renderArmSwing(poseStack, submitNodeCollector, playerState, HumanoidArm.LEFT,
				Mth.lerp(release, -0.62f, -0.18f), Mth.lerp(release, -1.22f, -0.66f), -0.38f * (1.0f - release));
			return;
		}
		if (slashMode == SukunaAnimPayload.MODE_REALITY_CHARGE) {
			float p = ClientSukunaAnimState.getLocalSlashProgress(partialTick);
			float gather = Mth.clamp(p / 0.78f, 0.0f, 1.0f);
			gather = gather * gather * (3.0f - 2.0f * gather);
			float pulse = Mth.sin(gather * (float) Math.PI);
			jjkcraft$renderArmSwing(poseStack, submitNodeCollector, playerState, HumanoidArm.RIGHT,
				-0.82f - 0.28f * gather, -0.72f - 0.10f * gather - 0.06f * pulse, 0.42f + 0.08f * gather);
			jjkcraft$renderArmSwing(poseStack, submitNodeCollector, playerState, HumanoidArm.LEFT,
				-1.05f - 0.24f * gather, -0.78f - 0.10f * gather - 0.06f * pulse, 0.38f + 0.08f * gather);
			return;
		}
		if (slashMode == SukunaAnimPayload.MODE_REALITY_RELEASE) {
			float p = ClientSukunaAnimState.getLocalSlashProgress(partialTick);
			float sweep = p * p * (3.0f - 2.0f * p);
			jjkcraft$renderArmSwing(poseStack, submitNodeCollector, playerState, HumanoidArm.RIGHT,
				Mth.lerp(sweep, -1.10f, -0.12f), Mth.lerp(sweep, -0.92f, -1.86f), Mth.lerp(sweep, 0.48f, 0.12f));
			jjkcraft$renderArmSwing(poseStack, submitNodeCollector, playerState, HumanoidArm.LEFT,
				Mth.lerp(sweep, -1.34f, 0.12f), Mth.lerp(sweep, -0.98f, -1.72f), Mth.lerp(sweep, 0.46f, -0.12f));
			return;
		}
		if (slashMode == 0) {
			float p = ClientSukunaAnimState.getLocalSlashProgress(partialTick);
			float uRight = Mth.clamp(p / 0.64f, 0.0f, 1.0f);
			float uLeft = Mth.clamp((p - 0.20f) / 0.64f, 0.0f, 1.0f);
			float[] right = jjkcraft$strikePose(uRight,
				new float[] { -0.35f, 0.70f, -0.15f },
				new float[] { 1.05f, -0.10f, 0.35f });
			float[] left = jjkcraft$strikePose(uLeft,
				new float[] { 0.35f, 0.70f, 0.15f },
				new float[] { -1.05f, -0.10f, -0.35f });
			jjkcraft$renderArmSwing(poseStack, submitNodeCollector, playerState, HumanoidArm.RIGHT, right[0], right[1], right[2]);
			jjkcraft$renderArmSwing(poseStack, submitNodeCollector, playerState, HumanoidArm.LEFT, left[0], left[1], left[2]);
			return;
		}
		if (slashMode == 1) {
			float p = ClientSukunaAnimState.getLocalSlashProgress(partialTick);
			float roll = ClientSukunaAnimState.getLocalActiveRoll();
			float dx = Mth.cos(roll);
			float dyUp = -Mth.sin(roll);
			float lineAngle = dx >= 0.0f ? (float) Math.atan2(dyUp, dx) : (float) Math.atan2(-dyUp, -dx);
			float tilt = -lineAngle * 0.35f;
			float[] right = jjkcraft$strikePose(p,
				new float[] { 0.25f + dx * 0.80f, 0.25f - dyUp * 0.50f, tilt },
				new float[] { 0.25f - dx * 0.80f, 0.25f + dyUp * 0.50f, tilt });
			jjkcraft$renderArmSwing(poseStack, submitNodeCollector, playerState, HumanoidArm.RIGHT, right[0], right[1], right[2]);
			jjkcraft$renderArmSwing(poseStack, submitNodeCollector, playerState, HumanoidArm.LEFT, -0.15f, 0.15f, 0.0f);
			return;
		}
		if (slashMode == SukunaAnimPayload.MODE_CLEAVE_SNAP) {
			float p = ClientSukunaAnimState.getLocalSlashProgress(partialTick);
			float raise = Mth.clamp(p / 0.48f, 0.0f, 1.0f);
			float settle = Mth.clamp((p - 0.72f) / 0.28f, 0.0f, 1.0f);
			float snapPhase = Mth.clamp((p - 0.46f) / 0.27f, 0.0f, 1.0f);
			float snap = Mth.sin(snapPhase * (float) Math.PI);
			float pitch = Mth.lerp(settle, Mth.lerp(raise, -0.25f, -2.72f) - 0.22f * snap, -2.62f);
			float yaw = -0.20f + snap * 0.14f;
			jjkcraft$renderArmSwing(poseStack, submitNodeCollector, playerState, HumanoidArm.RIGHT, yaw, pitch, -0.08f);
			return;
		}
		float blend = ClientSukunaAnimState.getLocalHoldBlend();
		float holdTicks = ClientSukunaAnimState.getLocalHoldTicks() + partialTick;
		float tremor = Mth.sin(holdTicks * 0.85f) * 0.015f * blend;
		jjkcraft$renderArmSwing(poseStack, submitNodeCollector, playerState, HumanoidArm.RIGHT,
			0.10f * blend, 0.45f * blend + tremor, 0.0f);
		jjkcraft$renderArmSwing(poseStack, submitNodeCollector, playerState, HumanoidArm.LEFT,
			-0.20f * blend, 0.20f * blend, 0.0f);
	}
}
