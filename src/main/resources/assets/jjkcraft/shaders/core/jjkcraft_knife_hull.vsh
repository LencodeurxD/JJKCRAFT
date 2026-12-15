#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>
#include <minecraft:projection.glsl>

// Contour blanc : une copie legerement plus grosse du corps, repoussee loin de la camera
// (le long du regard, en blocs). A l'ecran elle reste au meme endroit, mais elle passe DERRIERE
// le joueur : on ne voit donc que le bord qui depasse autour de la silhouette.
// Ne depend pas du sens de la profondeur (normal ou inverse) utilise par le jeu.
const float HULL_PUSH_BLOCKS = 0.14;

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
