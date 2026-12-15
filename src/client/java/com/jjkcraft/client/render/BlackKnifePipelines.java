package com.jjkcraft.client.render;

import com.jjkcraft.JjkcraftMod;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;

import java.util.HashMap;
import java.util.Map;

/**
 * Shaders du Roaring Knight (Black Knife) :
 * - BODY : corps noir pur + visiere/details blancs style Roaring Knight (Deltarune) ;
 * - HULL : contour blanc tres fin autour de la silhouette (echantillonne Sampler0 pour ignorer les couches vides) ;
 * - ECHO : silhouette noire + contour blanc des echos figes a opacite egale (sans decalage HULL_PUSH_BLOCKS).
 * Format de sommet : POSITION_TEX_COLOR -> c.addVertex(pose, x, y, z).setUv(u, v).setColor(r, g, b, a).
 */
public final class BlackKnifePipelines {
    public static final RenderPipeline BODY_SHADER = RenderPipelines.register(
        RenderPipeline.builder(RenderPipelines.DRAGON_RAYS_SNIPPET)
            .withLocation(JjkcraftMod.id("pipeline/black_knife_body"))
            .withVertexShader(JjkcraftMod.id("core/jjkcraft_black_hole"))
            .withFragmentShader(JjkcraftMod.id("core/jjkcraft_knife_body"))
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
            .withPrimitiveTopology(PrimitiveTopology.QUADS)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withCull(false)
            .build()
    );

    public static final RenderPipeline HULL_SHADER = RenderPipelines.register(
        RenderPipeline.builder(RenderPipelines.DRAGON_RAYS_SNIPPET)
            .withLocation(JjkcraftMod.id("pipeline/black_knife_hull"))
            .withVertexShader(JjkcraftMod.id("core/jjkcraft_knife_hull"))
            .withFragmentShader(JjkcraftMod.id("core/jjkcraft_knife_hull"))
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
            .withPrimitiveTopology(PrimitiveTopology.QUADS)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withCull(false)
            .build()
    );

    public static final RenderPipeline ECHO_SHADER = RenderPipelines.register(
        RenderPipeline.builder(RenderPipelines.DRAGON_RAYS_SNIPPET)
            .withLocation(JjkcraftMod.id("pipeline/black_knife_echo"))
            .withVertexShader(JjkcraftMod.id("core/jjkcraft_black_hole"))
            .withFragmentShader(JjkcraftMod.id("core/jjkcraft_knife_hull"))
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
            .withPrimitiveTopology(PrimitiveTopology.QUADS)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withCull(false)
            .build()
    );

    private static final Map<Identifier, RenderType> BODY_TYPES = new HashMap<>();
    private static final Map<Identifier, RenderType> HULL_TYPES = new HashMap<>();
    private static final Map<Identifier, RenderType> ECHO_TYPES = new HashMap<>();

    /** RenderType du corps pour un skin donne (une seule fois par skin, ensuite garde en memoire). */
    public static RenderType bodyType(Identifier skin) {
        return BODY_TYPES.computeIfAbsent(skin, texture -> RenderType.create(
            "jjkcraft_black_knife_body",
            RenderSetup.builder(BODY_SHADER).withTexture("Sampler0", texture).createRenderSetup()
        ));
    }

    /** RenderType du contour exterieur pour un skin donne (permet de jeter les pixels transparents du chapeau/veste). */
    public static RenderType hullType(Identifier skin) {
        return HULL_TYPES.computeIfAbsent(skin, texture -> RenderType.create(
            "jjkcraft_black_knife_hull",
            RenderSetup.builder(HULL_SHADER).withTexture("Sampler0", texture).createRenderSetup()
        ));
    }

    /** RenderType dedie aux echos figes du Roaring Knight (noir + contour blanc a opacite identique). */
    public static RenderType echoType(Identifier skin) {
        return ECHO_TYPES.computeIfAbsent(skin, texture -> RenderType.create(
            "jjkcraft_black_knife_echo",
            RenderSetup.builder(ECHO_SHADER).withTexture("Sampler0", texture).createRenderSetup()
        ));
    }

    public static void init() {}

    private BlackKnifePipelines() {}
}
