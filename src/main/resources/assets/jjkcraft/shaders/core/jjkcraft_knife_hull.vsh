#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>
#include <minecraft:projection.glsl>

// Contour blanc : copie a peine plus grande du corps (0.35 px), repoussee de 0.32 blocs
// le long du regard. A 0.32 blocs (~5.1 px), meme le contour de la tete (profondeur 8 px)
// passe entierement derriere le torse et les epaules (profondeur 4 px) :
// seul le liseré blanc exterieur autour de la silhouette reste visible.
const float HULL_PUSH_BLOCKS = 0.32;

layout(location = 0) in vec3 Position;
layout(location = 1) in vec2 UV0;
layout(location = 2) in vec4 Color;

layout(location = 0) out vec2 texCoord0;
layout(location = 1) out vec4 vertexColor;

void main() {
    vec4 view = ModelViewMat * vec4(Position + ModelOffset, 1.0);
    view.xyz += normalize(view.xyz) * HULL_PUSH_BLOCKS;
    gl_Position = ProjMat * view;
    texCoord0 = UV0;
    vertexColor = Color;
}
