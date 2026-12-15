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
 * - BODY : lit le skin du joueur, le rend presque noir et trace ses contours interieurs en blanc ;
 * - HULL : contour blanc exterieur autour de la silhouette.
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
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
            .withPrimitiveTopology(PrimitiveTopology.QUADS)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withCull(false)
            .build()
    );

    public static final RenderType HULL_TYPE = RenderType.create(
        "jjkcraft_black_knife_hull",
        RenderSetup.builder(HULL_SHADER).createRenderSetup()
    );

    private static final Map<Identifier, RenderType> BODY_TYPES = new HashMap<>();

    /** RenderType du corps pour un skin donne (une seule fois par skin, ensuite garde en memoire). */
    public static RenderType bodyType(Identifier skin) {
        return BODY_TYPES.computeIfAbsent(skin, texture -> RenderType.create(
            "jjkcraft_black_knife_body",
            RenderSetup.builder(BODY_SHADER).withTexture("Sampler0", texture).createRenderSetup()
        ));
    }

    public static void init() {}

    private BlackKnifePipelines() {}
}
