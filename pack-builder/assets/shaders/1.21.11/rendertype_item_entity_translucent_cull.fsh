#version 330

#define ASTRAL_GUESS_DEPTH
#moj_import <minecraft:projection.glsl>
#moj_import <minecraft:globals.glsl>
#moj_import <minecraft:fog.glsl>
#moj_import <minecraft:dynamictransforms.glsl>

uniform sampler2D Sampler0;

in float sphericalVertexDistance;
in float cylindricalVertexDistance;
in vec4 vertexColor;
in vec2 texCoord0;
in vec2 texCoord1;

out vec4 fragColor;

// AstralSMP: a smooth ball, drawn on a square that faces the camera. See rendertype_item_entity_translucent_cull.vsh
in vec3 ballView;
in vec2 ballAt;
flat in vec3 ballCorner;
flat in vec3 ballCornerAt;
flat in vec3 ballEye;

//!ball

void main() {
    if (ballCornerAt.z > 0.5) {
        drawBall();
        return;
    }
    gl_FragDepth = gl_FragCoord.z;
    vec4 color = texture(Sampler0, texCoord0) * vertexColor * ColorModulator;
    if (color.a < 0.1) {
        discard;
    }
    fragColor = apply_fog(color, sphericalVertexDistance, cylindricalVertexDistance, FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd, FogColor);
}
