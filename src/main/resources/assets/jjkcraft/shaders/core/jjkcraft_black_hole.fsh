#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>
#include <minecraft:globals.glsl>

layout(location = 0) in vec2 texCoord0;
layout(location = 1) in vec4 vertexColor;

layout(location = 0) out vec4 fragColor;

const float SWIRL_INTENSITY = 1.35;
const float CORONA_BLOOM = 1.25;
const float LENSING_STRENGTH = 1.10;

float hash21(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

float noise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float a = hash21(i);
    float b = hash21(i + vec2(1.0, 0.0));
    float c = hash21(i + vec2(0.0, 1.0));
    float d = hash21(i + vec2(1.0, 1.0));
    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}

float fbm(vec2 p) {
    float v = 0.0;
    float a = 0.52;
    mat2 rot = mat2(0.8, 0.6, -0.6, 0.8);
    for (int i = 0; i < 6; i++) {
        v += a * noise(p);
        p = rot * p * 2.03 + vec2(17.1, 31.7);
        a *= 0.5;
    }
    return v;
}

void main() {
    vec2 p = texCoord0 * 2.0 - 1.0;
    float r = length(p);
    if (r > 1.0) discard;

    float t = GameTime * 1200.0;
    float angle = atan(p.y, p.x);

    float coreR = 0.275;
    float swirlA = angle + (SWIRL_INTENSITY * 1.95) / (r + 0.16) - t * 0.95;
    vec2 swirlUv = vec2(cos(swirlA), sin(swirlA)) * (r * 4.6);

    float swirlB = angle + (SWIRL_INTENSITY * 1.1) / (r + 0.25) - t * 0.52;
    vec2 outerUv = vec2(cos(swirlB), sin(swirlB)) * (r * 2.8);

    float wispsPrimary = fbm(swirlUv + vec2(t * 0.22, -t * 0.14));
    float wispsFine = fbm(swirlUv * 2.25 - vec2(t * 0.36, t * 0.24));
    float outerCloud = fbm(outerUv + vec2(-t * 0.11, t * 0.15));
    float turbulence = mix(wispsPrimary, wispsFine, 0.48);

    // Horizon des evenements noir absolu + bords plumes anime
    float warpedCoreR = coreR + (turbulence - 0.5) * 0.085;
    float horizonMask = smoothstep(warpedCoreR - 0.015, warpedCoreR + 0.025, r);
    float photonRing = exp(-pow((r - warpedCoreR - 0.014) / (0.028 * LENSING_STRENGTH), 2.0));

    float radialBand = smoothstep(warpedCoreR - 0.01, coreR + 0.055, r) * (1.0 - smoothstep(0.38, 0.88, r));
    float filamentDetail = pow(clamp(turbulence * 0.85 + outerCloud * 0.35, 0.0, 1.0), 1.45);
    float filaments = smoothstep(0.18, 0.78, filamentDetail + radialBand * 0.32) * radialBand;

    float plumeBias = smoothstep(-0.35, 0.9, p.x * 0.8 + p.y * 0.2);
    float outerAura = (1.0 - smoothstep(0.30, 0.98, r)) * smoothstep(0.28, 0.86, outerCloud) * (0.45 + 0.55 * plumeBias);

    vec3 whiteHot = vec3(1.0, 1.0, 1.0);
    vec3 warmGold = vec3(0.98, 0.88, 0.62);
    vec3 skyCyan = vec3(0.24, 0.76, 0.98);
    vec3 deepAzure = vec3(0.04, 0.15, 0.42);

    float normR = clamp((r - coreR) / 0.58, 0.0, 1.0);
    vec3 diskCol = mix(whiteHot, warmGold, smoothstep(0.06, 0.36, normR));
    diskCol = mix(diskCol, skyCyan, smoothstep(0.32, 0.68, normR));
    diskCol = mix(diskCol, deepAzure, smoothstep(0.66, 1.0, normR));

    float bloomGain = CORONA_BLOOM * 0.78;
    vec3 emissive = diskCol * (filaments * 1.15 + photonRing * 1.05) * bloomGain;
    emissive += mix(skyCyan, whiteHot, 0.28) * outerAura * 0.72 * bloomGain;

    vec3 finalColor = emissive * horizonMask;
    float edgeFade = 1.0 - smoothstep(0.80, 0.99, r);
    float holeOpaque = 1.0 - horizonMask;
    float alpha = clamp(holeOpaque + (filaments * 1.15 + photonRing * 0.9 + outerAura * 0.88) * edgeFade, 0.0, 1.0);
    alpha *= vertexColor.a * ColorModulator.a;

    if (alpha < 0.01) discard;
    fragColor = vec4(finalColor * vertexColor.rgb * ColorModulator.rgb, alpha);
}
