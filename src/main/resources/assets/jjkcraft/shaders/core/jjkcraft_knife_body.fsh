#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>

// Roaring Knight (Deltarune) :
// Corps entierement NOIR PUR (#000000), aucune nuance grise de peau,
// avec la visiere blanche fendue iconique sur le visage (visible meme avec un chapeau/cheveux).
uniform sampler2D Sampler0;

layout(location = 0) in vec2 texCoord0;
layout(location = 1) in vec4 vertexColor;

layout(location = 0) out vec4 fragColor;

void main() {
    // Coordonnees ramenees sur la grille 64x64 standard (compatible skins HD 128x128)
    ivec2 k = ivec2(floor(texCoord0 * 64.0));
    bool isInnerLayer =
        (k.y < 16 && k.x < 32) ||
        (k.y >= 16 && k.y < 32) ||
        (k.y >= 48 && k.x >= 16 && k.x < 48);

    if (!isInnerLayer) {
        ivec2 size = textureSize(Sampler0, 0);
        ivec2 p = ivec2(floor(texCoord0 * vec2(size)));
        p = clamp(p, ivec2(0), size - ivec2(1));
        vec4 c = texelFetch(Sampler0, p, 0);
        if (c.a < 0.1) {
            discard;
        }
    }

    // Visiere blanche du Roaring Knight sur la face avant :
    // couche interne tete (u: 8..15, v: 8..15) OU couche externe chapeau/cheveux (u: 40..47, v: 8..15)
    bool onHeadInner = (k.x >= 8 && k.x < 16 && k.y >= 8 && k.y < 16);
    bool onHeadOuter = (k.x >= 40 && k.x < 48 && k.y >= 8 && k.y < 16);
    int fx = onHeadOuter ? (k.x - 40) : (k.x - 8);
    int fy = k.y - 8;
    bool knightVisor = (onHeadInner || onHeadOuter) && (
        (fy == 3 && (fx == 1 || fx == 6)) ||
        (fy == 4 && (fx == 2 || fx == 5)) ||
        (fy == 5 && (fx == 3 || fx == 4)) ||
        (fy == 6 && (fx == 1 || fx == 6))
    );

    // Petit eclat blanc en V sur le torse (couche interne 20..27,20..31 OU veste externe 20..27,36..47)
    bool onTorsoInner = (k.x >= 20 && k.x < 28 && k.y >= 20 && k.y < 32);
    bool onTorsoOuter = (k.x >= 20 && k.x < 28 && k.y >= 36 && k.y < 48);
    int cx = k.x - 20;
    int cy = onTorsoOuter ? (k.y - 36) : (k.y - 20);
    bool chestGlint = (onTorsoInner || onTorsoOuter) && (
        ((cx == 2 || cx == 5) && cy == 7) ||
        ((cx == 3 || cx == 4) && cy == 8)
    );

    vec3 col = (knightVisor || chestGlint) ? vec3(1.0) : vec3(0.0);
    fragColor = vec4(col, vertexColor.a);
}
