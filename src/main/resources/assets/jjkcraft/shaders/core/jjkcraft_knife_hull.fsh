#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>

uniform sampler2D Sampler0;

layout(location = 0) in vec2 texCoord0;
layout(location = 1) in vec4 vertexColor;

layout(location = 0) out vec4 fragColor;

void main() {
    ivec2 k = ivec2(floor(texCoord0 * 64.0));
    bool isInnerLayer =
        (k.y < 16 && k.x < 32) ||
        (k.y >= 16 && k.y < 32) ||
        (k.y >= 48 && k.x >= 16 && k.x < 48);

    if (!isInnerLayer) {
        ivec2 size = textureSize(Sampler0, 0);
        ivec2 p = ivec2(floor(texCoord0 * vec2(size)));
        p = clamp(p, ivec2(0), size - ivec2(1));
        vec4 tex = texelFetch(Sampler0, p, 0);
        if (tex.a < 0.1) {
            discard;
        }
    }
    fragColor = vec4(vertexColor.rgb, vertexColor.a);
}
