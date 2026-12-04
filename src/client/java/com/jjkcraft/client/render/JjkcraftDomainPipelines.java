package com.jjkcraft.client.render;

import com.jjkcraft.JjkcraftMod;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;

/**
 * Pipelines GLSL 3D RenderPearl pour Muryokusho (JJKCRAFT · Minecraft 26.3).
 * Format de sommet : DefaultVertexFormat.POSITION_TEX_COLOR -> c.addVertex(pose, x, y, z).setUv(u, v).setColor(r, g, b, a).
 */
public final class JjkcraftDomainPipelines {
    public static final RenderPipeline BLACK_HOLE_SHADER = RenderPipelines.register(
        RenderPipeline.builder(RenderPipelines.DRAGON_RAYS_SNIPPET)
            .withLocation(JjkcraftMod.id("pipeline/domain_black_hole"))
            .withVertexShader(JjkcraftMod.id("core/jjkcraft_black_hole"))
            .withFragmentShader(JjkcraftMod.id("core/jjkcraft_black_hole"))
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
            .withPrimitiveTopology(PrimitiveTopology.QUADS)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withCull(false)
            .build()
    );

    public static final RenderPipeline VOID_SKY_SHADER = RenderPipelines.register(
        RenderPipeline.builder(RenderPipelines.DRAGON_RAYS_SNIPPET)
            .withLocation(JjkcraftMod.id("pipeline/domain_void_sky"))
            .withVertexShader(JjkcraftMod.id("core/jjkcraft_void_sky"))
            .withFragmentShader(JjkcraftMod.id("core/jjkcraft_void_sky"))
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
            .withPrimitiveTopology(PrimitiveTopology.QUADS)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withCull(false)
            .build()
    );

    public static final RenderPipeline INK_DOME_SHADER = RenderPipelines.register(
        RenderPipeline.builder(RenderPipelines.DRAGON_RAYS_SNIPPET)
            .withLocation(JjkcraftMod.id("pipeline/domain_ink_dome"))
            .withVertexShader(JjkcraftMod.id("core/jjkcraft_black_hole"))
            .withFragmentShader(JjkcraftMod.id("core/jjkcraft_ink_dome"))
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
            .withPrimitiveTopology(PrimitiveTopology.QUADS)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withCull(false)
            .build()
    );

    public static final RenderPipeline WARP_BACKDROP_SHADER = RenderPipelines.register(
        RenderPipeline.builder(RenderPipelines.DRAGON_RAYS_SNIPPET)
            .withLocation(JjkcraftMod.id("pipeline/domain_warp_backdrop"))
            .withVertexShader(JjkcraftMod.id("core/jjkcraft_void_sky"))
            .withFragmentShader(JjkcraftMod.id("core/jjkcraft_warp_backdrop"))
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
            .withPrimitiveTopology(PrimitiveTopology.QUADS)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withCull(false)
            .build()
    );

    public static final RenderPipeline WARP_3D_BEAM_SHADER = RenderPipelines.register(
        RenderPipeline.builder(RenderPipelines.DRAGON_RAYS_SNIPPET)
            .withLocation(JjkcraftMod.id("pipeline/domain_warp_3d_beam"))
            .withVertexShader(JjkcraftMod.id("core/jjkcraft_black_hole"))
            .withFragmentShader(JjkcraftMod.id("core/jjkcraft_warp_tunnel"))
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
            .withPrimitiveTopology(PrimitiveTopology.QUADS)
            .withColorTargetState(new ColorTargetState(BlendFunction.ADDITIVE))
            .withCull(false)
            .build()
    );

    public static final RenderType DOMAIN_BLACK_HOLE_TYPE = RenderType.create(
        "jjkcraft_domain_black_hole",
        RenderSetup.builder(BLACK_HOLE_SHADER).createRenderSetup()
    );

    public static final RenderType DOMAIN_VOID_SKY_TYPE = RenderType.create(
        "jjkcraft_domain_void_sky",
        RenderSetup.builder(VOID_SKY_SHADER).createRenderSetup()
    );

    public static final RenderType DOMAIN_INK_DOME_TYPE = RenderType.create(
        "jjkcraft_domain_ink_dome",
        RenderSetup.builder(INK_DOME_SHADER).createRenderSetup()
    );

    public static final RenderType DOMAIN_WARP_BACKDROP_TYPE = RenderType.create(
        "jjkcraft_domain_warp_backdrop",
        RenderSetup.builder(WARP_BACKDROP_SHADER).createRenderSetup()
    );

    public static final RenderType DOMAIN_WARP_3D_BEAM_TYPE = RenderType.create(
        "jjkcraft_domain_warp_3d_beam",
        RenderSetup.builder(WARP_3D_BEAM_SHADER).createRenderSetup()
    );

    public static void init() {}

    private JjkcraftDomainPipelines() {}
}
