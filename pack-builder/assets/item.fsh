#version 330
#extension GL_ARB_separate_shader_objects : require

#if !defined(OIT) && !defined(GLINT)
#define ASTRAL_BALL
#include <minecraft:projection.glsl>
#endif
#if defined(GLINT) || defined(ASTRAL_BALL)
#include <minecraft:globals.glsl>
#endif
#include <minecraft:fog.glsl>
#include <minecraft:dynamictransforms.glsl>
#include <minecraft:oit.glsl>

uniform sampler2D Sampler0;

#ifdef GLINT
uniform sampler2D GlintSampler;
#endif

#ifndef OIT_ALPHA_ONLY
layout(location = 0) in float sphericalVertexDistance;
layout(location = 1) in float cylindricalVertexDistance;
#endif
layout(location = 2) in vec4 vertexColor;
#ifndef OIT_ALPHA_ONLY
layout(location = 3) in vec4 lightMapColor;
layout(location = 4) in vec4 overlayColor;
#endif
layout(location = 5) in vec2 texCoord0;
#ifdef GLINT
layout(location = 6) in vec2 texCoordGlint;
#endif

#ifndef OIT_ALPHA_ONLY
layout(location = 0) out vec4 fragColor;
#endif

#ifndef OIT_ALPHA_ONLY
vec4 calculateFinalColor(vec4 color) {
    color.rgb = mix(overlayColor.rgb, color.rgb, overlayColor.a);
    color *= lightMapColor;

    #ifdef GLINT
    vec4 glintColor = GlintAlpha * texture(GlintSampler, texCoordGlint);// Glint color modulator?
    // Matches BlendFuntion.GLINT
    color.rgb += glintColor.rgb * glintColor.rgb;
    #endif

    #ifdef OIT_ACCUMULATE
    color = sampleColorForAccumulation(color);
    vec4 fogColor = vec4(FogColor.rgb * color.a, FogColor.a);
    #else
    vec4 fogColor = FogColor;
    #endif

    return apply_fog(color, sphericalVertexDistance, cylindricalVertexDistance, FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd, fogColor);
}
#endif

#ifdef ASTRAL_BALL
// AstralSMP: a smooth ball, drawn on a square that faces the camera. See item.vsh
layout(location = 7) in vec3 ballView;
layout(location = 8) in vec2 ballAt;
layout(location = 9) flat in vec3 ballCorner;
layout(location = 10) flat in vec3 ballCornerAt;
layout(location = 11) flat in vec3 ballEye;

const float BALL_SIZE = 0.55 / 1.5; // its radius next to half the square. The plain ball inside has a radius of 0.5

float ballHash(vec3 p) {
    p = fract(p * vec3(0.1031, 0.1030, 0.0973));
    p += dot(p, p.yxz + 33.33);
    return fract((p.x + p.y) * p.z);
}

float ballNoise(vec3 p) {
    vec3 i = floor(p), f = fract(p);
    f = f * f * f * (f * (f * 6.0 - 15.0) + 10.0);
    vec2 o = vec2(0.0, 1.0);
    return mix(mix(mix(ballHash(i), ballHash(i + o.yxx), f.x), mix(ballHash(i + o.xyx), ballHash(i + o.yyx), f.x), f.y),
            mix(mix(ballHash(i + o.xxy), ballHash(i + o.yxy), f.x), mix(ballHash(i + o.xyy), ballHash(i + o.yyy), f.x), f.y), f.z);
}

float ballClouds(vec3 p) {
    return ballNoise(p) * 0.70 + ballNoise(p * 2.1 + 7.3) * 0.25 + ballNoise(p * 4.3 + 19.1) * 0.05;
}

vec3 ballTurn(vec3 p, float angle) {
    float c = cos(angle), s = sin(angle);
    return vec3(c * p.x - s * p.z, p.y, s * p.x + c * p.z);
}

/** Soft violet clouds winding around a dark middle. outwards is the way out of the ball here, and edge is 1 at its outline. */
vec3 ballColor(vec3 outwards, float edge) {
    // One slow turn every 24 seconds, and everything else repeats with it. GameTime starts over every 1200 seconds, which
    // is exactly 50 turns, so the clouds never jump
    float turn = fract(GameTime * 50.0) * 6.28318531;
    vec3 p = ballTurn(outwards, turn + outwards.y * 0.9);
    vec3 drift = 0.35 * vec3(cos(turn), sin(turn), cos(turn + 2.1));
    vec3 bend = vec3(ballNoise(p * 1.6 + drift), ballNoise(p * 1.6 + 31.7 - drift), ballNoise(p * 1.6 + 57.1 + drift.zxy)) - 0.5;
    float thick = ballClouds(vec3(p.x * 1.5, p.y * 2.0, p.z * 1.5) + bend * 1.3);
    thick = mix(thick, 0.52, smoothstep(0.80, 1.0, edge) * 0.85);       // squeezed together at the outline, they would flicker
    float wisps = smoothstep(0.22, 0.84, thick);
    float open = smoothstep(0.34, 1.04, edge + (thick - 0.5) * 0.7);   // the dark middle has a ragged edge
    float light = open * (0.20 + 0.78 * wisps) + 0.12 * wisps;
    vec3 color = mix(vec3(0.016, 0.006, 0.040), vec3(0.175, 0.060, 0.400), smoothstep(0.0, 0.42, light));
    color = mix(color, vec3(0.450, 0.200, 0.860), smoothstep(0.34, 0.86, light));
    color = mix(color, vec3(0.700, 0.500, 1.000), smoothstep(0.74, 1.30, light));
    color += vec3(0.120, 0.080, 0.260) * pow(edge, 8.0);          // light bent around the outline
    float grain = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715)))) - 0.5;
    return color + grain / 255.0;                                      // hides banding
}

void drawBall() {
    vec3 across = ballView - ballCorner;
    vec2 step_ = ballAt - ballCornerAt.xy;
    float half_ = length(across) / max(length(step_), 1.0e-4);          // half the square, in blocks
    vec3 center = vec3(ballView.xy - half_ * ballAt * sign(across.xy * step_), ballView.z);
    float radius = half_ * BALL_SIZE;
    vec3 ray = normalize(ballView - ballEye), from = ballEye - center;
    float b = dot(from, ray), c = dot(from, from) - radius * radius;
    float d = b * b - c;
    if (d < 0.0) discard;
    float far = -b + sqrt(d), near = -b - sqrt(d);
    float reach = near > 0.05 ? near : far;                            // from inside, its far wall
    if (reach <= 0.05) discard;
    vec3 hit = ballEye + ray * reach;
    vec3 outwards = (hit - center) / radius;
    float facing = clamp(abs(dot(outwards, ray)), 0.0, 1.0);
    vec3 color = ballColor(transpose(mat3(ModelViewMat)) * outwards, near > 0.05 ? sqrt(1.0 - facing * facing) : 0.75);

    // so that things in front of the ball, behind it and inside it look right
    // From inside, its wall goes in front of everything, as the plain ball is in there too
    vec4 clip = ProjMat * vec4(near > 0.05 ? hit : ballEye + ray * 0.1, 1.0);
    #ifdef RENDERPEARL_DEPTH_IS_ZERO_TO_ONE
    gl_FragDepth = clamp(clip.z / clip.w, 0.0, 1.0);
    #else
    gl_FragDepth = clamp(clip.z / clip.w * 0.5 + 0.5, 0.0, 1.0);
    #endif
    fragColor = apply_fog(vec4(color, 1.0), sphericalVertexDistance, cylindricalVertexDistance, FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd, FogColor);
}
#endif

void main() {
    #ifdef ASTRAL_BALL
    if (ballCornerAt.z > 0.5) {
        drawBall();
        return;
    }
    gl_FragDepth = gl_FragCoord.z;
    #endif
    vec4 color = texture(Sampler0, texCoord0);
    #ifdef ALPHA_CUTOUT
    if (color.a < ALPHA_CUTOUT) {
        discard;
    }
    #endif

    color *= vertexColor * ColorModulator;

    #ifdef GLINT
    color.a = max(color.a, GlintAlpha);
    #endif

    #ifdef OIT_ALPHA_ONLY
    executeAlphaOnlyPhase(gl_FragCoord.z, color.a);
    #else
    fragColor = calculateFinalColor(color);
    #endif
}
