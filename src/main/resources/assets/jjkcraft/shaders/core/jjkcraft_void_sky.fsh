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

float noise3(vec3 p) {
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
        v += a * noise3(p);
        p = p * 2.06 + vec3(7.3, 13.1, 5.9);
        a *= 0.5;
    }
    return v;
}

void main() {
    vec3 dir = normalize(localDir);
    float t = GameTime * 1200.0;

    // Vide cosmique noir profond (minimaliste, sans effets au sol ni rubans multiples)
    vec3 bg = mix(vec3(0.0015, 0.0025, 0.007), vec3(0.005, 0.012, 0.032), smoothstep(-0.25, 0.75, dir.y));

    // Panache nebuleux blanc-cyan a droite du Trou Noir (axe +Z local vers le Trou Noir)
    vec3 bhDir = normalize(vec3(0.0, 0.30, 0.95));
    float alignBH = dot(dir, bhDir);
    float rightSide = smoothstep(-0.35, 0.55, -dir.x);
    float plumeBand = exp(-pow(dir.y - 0.16, 2.0) * 5.8) * smoothstep(-0.2, 0.92, alignBH + rightSide * 0.45);

    vec3 flowPos = dir * 3.1 + vec3(-t * 0.035, -t * 0.01, t * 0.018);
    float n1 = fbm3(flowPos);
    float n2 = fbm3(flowPos * 2.1 + vec3(n1 * 1.7, -n1 * 0.9, n1 * 1.2));
    float wispMask = smoothstep(0.46, 0.88, n2) * NEBULA_DENSITY * plumeBand;
    float dustCut = smoothstep(0.48, 0.78, fbm3(dir * 5.2 + vec3(2.1, -1.7, -t * 0.015)));

    vec3 deepCyan = vec3(0.03, 0.18, 0.40);
    vec3 iceCyan = vec3(0.28, 0.74, 0.96);
    vec3 cloudWhite = vec3(0.88, 0.95, 1.0);
    vec3 nebColor = mix(deepCyan, iceCyan, smoothstep(0.38, 0.75, n1));
    nebColor = mix(nebColor, cloudWhite, smoothstep(0.68, 0.92, n2));
    bg += nebColor * wispMask * 1.15 * (1.0 - dustCut * 0.62);

    // Etoiles analytiques fines (zero pixel art)
    vec3 grid1 = dir * 105.0;
    vec3 cell1 = floor(grid1);
    vec3 f1 = fract(grid1) - 0.5;
    float seed1 = hash31(cell1);
    if (seed1 > 0.968) {
        float d = length(f1);
        float twinkle = 0.7 + 0.3 * sin(t * 2.8 + seed1 * 90.0);
        float star = smoothstep(0.22, 0.0, d) * twinkle;
        vec3 tint = mix(vec3(0.72, 0.90, 1.0), vec3(1.0, 0.96, 0.88), fract(seed1 * 41.3));
        bg += tint * star * 1.15;
    }

    vec3 grid2 = dir * 175.0 + vec3(13.4);
    vec3 cell2 = floor(grid2);
    vec3 f2 = fract(grid2) - 0.5;
    float seed2 = hash31(cell2);
    if (seed2 > 0.976) {
        float d = length(f2);
        float star = smoothstep(0.18, 0.0, d);
        bg += vec3(0.76, 0.92, 1.0) * star * 0.6;
    }

    fragColor = vec4(bg * vertexColor.rgb * ColorModulator.rgb, vertexColor.a * ColorModulator.a);
}
