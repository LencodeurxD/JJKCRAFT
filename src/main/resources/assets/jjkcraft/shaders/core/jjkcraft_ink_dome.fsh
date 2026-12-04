#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>
#include <minecraft:globals.glsl>

// Bulle d'encre noire : des taches naissent sur le pourtour de la sphere, grossissent, se lient
// entre elles puis recouvrent toute la bulle.
//   vertexColor.r = progression de l'encre (0 = rien, 1 = tout noir)
//   vertexColor.a = opacite generale
//   texCoord0     = (longitude, latitude) de la sphere, de 0 a 1

layout(location = 0) in vec2 texCoord0;
layout(location = 1) in vec4 vertexColor;

layout(location = 0) out vec4 fragColor;

const float PI = 3.14159265;
const int SEEDS = 9;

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
    for (int i = 0; i < 4; i++) {
        v += a * valueNoise3(p);
        p = p * 2.07 + vec3(7.3, 13.1, 5.9);
        a *= 0.5;
    }
    return v;
}

void main() {
    float theta = texCoord0.x * 2.0 * PI;
    float phi = (texCoord0.y - 0.5) * PI;
    vec3 n = vec3(cos(phi) * cos(theta), sin(phi), cos(phi) * sin(theta));

    float cover = clamp(vertexColor.r, 0.0, 1.0);
    float t = GameTime * 1200.0;

    // Deformation organique : les bords des taches ondulent comme de l'encre qui coule
    vec3 w = n * 2.6;
    float wa = fbm3(w + vec3(0.0, t * 0.05, 0.0));
    float ridge = 1.0 - abs(2.0 * fbm3(n * 5.5 + vec3(wa * 1.6, t * 0.03, 0.0)) - 1.0);

    // Distance (en radians) a la tache la plus proche : les taches partent du pourtour (zone de l'equateur)
    float best = 9.0;
    for (int i = 0; i < SEEDS; i++) {
        float fi = float(i);
        float a = (fi + 0.37 * sin(fi * 12.9898)) * (2.0 * PI / float(SEEDS));
        float h = 0.38 * sin(fi * 78.233 + 1.7);
        vec3 s = normalize(vec3(cos(a), h, sin(a)));
        float g = acos(clamp(dot(n, s), -1.0, 1.0));
        float speed = 0.75 + 0.5 * fract(sin(fi * 43.758) * 4375.545);
        float g2 = g / speed + (wa - 0.5) * 0.85 - (ridge - 0.5) * 0.35 * smoothstep(0.0, 0.5, cover);
        best = min(best, g2);
    }

    float front = cover * 1.6;
    float ink = 1.0 - smoothstep(front - 0.07, front + 0.01, best);
    ink *= smoothstep(0.0, 0.05, cover);
    ink = max(ink, smoothstep(0.93, 1.0, cover));

    // Reflet humide bleu nuit juste a l'interieur du bord de la tache
    float rim = smoothstep(front - 0.16, front - 0.03, best) * ink * (1.0 - smoothstep(0.9, 1.0, cover));
    vec3 col = mix(vec3(0.004, 0.005, 0.012), vec3(0.06, 0.09, 0.22), rim * 0.8);
    col += vec3(0.010) * fbm3(n * 9.0 + vec3(t * 0.02));

    float alpha = ink * vertexColor.a * ColorModulator.a;
    if (alpha < 0.01) discard;
    fragColor = vec4(col * ColorModulator.rgb, alpha);
}
