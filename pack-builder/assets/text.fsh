#version 330
#extension GL_ARB_separate_shader_objects : require

#if !defined(IS_GUI) && !defined(IS_SEE_THROUGH)
#include <minecraft:fog.glsl>
#endif

#include <minecraft:dynamictransforms.glsl>
#include <minecraft:oit.glsl>

uniform sampler2D Sampler0;

#if !defined(IS_GUI) && !defined(IS_SEE_THROUGH)
layout(location = 0) in float sphericalVertexDistance;
layout(location = 1) in float cylindricalVertexDistance;
#endif

layout(location = 2) in vec4 vertexColor;
layout(location = 3) in vec2 texCoord0;

#ifndef OIT_ALPHA_ONLY
layout(location = 0) out vec4 fragColor;
#endif

#ifdef IS_GUI
layout(location = 4) in vec3 flowGlow;

// AstralSMP: how strong the flow state glow is here. It is worked out for every pixel, so the fade has no steps
float flowGlowAlpha() {
    vec2 pixel = max(fwidth(flowGlow.xy), vec2(1.0e-6));
    vec2 inwards = max(1.0 - abs(flowGlow.xy), 0.0) / pixel;    // pixels to the nearest side, and to the top or bottom
    float reach = 0.055 * 2.0 / pixel.y;                        // a share of the screen's height
    vec2 dark = 1.0 - pow(clamp(1.0 - inwards / reach, 0.0, 1.0), vec2(2.6));
    float grain = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715)))) - 0.5;
    return clamp(0.92 * (1.0 - dark.x * dark.y) + grain / 255.0, 0.0, 1.0);    // the grain hides colour banding
}
#endif

vec4 calculateFinalColor(vec4 color) {
    #ifdef OIT_ACCUMULATE
    color = sampleColorForAccumulation(color);
    #endif

    #if !defined(IS_SEE_THROUGH) && !defined(IS_GUI)

    #ifdef OIT_ACCUMULATE
    vec4 fogColor = vec4(FogColor.rgb * color.a, FogColor.a);
    #else
    vec4 fogColor = FogColor;
    #endif

    color = apply_fog(color, sphericalVertexDistance, cylindricalVertexDistance, FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd, fogColor);
    #endif

    return color;
}

void main() {
    #ifdef IS_GRAYSCALE
    vec4 texColor = texture(Sampler0, texCoord0).rrrr;
    #else
    vec4 texColor = texture(Sampler0, texCoord0);
    #endif

    vec4 color = texColor * vertexColor * ColorModulator;

    #ifdef IS_GUI
    if (flowGlow.z > 0.5) {
        fragColor = vec4(vertexColor.rgb, vertexColor.a * flowGlowAlpha()) * ColorModulator;
        return;
    }
    #endif

    if (color.a < 0.1) {
        discard;
    }

    #ifdef OIT_ALPHA_ONLY
    executeAlphaOnlyPhase(gl_FragCoord.z, color.a);
    #else
    fragColor = calculateFinalColor(color);
    #endif
}
