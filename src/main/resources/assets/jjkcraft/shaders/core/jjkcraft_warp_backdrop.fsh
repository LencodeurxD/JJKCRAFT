#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>
#include <minecraft:globals.glsl>

// Fond du tunnel de la transition : traits violets et roses qui convergent vers un point fuyant,
// puis un anneau noir (le Trou Noir du domaine) qui apparait au bout du tunnel.
//   vertexColor.r = progression de la transition (0 a 1)
//   vertexColor.g, vertexColor.b = direction avant au lancement (x, z), codee de 0 a 1
//   vertexColor.a = opacite generale

layout(location = 0) in vec3 localDir;
layout(location = 1) in vec4 vertexColor;

layout(location = 0) out vec4 fragColor;

const float PI = 3.14159265;

float hash11(float x) {
    return fract(sin(x * 127.1) * 43758.5453);
}

void main() {
    vec3 dir = normalize(localDir);
    float p = clamp(vertexColor.r, 0.0, 1.0);
    float t = GameTime * 1200.0;

    // Axe du tunnel = direction du Trou Noir (meme axe que le ciel du domaine)
    vec2 fwd = normalize(vec2(vertexColor.g, vertexColor.b) * 2.0 - 1.0);
    vec3 axis = normalize(vec3(fwd.x * 0.95, 0.30, fwd.y * 0.95));
    vec3 ux = normalize(cross(vec3(0.0, 1.0, 0.0), axis));
    vec3 uy = cross(axis, ux);
    float ang = atan(dot(dir, uy), dot(dir, ux));
    float rho = acos(clamp(dot(dir, axis), -1.0, 1.0));

    // Fond : noir violace, plus lumineux pres du point fuyant
    float glow = exp(-rho * 2.4);
    vec3 bg = mix(vec3(0.008, 0.003, 0.026), vec3(0.16, 0.045, 0.34), glow) * (0.35 + 0.65 * smoothstep(0.0, 0.3, p));

    // Traits qui convergent vers l'axe
    float gain = smoothstep(0.0, 0.22, p) * (1.0 - smoothstep(0.86, 1.0, p));
    vec3 streaks = vec3(0.0);
    for (int layer = 0; layer < 2; layer++) {
        float bins = layer == 0 ? 120.0 : 70.0;
        float x = (ang + PI) / (2.0 * PI) * bins;
        float id = floor(x) + float(layer) * 311.0;
        float h = hash11(id);
        float h2 = hash11(id + 17.0);
        float h3 = hash11(id + 41.0);
        float across = abs(fract(x) - 0.5);
        float width = (0.05 + 0.2 * h2) * (layer == 0 ? 1.0 : 1.7);
        float line = smoothstep(width, 0.0, across);
        float s = fract(rho * (1.6 + 2.4 * h) + t * (0.55 + 1.5 * h3) * (0.6 + p * 1.4));
        float dash = smoothstep(0.0, 0.15, s) * (1.0 - smoothstep(0.35, 1.0, s));
        float lineOn = step(0.42, h);
        float radial = smoothstep(0.05, 0.5, rho);
        vec3 c = h3 < 0.30 ? vec3(0.58, 0.20, 0.92)
               : h3 < 0.58 ? vec3(0.86, 0.26, 0.90)
               : h3 < 0.84 ? vec3(1.00, 0.32, 0.56)
               : vec3(1.00, 0.92, 1.00);
        streaks += c * line * dash * lineOn * radial * (layer == 0 ? 1.0 : 0.6);
    }
    vec3 col = bg + streaks * gain * 1.25;

    // Anneau noir au bout du tunnel (meme rayon que le Trou Noir du domaine)
    float ringAppear = smoothstep(0.45, 0.95, p);
    float r0 = 0.012 + 0.083 * ringAppear;
    float disc = smoothstep(r0 - 0.006, r0 + 0.004, rho);
    float ring = exp(-pow((rho - r0 - 0.008) / 0.011, 2.0)) * ringAppear;
    col = col * mix(1.0, disc, ringAppear);
    col += vec3(0.80, 0.90, 1.0) * ring * 1.4;

    fragColor = vec4(col * ColorModulator.rgb, vertexColor.a * ColorModulator.a);
}
