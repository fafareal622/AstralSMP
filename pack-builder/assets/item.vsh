#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:light.glsl>
#include <minecraft:fog.glsl>
#include <minecraft:dynamictransforms.glsl>
#include <minecraft:projection.glsl>
#include <minecraft:sample_lightmap.glsl>

layout(location = 0) in vec3 Position;
layout(location = 1) in vec4 Color;
layout(location = 2) in vec2 UV0;
layout(location = 3) in ivec2 UV1;
layout(location = 4) in ivec2 UV2;
#ifdef GLINT_SPECIAL
layout(location = 5) in vec2 UV3;
#endif
layout(location = 6) in vec3 Normal;

#ifndef OIT_ALPHA_ONLY
uniform sampler2D Sampler1;
uniform sampler2D Sampler2;

layout(location = 0) out float sphericalVertexDistance;
layout(location = 1) out float cylindricalVertexDistance;
#endif
layout(location = 2) out vec4 vertexColor;
#ifndef OIT_ALPHA_ONLY
layout(location = 3) out vec4 lightMapColor;
layout(location = 4) out vec4 overlayColor;
#endif

layout(location = 5) out vec2 texCoord0;
#if !defined(OIT) && !defined(GLINT)
// AstralSMP: things the fragment shader draws by itself, on models with an invisible texture. Its colour tells each
// corner which one it is, and of what (see mark in art.py):
// 42 the black hole, a square that always faces the camera
// 43 the light of the ritual beacon, a box 3 wide seen from the inside, from 16 below to 368 above its foot
// 44 the circle around the ritual beacon, a square 9 wide lying flat
// 45 a plain version of that light, for when this shader isn't used. Here it is hidden
// The plugin tints 43 and 44. Red is the phase, green and blue are when it began. See RitualLight
#define ASTRAL_BALL
uniform sampler2D Sampler0;
layout(location = 7) out vec3 ballView;           // where this is, seen from the camera. Not turned with it for 43
layout(location = 8) out vec2 ballAt;             // -1 to 1 across the square
layout(location = 9) flat out vec3 ballCorner;    // both of these again at one of the corners, or the foot of the light
layout(location = 10) flat out vec3 ballCornerAt; // and then 1 for 42, 2 for 43 and so on, or 0 for any other item
layout(location = 11) flat out vec3 ballEye;
layout(location = 12) flat out vec2 ballPhase;    // which one, and the tick of the day it began

void astralBall() {
    ivec4 mark = ivec4(round(texelFetch(Sampler0, ivec2(UV0 * vec2(textureSize(Sampler0, 0))), 0) * 255.0));
    bool ours = mark.a < 4 && mark.r == 137 && mark.g >= 42 && mark.g < 46 && mark.b >= 200 && mark.b < 204;
    int corner = mark.b - 200;
    ballView = (ModelViewMat * vec4(Position, 1.0)).xyz;
    ballAt = vec2(corner % 2, corner / 2) * 2.0 - 1.0;
    ballCorner = ballView;
    ballCornerAt = vec3(ballAt, ours ? float(mark.g - 41) : 0.0);
    ballEye = vec3(0.0);
    ballPhase = round(Color.rg * 255.0) * vec2(1.0, 256.0) + vec2(0.0, round(Color.b * 255.0));
    if (ours) {
        vec4 eye = inverse(ProjMat) * vec4(0.0, 0.0, 1.0, 0.0); // not quite 0 while the view bobs
        ballEye = eye.xyz / eye.w;
        if (mark.g == 43) {
            vec3 inwards = round(Normal);
            vec3 foot = Position + 1.5 * (inwards + cross(inwards, vec3(0.0, 1.0, 0.0)) * ballAt.x);
            ballCorner = vec3(foot.x, foot.y + (ballAt.y > 0.0 ? 16.0 : -368.0), foot.z);
            ballView = Position;
            ballEye = transpose(mat3(ModelViewMat)) * (ballEye - ModelViewMat[3].xyz);
        }
    }
}
#endif
#ifdef GLINT
layout(location = 6) out vec2 texCoordGlint;
#endif

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);

    #ifndef OIT_ALPHA_ONLY
    sphericalVertexDistance = fog_spherical_distance(Position);
    cylindricalVertexDistance = fog_cylindrical_distance(Position);
    #endif
    vertexColor = minecraft_mix_light(Light0_Direction, Light1_Direction, Normal, Color);
    #ifndef OIT_ALPHA_ONLY
    lightMapColor = sample_lightmap(Sampler2, UV2);
    overlayColor = texelFetch(Sampler1, UV1, 0);
    #endif

    texCoord0 = UV0;
    #ifdef ASTRAL_BALL
    astralBall();
    #endif
    #ifdef GLINT
    #ifdef GLINT_SPECIAL
    texCoordGlint = (TextureMat * vec4(UV3, 0.0, 1.0)).xy;
    #else
    texCoordGlint = (TextureMat * vec4(UV0, 0.0, 1.0)).xy;
    #endif
    #endif
}
