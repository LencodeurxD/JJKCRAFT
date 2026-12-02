#version 330

#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:globals.glsl>

in vec2 texCoord0;
in vec4 vertexColor;

out vec4 fragColor;

// Faisceaux 3D physiques dans le monde : tous filent rapidement dans la meme direction (+u)
void main() {
    float t = GameTime * 1200.0;
    float axial = fract(texCoord0.x - t * 2.65);
    float beamCore = smoothstep(0.0, 0.16, axial) * (1.0 - smoothstep(0.55, 1.0, axial));
    float radialProfile = sin(clamp(texCoord0.y, 0.0, 1.0) * 3.14159265);
    float glow = beamCore * pow(clamp(radialProfile, 0.0, 1.0), 1.35);

    vec3 baseCol = vertexColor.rgb;
    vec3 col = mix(baseCol, vec3(1.0, 0.94, 0.99), pow(glow, 2.0));
    float alpha = clamp(glow * 1.45, 0.0, 1.0) * vertexColor.a * ColorModulator.a;
    if (alpha < 0.01) discard;
    fragColor = vec4(col * ColorModulator.rgb * alpha, alpha);
}
