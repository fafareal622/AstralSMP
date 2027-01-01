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
layout(location = 4) in vec3 darkEdges;

// AstralSMP: how dark the edge of the screen is here. It is worked out for every pixel, so the fade has no steps
float edgeAlpha() {
    float strength = darkEdges.z;
    vec2 pixel = max(fwidth(darkEdges.xy), vec2(1.0e-6));
    vec2 inwards = max(1.0 - abs(darkEdges.xy), 0.0) / pixel;   // pixels to the nearest side, and to the top or bottom
    float reach = mix(0.12, 0.22, strength) * 2.0 / pixel.y;    // a share of the screen's height
    vec2 near = clamp(1.0 - inwards / reach, 0.0, 1.0);
    vec2 clear = 1.0 - pow(near, vec2(2.6));
    float fade = 1.0 - clear.x * clear.y;                       // darkest at the very edge, blending in the corners
    float grain = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715)))) - 0.5;
    return clamp(0.94 * pow(strength, 0.7) * fade + grain / 255.0, 0.0, 1.0);  // the grain hides banding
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
    if (darkEdges.z > -0.5) {
        fragColor = vec4(vec3(0.016, 0.006, 0.031), vertexColor.a * edgeAlpha()) * ColorModulator;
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
