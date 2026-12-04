package com.jjkcraft.client.render;

import net.minecraft.client.renderer.entity.state.EntityRenderState;

import java.util.ArrayList;
import java.util.List;

public class DomainExpansionRenderState extends EntityRenderState {
	public int phase;
	public float ageTicks;
	public float phaseTicks;
	public float radius;
	public float facingYaw;
	public boolean viewerInside;
	public boolean firstPerson;
	/** Vrai si la camera locale est posee ailleurs (monde d'ailleurs du Vide Illimite). */
	public boolean ghostView;
	/** Opacite du monde d'ailleurs : la transition est dessinee avec (1 - ghostOpacity). */
	public float ghostOpacity;
	public float skyOffsetX;
	public float skyOffsetY;
	public float skyOffsetZ;
	public float camRelX;
	public float camRelY;
	public float camRelZ;
	public final List<CapturedVisual> capturedOffsets = new ArrayList<>();

	public record CapturedVisual(float relX, float relY, float relZ, float height, int seed) {}
}
