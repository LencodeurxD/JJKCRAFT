#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>
#include <minecraft:globals.glsl>

layout(location = 0) in vec3 localDir;
layout(location = 1) in vec4 vertexColor;

layout(location = 0) out vec4 fragColor;

const float NEBULA_DENSITY = 1.15;

float hash31(vec3 p) {
    p = fract(p * vec3(443.897, 441.423, 437.195));
    p += dot(p, p.yzx + 19.19);
    return fract((p.x + p.y) * p.z);
}

float valueNoise3(vec3 p) {
    vec3 i = floor(p);
    vec3 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float n000 = hash31(i);
    float n100 = hash31(i + vec3(1.0, 0.0, 0.0));
    float n010 = hash31(i + vec3(0.0, 1.0, 0.0));
    float n110 = hash31(i + vec3(1.0, 1.0, 0.0));
    float n001 = hash31(i + vec3(0.0, 0.0, 1.0));
    float n101 = hash31(i + vec3(1.0, 0.0, 1.0));
    float n011 = hash31(i + vec3(0.0, 1.0, 1.0));
    float n111 = hash31(i + vec3(1.0, 1.0, 1.0));
    float nx00 = mix(n000, n100, f.x);
    float nx10 = mix(n010, n110, f.x);
    float nx01 = mix(n001, n101, f.x);
    float nx11 = mix(n011, n111, f.x);
    return mix(mix(nx00, nx10, f.y), mix(nx01, nx11, f.y), f.z);
}

float fbm3(vec3 p) {
    float v = 0.0;
    float a = 0.52;
    for (int i = 0; i < 5; i++) {
        v += a * valueNoise3(p);
        p = p * 2.06 + vec3(7.3, 13.1, 5.9);
        a *= 0.5;
    }
    return v;
}

void main() {
    vec3 dir = normalize(localDir);
    float t = GameTime * 1200.0;

    // Monde interieur de l'Infini : encre bleu nuit et blanc qui se melangent lentement
    vec3 p = dir * 2.3 + vec3(0.0, t * 0.012, t * 0.02);
    vec3 q = vec3(fbm3(p + 3.1), fbm3(p + vec3(5.2, 1.3, 8.7)), fbm3(p + vec3(9.1, 4.7, 2.2)));
    float m = fbm3(p * 1.15 + q * 2.3);
    float m2 = fbm3(p * 2.9 - q * 1.7 + vec3(t * 0.02));

    float inkMask = smoothstep(0.43, 0.61, m);
    float splat = smoothstep(0.62, 0.70, m2) * (1.0 - inkMask);
    float spot = (1.0 - smoothstep(0.30, 0.36, m2)) * inkMask;

    vec3 navy = vec3(0.012, 0.030, 0.105);
    vec3 deep = vec3(0.04, 0.11, 0.30);
    vec3 white = vec3(0.88, 0.95, 1.0);
    vec3 ice = vec3(0.58, 0.79, 1.0);

    vec3 inkCol = mix(navy, deep, smoothstep(0.25, 0.42, m));
    vec3 voidCol = mix(ice, white, smoothstep(0.58, 0.78, m));
    vec3 bg = mix(inkCol, voidCol, inkMask);
    bg = mix(bg, white, splat * 0.6);
    bg = mix(bg, navy, spot * 0.85);

    // Etincelles fines dans les zones sombres
    float dark = 1.0 - inkMask;
    vec3 grid1 = dir * 105.0;
    vec3 cell1 = floor(grid1);
    vec3 f1 = fract(grid1) - 0.5;
    float seed1 = hash31(cell1);
    if (seed1 > 0.968) {
        float d = length(f1);
        float twinkle = 0.7 + 0.3 * sin(t * 2.8 + seed1 * 90.0);
        float star = smoothstep(0.22, 0.0, d) * twinkle;
        vec3 tint = mix(vec3(0.72, 0.90, 1.0), vec3(1.0, 0.96, 0.88), fract(seed1 * 41.3));
        bg += tint * star * 1.15 * dark;
    }

    vec3 grid2 = dir * 175.0 + vec3(13.4);
    vec3 cell2 = floor(grid2);
    vec3 f2 = fract(grid2) - 0.5;
    float seed2 = hash31(cell2);
    if (seed2 > 0.976) {
        float d = length(f2);
        float star = smoothstep(0.18, 0.0, d);
        bg += vec3(0.76, 0.92, 1.0) * star * 0.6 * dark;
    }

    fragColor = vec4(bg * vertexColor.rgb * ColorModulator.rgb, vertexColor.a * ColorModulator.a);
}
