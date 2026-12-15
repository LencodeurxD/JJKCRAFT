package com.jjkcraft.mixin;

import com.jjkcraft.character.JjkCharacter;
import com.jjkcraft.client.character.ClientCharacterState;
import com.jjkcraft.client.combat.DomainClientState;
import com.jjkcraft.client.combat.GojoIntroState;
import com.jjkcraft.client.combat.GuardClientState;
import com.jjkcraft.client.render.AvatarRenderStateDuck;
import com.jjkcraft.client.render.BlackKnifeAnimationHelper;
import com.jjkcraft.client.render.GojoAnimationHelper;
import com.jjkcraft.client.render.SukunaAnimationHelper;
import com.jjkcraft.network.SukunaAnimPayload;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HumanoidModel.class)
public abstract class HumanoidModelMixin<T extends HumanoidRenderState> {
	@Shadow @Final public ModelPart rightArm;
	@Shadow @Final public ModelPart leftArm;
	@Shadow @Final public ModelPart body;
	@Shadow @Final public ModelPart head;
	@Shadow @Final public ModelPart rightLeg;
	@Shadow @Final public ModelPart leftLeg;

	@Inject(method = "setupAnim", at = @At("TAIL"))
	private void jjkcraft$applyTwoHandedOrbPose(T state, CallbackInfo ci) {
		if (!(state instanceof AvatarRenderState avatarState) || !(avatarState instanceof AvatarRenderStateDuck duck)) {
			return;
		}

		int guardEntityId = duck.jjkcraft$isSukuna()
			? duck.jjkcraft$getSukunaEntityId()
			: duck.jjkcraft$getGojoEntityId();
		if ((duck.jjkcraft$isGojo() || duck.jjkcraft$isSukuna())
			&& GuardClientState.isGuardingEntity(guardEntityId)) {
			if (duck.jjkcraft$isSukuna()) {
				// Les quatre bras protegent le visage et le torse.
				this.rightArm.xRot = -1.38f;
				this.rightArm.yRot = -0.78f;
				this.rightArm.zRot = 0.18f;
				this.leftArm.xRot = -1.38f;
				this.leftArm.yRot = 0.78f;
				this.leftArm.zRot = -0.18f;
				SukunaAnimationHelper.syncGuardPose(duck);
			} else {
				// Garde de Gojo : bras croises devant le torse.
				this.rightArm.xRot = -1.25f;
				this.rightArm.yRot = -0.95f;
				this.rightArm.zRot = 0.10f;
				this.leftArm.xRot = -1.25f;
				this.leftArm.yRot = 0.95f;
				this.leftArm.zRot = -0.10f;
			}
			return;
		}

		float domainBlend = duck.jjkcraft$getDomainSignBlend();
		if (domainBlend > 0.02f) {
			float age = duck.jjkcraft$getDomainSignAgeTicks();
			float tremor = Mth.sin(age * 0.75f) * 0.025f;
			boolean sukunaSign = ClientCharacterState.get() == JjkCharacter.SUKUNA || DomainClientState.hasAnySukunaSign();
			if (sukunaSign) {
				// Mudra Enmaten de Sukuna (deux mains jointes devant le torse/visage)
				this.rightArm.xRot = Mth.lerp(domainBlend, this.rightArm.xRot, -1.35f + tremor);
				this.rightArm.yRot = Mth.lerp(domainBlend, this.rightArm.yRot, -0.58f);
				this.rightArm.zRot = Mth.lerp(domainBlend, this.rightArm.zRot, 0.28f);
				this.leftArm.xRot = Mth.lerp(domainBlend, this.leftArm.xRot, -1.35f - tremor);
				this.leftArm.yRot = Mth.lerp(domainBlend, this.leftArm.yRot, 0.58f);
				this.leftArm.zRot = Mth.lerp(domainBlend, this.leftArm.zRot, -0.28f);
				this.head.xRot = Mth.lerp(domainBlend, this.head.xRot, 0.08f);
			} else {
				// Mudra Taishakuten de Gojo
				this.rightArm.xRot = Mth.lerp(domainBlend, this.rightArm.xRot, -1.62f + tremor);
				this.rightArm.yRot = Mth.lerp(domainBlend, this.rightArm.yRot, 0.36f);
				this.rightArm.zRot = Mth.lerp(domainBlend, this.rightArm.zRot, -0.18f);
				this.leftArm.xRot = Mth.lerp(domainBlend, this.leftArm.xRot, 0.14f);
				this.head.xRot = Mth.lerp(domainBlend, this.head.xRot, -0.08f);
			}
			if (duck.jjkcraft$isSukuna()) {
				SukunaAnimationHelper.syncAuxiliaryPose(duck, domainBlend, false);
				SukunaAnimationHelper.syncAbilityBodyMotion(-2, 0.0f, 0.0f, age, domainBlend,
					this.body, this.rightLeg, this.leftLeg);
			}
			return;
		}

		int sukunaMode = duck.jjkcraft$getSukunaMode();
		float sukunaHoldBlend = duck.jjkcraft$getSukunaHoldBlend();
		if ((sukunaMode == 4 || sukunaMode == 5 || sukunaMode == SukunaAnimPayload.MODE_FUGA_CHARGE
			|| sukunaMode == SukunaAnimPayload.MODE_FUGA_RELEASE) && duck.jjkcraft$isSukuna()) {
			// Conserve idle/marche/course sous la pose speciale des quatre bras.
			if (!avatarState.isCrouching && avatarState.swimAmount <= 0.01f) {
				SukunaAnimationHelper.apply(avatarState, duck, this.head, this.body, this.rightArm, this.leftArm, this.rightLeg, this.leftLeg);
			} else {
				SukunaAnimationHelper.syncAuxiliaryPose(duck, 0.0f, avatarState.isCrouching);
			}

			float p = duck.jjkcraft$getSukunaProgress();
			float strength = Mth.sin(p * p * (3.0f - 2.0f * p) * (float) Math.PI);
			if (sukunaMode == 4 || sukunaMode == SukunaAnimPayload.MODE_FUGA_CHARGE) {
				float gather = Mth.clamp(p / 0.78f, 0.0f, 1.0f);
				gather = gather * gather * (3.0f - 2.0f * gather);
				if (sukunaMode == SukunaAnimPayload.MODE_FUGA_CHARGE) {
					float draw = Mth.clamp(p / 0.82f, 0.0f, 1.0f);
					this.rightArm.xRot = Mth.lerp(0.92f, this.rightArm.xRot, -0.92f - 0.46f * draw - 0.035f * strength);
					this.rightArm.yRot = Mth.lerp(0.92f, this.rightArm.yRot, -1.02f - 0.30f * draw);
					this.rightArm.zRot = Mth.lerp(0.92f, this.rightArm.zRot, 0.48f + 0.04f * draw);
					this.leftArm.xRot = Mth.lerp(0.92f, this.leftArm.xRot, -1.08f - 0.18f * draw - 0.035f * strength);
					this.leftArm.yRot = Mth.lerp(0.92f, this.leftArm.yRot, -0.52f - 0.12f * draw);
					this.leftArm.zRot = Mth.lerp(0.92f, this.leftArm.zRot, -0.48f - 0.04f * draw);
				} else {
					this.rightArm.xRot = Mth.lerp(0.9f, this.rightArm.xRot, -0.72f - 0.16f * gather - 0.05f * strength);
					this.rightArm.yRot = Mth.lerp(0.9f, this.rightArm.yRot, -0.88f - 0.30f * gather);
					this.rightArm.zRot = Mth.lerp(0.9f, this.rightArm.zRot, 0.42f + 0.08f * gather);
					this.leftArm.xRot = Mth.lerp(0.9f, this.leftArm.xRot, -0.78f - 0.18f * gather - 0.05f * strength);
					this.leftArm.yRot = Mth.lerp(0.9f, this.leftArm.yRot, -1.12f - 0.25f * gather);
					this.leftArm.zRot = Mth.lerp(0.9f, this.leftArm.zRot, 0.38f + 0.08f * gather);
				}
				this.body.yRot -= 0.28f + 0.08f * gather;
			} else {
				float sweep = p * p * (3.0f - 2.0f * p);
				if (sukunaMode == SukunaAnimPayload.MODE_FUGA_RELEASE) {
					float flick = Mth.sin(sweep * (float) Math.PI);
					this.rightArm.xRot = Mth.lerp(0.92f, this.rightArm.xRot, Mth.lerp(sweep, -1.32f, -0.46f) - 0.18f * flick);
					this.rightArm.yRot = Mth.lerp(0.92f, this.rightArm.yRot, Mth.lerp(sweep, -1.28f, -0.22f));
					this.rightArm.zRot = Mth.lerp(0.92f, this.rightArm.zRot, 0.42f * (1.0f - sweep));
					this.leftArm.xRot = Mth.lerp(0.92f, this.leftArm.xRot, Mth.lerp(sweep, -1.24f, -0.68f));
					this.leftArm.yRot = Mth.lerp(0.92f, this.leftArm.yRot, Mth.lerp(sweep, -0.62f, -0.18f));
					this.leftArm.zRot = Mth.lerp(0.92f, this.leftArm.zRot, -0.38f * (1.0f - sweep));
					this.body.yRot -= 0.20f * (1.0f - sweep);
					SukunaAnimationHelper.syncRealitySlashPose(duck, sukunaMode, p);
					SukunaAnimationHelper.syncAbilityBodyMotion(sukunaMode, p, sukunaHoldBlend,
						duck.jjkcraft$getSukunaHoldTicks(), 0.0f, this.body, this.rightLeg, this.leftLeg);
					return;
				}
				this.rightArm.xRot = Mth.lerp(0.92f, this.rightArm.xRot, Mth.lerp(sweep, -0.88f, -1.86f));
				this.rightArm.yRot = Mth.lerp(0.92f, this.rightArm.yRot, Mth.lerp(sweep, -1.12f, -0.12f));
				this.rightArm.zRot = Mth.lerp(0.92f, this.rightArm.zRot, Mth.lerp(sweep, 0.48f, 0.12f));
				this.leftArm.xRot = Mth.lerp(0.92f, this.leftArm.xRot, Mth.lerp(sweep, -0.96f, -1.72f));
				this.leftArm.yRot = Mth.lerp(0.92f, this.leftArm.yRot, Mth.lerp(sweep, -1.35f, 0.12f));
				this.leftArm.zRot = Mth.lerp(0.92f, this.leftArm.zRot, Mth.lerp(sweep, 0.46f, -0.12f));
				this.body.yRot -= Mth.lerp(sweep, 0.30f, -0.18f);
			}
			SukunaAnimationHelper.syncRealitySlashPose(duck, sukunaMode, p);
			SukunaAnimationHelper.syncAbilityBodyMotion(sukunaMode, p, sukunaHoldBlend,
				duck.jjkcraft$getSukunaHoldTicks(), 0.0f, this.body, this.rightLeg, this.leftLeg);
			return;
		}
		if (sukunaMode == 3 && duck.jjkcraft$isSukuna()) {
			// Garde d'abord la pose procedurale courante de Sukuna (idle, marche ou course).
			if (!avatarState.isCrouching && avatarState.swimAmount <= 0.01f) {
				SukunaAnimationHelper.apply(avatarState, duck, this.head, this.body, this.rightArm, this.leftArm, this.rightLeg, this.leftLeg);
			} else {
				SukunaAnimationHelper.syncAuxiliaryPose(duck, 0.0f, avatarState.isCrouching);
			}

			// Cleave ne remplace que le bras superieur droit; les autres membres gardent leur pose.
			float p = duck.jjkcraft$getSukunaProgress();
			float raise = Mth.clamp(p / 0.48f, 0.0f, 1.0f);
			float settle = Mth.clamp((p - 0.72f) / 0.28f, 0.0f, 1.0f);
			float snapPhase = Mth.clamp((p - 0.46f) / 0.27f, 0.0f, 1.0f);
			float snap = Mth.sin(snapPhase * (float) Math.PI);
			float overhead = Mth.lerp(raise, -0.30f, -2.72f) - 0.22f * snap;
			overhead = Mth.lerp(settle, overhead, -2.62f);
			float pitchRad = avatarState.xRot * ((float) Math.PI / 180.0f) * 0.55f;
			this.rightArm.xRot = Mth.lerp(0.9f, this.rightArm.xRot, overhead + pitchRad * 0.15f);
			this.rightArm.yRot = Mth.lerp(0.9f, this.rightArm.yRot, -0.22f + snap * 0.14f);
			this.rightArm.zRot = Mth.lerp(0.9f, this.rightArm.zRot, -0.08f);
			SukunaAnimationHelper.syncAbilityBodyMotion(sukunaMode, duck.jjkcraft$getSukunaProgress(),
				sukunaHoldBlend, duck.jjkcraft$getSukunaHoldTicks(), 0.0f, this.body, this.rightLeg, this.leftLeg);
			return;
		}
		if (sukunaMode >= 0 || sukunaHoldBlend > 0.02f) {
			applySukunaThirdPersonPose(avatarState, duck, sukunaMode, sukunaHoldBlend);
			if (duck.jjkcraft$isSukuna()) {
				SukunaAnimationHelper.syncActiveSkillArms(avatarState, duck, sukunaMode, duck.jjkcraft$getSukunaProgress(), sukunaHoldBlend, this.body);
				SukunaAnimationHelper.syncAbilityBodyMotion(sukunaMode, duck.jjkcraft$getSukunaProgress(),
					sukunaHoldBlend, duck.jjkcraft$getSukunaHoldTicks(), 0.0f, this.body, this.rightLeg, this.leftLeg);
			}
			return;
		}

		float blend = duck.jjkcraft$getChannelBlend();
		if (blend <= 0.02f) {
			if (duck.jjkcraft$isBlackKnife()) {
				BlackKnifeAnimationHelper.apply(avatarState, duck, this.head, this.body, this.rightArm, this.leftArm, this.rightLeg, this.leftLeg);
				return;
			}
			boolean gojoSkillActive = duck.jjkcraft$getGojoSkillId() > 0;
			if (duck.jjkcraft$isGojo() && (gojoSkillActive || (!avatarState.isCrouching && avatarState.swimAmount <= 0.01f))) {
				GojoAnimationHelper.apply(avatarState, duck, this.head, this.body, this.rightArm, this.leftArm, this.rightLeg, this.leftLeg);
				applyGojoIntroPose(duck);
				return;
			}
			if (duck.jjkcraft$isSukuna()) {
				if (!avatarState.isCrouching && avatarState.swimAmount <= 0.01f) {
					SukunaAnimationHelper.apply(avatarState, duck, this.head, this.body, this.rightArm, this.leftArm, this.rightLeg, this.leftLeg);
				} else {
					SukunaAnimationHelper.syncAuxiliaryPose(duck, 0.0f, avatarState.isCrouching);
				}
				return;
			}
			if (duck.jjkcraft$isCharacter74()) {
				float still = 1.0f - Mth.clamp(duck.jjkcraft$getMoveSpeed74() * 4.0f, 0.0f, 0.85f);
				this.rightArm.xRot = Mth.lerp(0.35f * still, this.rightArm.xRot, -0.34f);
				this.rightArm.yRot = Mth.lerp(0.35f * still, this.rightArm.yRot, -0.18f);
			}
			return;
		}
		boolean redMode = duck.jjkcraft$isChannelRed();
		float age = duck.jjkcraft$getChannelAgeTicks();
		float pitchRad = avatarState.xRot * ((float) Math.PI / 180.0f) * 0.65f;
		float tremor = Mth.sin(age * (redMode ? 0.85f : 0.45f)) * (redMode ? 0.045f : 0.022f);
		float targetX = (redMode ? -1.48f : -1.28f) + pitchRad + tremor;
		float targetY = redMode ? 0.20f : 0.38f;
		float targetZ = redMode ? -0.06f : 0.14f;
		this.rightArm.xRot = Mth.lerp(blend, this.rightArm.xRot, targetX);
		this.leftArm.xRot = Mth.lerp(blend, this.leftArm.xRot, targetX - tremor * 0.5f);
		this.rightArm.yRot = Mth.lerp(blend, this.rightArm.yRot, -targetY);
		this.leftArm.yRot = Mth.lerp(blend, this.leftArm.yRot, targetY);
		this.rightArm.zRot = Mth.lerp(blend, this.rightArm.zRot, targetZ);
		this.leftArm.zRot = Mth.lerp(blend, this.leftArm.zRot, -targetZ);
		this.body.xRot = Mth.lerp(blend, this.body.xRot, redMode ? 0.10f : -0.06f);
	}

	/**
	 * Pose de l'animation d'entree de Gojo (« Nah, I'd win. ») : le joueur local et les autres joueurs (multijoueur).
	 * Deux poses se fondent l'une dans l'autre :
	 *  - pose FLOTTANTE pendant la descente : mains dans les poches, corps droit, menton legerement baisse ;
	 *  - pose FINALE a l'atterrissage : main gauche dans la poche, main droite levee, tete penchee.
	 * Les valeurs de rotation sont en radians ; modifie-les ici pour ajuster les poses.
	 */
	private void applyGojoIntroPose(AvatarRenderStateDuck duck) {
		float age = duck.jjkcraft$getGojoAgeTicks();
		int id = duck.jjkcraft$getGojoEntityId();
		float blend = GojoIntroState.getPoseBlend(id, age);
		if (blend <= 0.01f) {
			return;
		}
		// Pas de pose si une technique ou un coup M1 est en cours
		if (duck.jjkcraft$getGojoSkillId() > 0 || duck.jjkcraft$getGojoM1Progress() >= 0.0f) {
			return;
		}
		float salute = GojoIntroState.getSaluteBlend(id, age);
		float poseAge = GojoIntroState.getPoseAge(id, age);
		float wave = Mth.sin(poseAge * 0.30f) * 0.04f * salute;
		float sway = Mth.sin(poseAge * 0.18f) * (1.0f - salute);

		// --- pose flottante : les deux mains dans les poches, jambes qui pendent tres legerement
		float fLeftArmX = 0.30f, fLeftArmY = 0.20f, fLeftArmZ = 0.12f;
		float fRightArmX = 0.30f, fRightArmY = -0.20f, fRightArmZ = -0.12f;
		float fHeadX = 0.10f, fHeadZ = 0.0f;
		float fBodyX = -0.04f;
		float fLeftLegX = 0.07f + sway * 0.03f;
		float fRightLegX = -0.05f - sway * 0.03f;

		// --- pose finale : main gauche dans la poche, main droite levee a hauteur de la tete (petit salut), tete penchee
		float sLeftArmX = 0.30f, sLeftArmY = 0.20f, sLeftArmZ = 0.12f;
		float sRightArmX = -2.55f + wave, sRightArmY = 0.10f, sRightArmZ = 0.30f + wave;
		float sHeadX = 0.0f, sHeadZ = 0.16f;
		float sBodyX = 0.0f;
		float sLeftLegX = 0.0f;
		float sRightLegX = 0.0f;

		this.leftArm.xRot = Mth.lerp(blend, this.leftArm.xRot, Mth.lerp(salute, fLeftArmX, sLeftArmX));
		this.leftArm.yRot = Mth.lerp(blend, this.leftArm.yRot, Mth.lerp(salute, fLeftArmY, sLeftArmY));
		this.leftArm.zRot = Mth.lerp(blend, this.leftArm.zRot, Mth.lerp(salute, fLeftArmZ, sLeftArmZ));
		this.rightArm.xRot = Mth.lerp(blend, this.rightArm.xRot, Mth.lerp(salute, fRightArmX, sRightArmX));
		this.rightArm.yRot = Mth.lerp(blend, this.rightArm.yRot, Mth.lerp(salute, fRightArmY, sRightArmY));
		this.rightArm.zRot = Mth.lerp(blend, this.rightArm.zRot, Mth.lerp(salute, fRightArmZ, sRightArmZ));
		this.head.xRot = Mth.lerp(blend, this.head.xRot, Mth.lerp(salute, fHeadX, sHeadX));
		this.head.zRot = Mth.lerp(blend, this.head.zRot, Mth.lerp(salute, fHeadZ, sHeadZ));
		this.body.xRot = Mth.lerp(blend, this.body.xRot, Mth.lerp(salute, fBodyX, sBodyX));
		this.leftLeg.xRot = Mth.lerp(blend, this.leftLeg.xRot, Mth.lerp(salute, fLeftLegX, sLeftLegX));
		this.rightLeg.xRot = Mth.lerp(blend, this.rightLeg.xRot, Mth.lerp(salute, fRightLegX, sRightLegX));
	}

	private void applySukunaThirdPersonPose(
		AvatarRenderState avatarState,
		AvatarRenderStateDuck duck,
		int sukunaMode,
		float holdBlend
	) {
		float pitchRad = avatarState.xRot * ((float) Math.PI / 180.0f) * 0.55f;
		float roll = duck.jjkcraft$getSukunaRoll();
		if (sukunaMode == 0) {
			float p = duck.jjkcraft$getSukunaProgress();
			float env = Mth.sin(p * (float) Math.PI);
			float p1 = Mth.clamp(p / 0.52f, 0.0f, 1.0f);
			float s1 = 1.0f - (1.0f - p1) * (1.0f - p1);
			float p2 = Mth.clamp((p - 0.24f) / 0.68f, 0.0f, 1.0f);
			float s2 = 1.0f - (1.0f - p2) * (1.0f - p2);
			float rWeight = env * (1.0f - p1 * 0.15f);
			float lWeight = p2 > 0.0f ? Mth.sin(p2 * (float) Math.PI) : 0.0f;
			this.rightArm.xRot = Mth.lerp(rWeight, this.rightArm.xRot, Mth.lerp(s1, -2.25f, -0.45f) + pitchRad);
			this.rightArm.yRot = Mth.lerp(rWeight, this.rightArm.yRot, Mth.lerp(s1, 0.65f, -0.90f));
			this.rightArm.zRot = Mth.lerp(rWeight, this.rightArm.zRot, Mth.lerp(s1, 0.55f, -0.10f));
			if (lWeight > 0.01f) {
				this.leftArm.xRot = Mth.lerp(lWeight, this.leftArm.xRot, Mth.lerp(s2, -2.25f, -0.45f) + pitchRad);
				this.leftArm.yRot = Mth.lerp(lWeight, this.leftArm.yRot, Mth.lerp(s2, -0.65f, 0.90f));
				this.leftArm.zRot = Mth.lerp(lWeight, this.leftArm.zRot, Mth.lerp(s2, -0.55f, 0.10f));
			}
			this.body.yRot = Mth.lerp(env, this.body.yRot, Mth.lerp(p, 0.30f, -0.30f));
			this.body.xRot = Mth.lerp(env, this.body.xRot, 0.14f);
			return;
		}
		if (sukunaMode == 1) {
			float p = duck.jjkcraft$getSukunaProgress();
			float env = Mth.sin(p * (float) Math.PI);
			float sweep = 1.0f - (1.0f - p) * (1.0f - p);
			float dx = Mth.cos(roll);
			float dyUp = -Mth.sin(roll);
			float startX = -1.45f + 0.55f * dyUp;
			float endX = -1.45f - 0.55f * dyUp;
			float startY = 0.15f - 0.75f * dx;
			float endY = 0.15f + 0.75f * dx;
			this.rightArm.xRot = Mth.lerp(env, this.rightArm.xRot, Mth.lerp(sweep, startX, endX) + pitchRad);
			this.rightArm.yRot = Mth.lerp(env, this.rightArm.yRot, Mth.lerp(sweep, startY, endY));
			this.rightArm.zRot = Mth.lerp(env, this.rightArm.zRot, 0.20f);
			this.leftArm.xRot = Mth.lerp(env * 0.65f, this.leftArm.xRot, 0.28f);
			this.body.yRot = Mth.lerp(env, this.body.yRot, Mth.lerp(sweep, -0.22f * dx, 0.22f * dx));
			this.body.xRot = Mth.lerp(env, this.body.xRot, 0.14f);
			return;
		}
		if (sukunaMode == 3) {
			float p = duck.jjkcraft$getSukunaProgress();
			float raise = Mth.clamp(p / 0.48f, 0.0f, 1.0f);
			float settle = Mth.clamp((p - 0.72f) / 0.28f, 0.0f, 1.0f);
			float snapPhase = Mth.clamp((p - 0.46f) / 0.27f, 0.0f, 1.0f);
			float snap = Mth.sin(snapPhase * (float) Math.PI);
			float overhead = Mth.lerp(raise, -0.30f, -2.72f) - 0.22f * snap;
			overhead = Mth.lerp(settle, overhead, -2.62f);
			this.rightArm.xRot = Mth.lerp(0.9f, this.rightArm.xRot, overhead + pitchRad * 0.15f);
			this.rightArm.yRot = Mth.lerp(0.9f, this.rightArm.yRot, -0.22f + snap * 0.14f);
			this.rightArm.zRot = Mth.lerp(0.9f, this.rightArm.zRot, -0.08f);
			this.head.xRot = Mth.lerp(0.25f, this.head.xRot, -0.12f);
			this.body.xRot = Mth.lerp(0.35f, this.body.xRot, -0.04f);
			return;
		}
		float age = duck.jjkcraft$getSukunaHoldTicks();
		float tremor = Mth.sin(age * 0.7f) * 0.03f;
		this.rightArm.xRot = Mth.lerp(holdBlend, this.rightArm.xRot, -1.52f + pitchRad + tremor);
		this.rightArm.yRot = Mth.lerp(holdBlend, this.rightArm.yRot, 0.42f);
		this.rightArm.zRot = Mth.lerp(holdBlend, this.rightArm.zRot, 0.30f);
		this.leftArm.xRot = Mth.lerp(holdBlend * 0.8f, this.leftArm.xRot, -0.35f);
		this.leftArm.yRot = Mth.lerp(holdBlend * 0.8f, this.leftArm.yRot, -0.22f);
		this.body.yRot = Mth.lerp(holdBlend * 0.6f, this.body.yRot, -0.22f);
	}
}
