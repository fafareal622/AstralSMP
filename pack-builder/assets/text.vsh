#version 330
#extension GL_ARB_separate_shader_objects : require

#if !defined(IS_GUI) && !defined(IS_SEE_THROUGH)
#include <minecraft:fog.glsl>
#include <minecraft:sample_lightmap.glsl>
#endif

#include <minecraft:dynamictransforms.glsl>
#include <minecraft:projection.glsl>

layout(location = 0) in vec3 Position;
layout(location = 1) in vec4 Color;
layout(location = 2) in vec2 UV0;
#if !defined(IS_GUI) && !defined(IS_SEE_THROUGH)
layout(location = 3) in ivec2 UV2;
#endif

#if !defined(IS_GUI) && !defined(IS_SEE_THROUGH)
uniform sampler2D Sampler2;
layout(location = 0) out float sphericalVertexDistance;
layout(location = 1) out float cylindricalVertexDistance;
#endif

layout(location = 2) out vec4 vertexColor;
layout(location = 3) out vec2 texCoord0;

#ifdef IS_GUI
layout(location = 4) out vec3 flowGlow; // -1 to 1 across the screen, then whether this is the glow

// AstralSMP: the flow state glow is a title in one of these colours, which no other text uses (see StarType.java)
bool isFlowGlow() {
    ivec3 c = ivec3(round(Color.rgb * 255.0));
    return c == ivec3(115, 217, 253) || c == ivec3(255, 179, 11) || c == ivec3(69, 16, 155) || c == ivec3(255, 90, 29);
}
#endif

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);

#ifdef IS_GUI
    // The title is 1024x576 around the middle of the screen. Stretch it to the edges of whatever size the screen is
    flowGlow = vec3(0.0);
    if (isFlowGlow()) {
        gl_Position.xy *= 1.004 / (vec2(512.0, 288.0) * abs(vec2(ProjMat[0][0], ProjMat[1][1])));
        flowGlow = vec3(gl_Position.xy, 1.0);
    }
#endif

#if !defined(IS_GUI) && !defined(IS_SEE_THROUGH)
    sphericalVertexDistance = fog_spherical_distance(Position);
    cylindricalVertexDistance = fog_cylindrical_distance(Position);
    vertexColor = Color * sample_lightmap(Sampler2, UV2);
#else
    vertexColor = Color;
#endif
    texCoord0 = UV0;
}
