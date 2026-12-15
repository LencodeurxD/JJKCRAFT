#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>

// Roaring Knight : le skin du joueur devient presque noir.
// Les contours INTERIEURS du skin (yeux, bouche, bords des vetements, cheveux...) sont detectes en
// comparant chaque pixel du skin a ses voisins, puis dessines en blanc.

uniform sampler2D Sampler0;

layout(location = 0) in vec2 texCoord0;
layout(location = 1) in vec4 vertexColor;

layout(location = 0) out vec4 fragColor;

// Reglages du look
const float BASE_BLACK     = 0.015;  // noir de base
const float SHADE_STRENGTH = 0.10;   // reste de relief du skin (0 = noir pur)
const float EDGE_LOW       = 0.22;   // sensibilite : en dessous, pas de contour
const float EDGE_HIGH      = 0.50;   // au dessus, contour blanc plein

float lum(vec3 c) {
    return dot(c, vec3(0.299, 0.587, 0.114));
}

void main() {
    ivec2 size = textureSize(Sampler0, 0);
    ivec2 p = ivec2(floor(texCoord0 * vec2(size)));
    p = clamp(p, ivec2(0), size - ivec2(1));

    vec4 c = texelFetch(Sampler0, p, 0);
    if (c.a < 0.1) {
        discard;
    }
    float l = lum(c.rgb);

    float edge = 0.0;
    for (int dy = -1; dy <= 1; dy++) {
        for (int dx = -1; dx <= 1; dx++) {
            if (dx == 0 && dy == 0) {
                continue;
            }
            ivec2 q = p + ivec2(dx, dy);
            float diag = (dx != 0 && dy != 0) ? 0.7 : 1.0;
            float d;
            if (q.x < 0 || q.y < 0 || q.x >= size.x || q.y >= size.y) {
                d = 0.6;
            } else {
                vec4 n = texelFetch(Sampler0, q, 0);
                if (n.a < 0.1) {
                    d = 0.6;
                } else {
                    d = abs(lum(n.rgb) - l) * 2.2 + length(n.rgb - c.rgb) * 0.7;
                }
            }
            edge = max(edge, d * diag);
        }
    }
    edge = smoothstep(EDGE_LOW, EDGE_HIGH, edge);

    vec3 dark = vec3(BASE_BLACK + l * SHADE_STRENGTH);
    vec3 col = mix(dark, vec3(1.0), edge);
    fragColor = vec4(col, vertexColor.a);
}
