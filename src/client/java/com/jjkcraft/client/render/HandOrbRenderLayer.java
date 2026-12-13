package com.jjkcraft.client.render;

import com.jjkcraft.spell.GojoSkillManager;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/**
 * Couche de rendu 3ème personne : place les orbes (Bleu, Rouge, Pourpre),
 * faisceaux d'attraction et rémanences pour les 8 techniques de Gojo.
 */
public class HandOrbRenderLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
	public HandOrbRenderLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
		super(parent);
	}

	@Override
	public void submit(
		PoseStack poseStack,
		SubmitNodeCollector collector,
		int packedLight,
		AvatarRenderState state,
		float yRot,
		float xRot
	) {
		if (!(state instanceof AvatarRenderStateDuck duck)) {
			return;
		}

		int skillId = duck.jjkcraft$getGojoSkillId();
		if (skillId > 0) {
			renderGojoSkillThirdPersonVfx(poseStack, collector, duck, skillId, xRot);
			return;
		}

		float blend = duck.jjkcraft$getChannelBlend();
		if (blend <= 0.02f) {
			return;
		}

		boolean redMode = duck.jjkcraft$isChannelRed();
		float ageTicks = duck.jjkcraft$getChannelAgeTicks();

		poseStack.pushPose();
		float pitchRad = Mth.clamp(xRot, -60.0f, 60.0f) * ((float) Math.PI / 180.0f);
		poseStack.translate(0.0f, 0.34f + Mth.sin(pitchRad) * 0.25f, -0.64f);
		poseStack.mulPose(new Matrix4f().rotateX(pitchRad * 0.5f));

		HandOrbRenderer.submitHandOrb(
			poseStack,
			collector,
			redMode,
			ageTicks,
			blend,
			0.38f
		);
		poseStack.popPose();
	}

	private static void renderGojoSkillThirdPersonVfx(
		PoseStack poseStack,
		SubmitNodeCollector collector,
		AvatarRenderStateDuck duck,
		int skillId,
		float xRot
	) {
		int phase = duck.jjkcraft$getGojoSkillPhase();
		float age = duck.jjkcraft$getGojoSkillAge();
		float pitchRad = Mth.clamp(xRot, -60.0f, 60.0f) * ((float) Math.PI / 180.0f);

		switch (skillId) {
			case GojoSkillManager.SKILL_RED_REPULSE -> {
				if (phase <= 1) {
					float blend = Mth.clamp(age / 3.0f, 0.35f, 1.0f);
					poseStack.pushPose();
					poseStack.translate(0.0f, 0.35f, -0.35f);
					HandOrbRenderer.submitOrb(poseStack, collector, HandOrbRenderer.OrbColor.RED, age, blend, 0.28f + 0.10f * blend);
					poseStack.popPose();
				}
			}
			case GojoSkillManager.SKILL_BLUE_GRASP -> {
				if (phase <= 2) {
					float hx = -0.34f;
					float hy = 0.22f + Mth.sin(pitchRad) * 0.22f;
					float hz = -0.62f;
					poseStack.pushPose();
					poseStack.translate(hx, hy, hz);
					HandOrbRenderer.submitOrb(poseStack, collector, HandOrbRenderer.OrbColor.BLUE, age, 1.0f, 0.26f);
					poseStack.popPose();

					if (duck.jjkcraft$hasGojoTarget()) {
						HandOrbRenderer.submitTetherBeam(
							poseStack,
							collector,
							hx, hy, hz,
							duck.jjkcraft$getGojoTargetRelX(),
							duck.jjkcraft$getGojoTargetRelY(),
							duck.jjkcraft$getGojoTargetRelZ(),
							age,
							phase == 2 ? 1.0f : 0.78f
						);
					}
				}
			}
			case GojoSkillManager.SKILL_INFINITY_FLASH -> {
				float fade = phase == 0 ? 0.55f : (phase == 1 ? 0.95f : Mth.clamp(1.0f - (age - 5.0f) / 5.0f, 0.0f, 0.85f));
				HandOrbRenderer.submitAfterimageGhost(
					poseStack,
					collector,
					duck.jjkcraft$getGojoOriginRelX(),
					duck.jjkcraft$getGojoOriginRelY(),
					duck.jjkcraft$getGojoOriginRelZ(),
					age,
					fade
				);
			}
			case GojoSkillManager.SKILL_RED_DETONATION -> {
				if (phase <= 1) {
					float k = Mth.clamp(age / 5.0f, 0.3f, 1.0f);
					poseStack.pushPose();
					poseStack.translate(-0.42f, 0.15f, -0.22f);
					HandOrbRenderer.submitOrb(poseStack, collector, HandOrbRenderer.OrbColor.RED, age, k, 0.28f);
					poseStack.popPose();
				}
			}
			case GojoSkillManager.SKILL_BLUE_SINGULARITY -> {
				if (phase <= 1) {
					float grow = Mth.clamp(age / 7.5f, 0.2f, 1.0f);
					poseStack.pushPose();
					poseStack.translate(0.0f, 0.26f + Mth.sin(pitchRad) * 0.2f, -0.78f);
					HandOrbRenderer.submitOrb(poseStack, collector, HandOrbRenderer.OrbColor.BLUE, age, 1.0f, 0.28f + grow * 0.44f);
					poseStack.popPose();
				}
			}
			case GojoSkillManager.SKILL_CRIMSON_ORBIT -> {
				if (phase <= 1) {
					float grow = Mth.clamp(age / 7.0f, 0.25f, 1.0f);
					poseStack.pushPose();
					poseStack.translate(-0.28f, -0.82f, -0.10f);
					HandOrbRenderer.submitOrb(poseStack, collector, HandOrbRenderer.OrbColor.RED, age, grow, 0.34f + grow * 0.24f);
					poseStack.popPose();
				}
			}
			case GojoSkillManager.SKILL_HOLLOW_PURPLE -> {
				if (phase == 0) {
					float k = Mth.clamp(age / 5.5f, 0.25f, 1.0f);
					poseStack.pushPose();
					poseStack.translate(0.95f, 0.16f, -0.20f);
					HandOrbRenderer.submitOrb(poseStack, collector, HandOrbRenderer.OrbColor.BLUE, age, k, 0.38f);
					poseStack.popPose();
				} else if (phase == 1) {
					float k = Mth.clamp((age - 6.0f) / 5.5f, 0.25f, 1.0f);
					poseStack.pushPose();
					poseStack.translate(0.95f, 0.16f, -0.20f);
					HandOrbRenderer.submitOrb(poseStack, collector, HandOrbRenderer.OrbColor.BLUE, age, 1.0f, 0.38f);
					poseStack.popPose();
					poseStack.pushPose();
					poseStack.translate(-0.95f, 0.16f, -0.20f);
					HandOrbRenderer.submitOrb(poseStack, collector, HandOrbRenderer.OrbColor.RED, age, k, 0.38f);
					poseStack.popPose();
				} else if (phase == 2) {
					float conv = Mth.clamp((age - 12.0f) / 8.0f, 0.0f, 1.0f);
					float sep = 0.95f * (1.0f - conv);
					poseStack.pushPose();
					poseStack.translate(sep, 0.18f, Mth.lerp(conv, -0.20f, -0.78f));
					HandOrbRenderer.submitOrb(poseStack, collector, HandOrbRenderer.OrbColor.BLUE, age, 1.0f - conv * 0.35f, 0.38f);
					poseStack.popPose();
					poseStack.pushPose();
					poseStack.translate(-sep, 0.18f, Mth.lerp(conv, -0.20f, -0.78f));
					HandOrbRenderer.submitOrb(poseStack, collector, HandOrbRenderer.OrbColor.RED, age, 1.0f - conv * 0.35f, 0.38f);
					poseStack.popPose();
				} else if (phase >= 3 && phase <= 5) {
					float grow = Mth.clamp((age - 20.0f) / 10.0f, 0.25f, 1.0f);
					float fade = phase == 5 ? Mth.clamp(1.0f - (age - 33.0f) / 5.0f, 0.0f, 1.0f) : 1.0f;
					poseStack.pushPose();
					poseStack.translate(0.0f, 0.18f + Mth.sin(pitchRad) * 0.25f, -0.88f);
					HandOrbRenderer.submitOrb(poseStack, collector, HandOrbRenderer.OrbColor.PURPLE, age, fade, 0.34f + grow * 0.42f);
					poseStack.popPose();
				}
			}
			case GojoSkillManager.SKILL_UNLIMITED_VOID -> {
				if (phase <= 1) {
					poseStack.pushPose();
					poseStack.translate(-0.18f, -0.14f, -0.52f);
					HandOrbRenderer.submitOrb(poseStack, collector, HandOrbRenderer.OrbColor.PURPLE, age, 0.72f, 0.20f);
					poseStack.popPose();
				}
			}
			default -> {
				// no-op
			}
		}
	}
}
