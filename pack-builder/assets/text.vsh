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
layout(location = 4) out vec3 darkEdges; // -1 to 1 across the screen, then how dark its edges are from 0 to 1

// AstralSMP: the dark screen edges are a title in a colour that no other text uses. Its blue says how dark they
// are, from 16 to 116 (see VoidFx.java)
float edgeDarkness() {
    ivec3 c = ivec3(round(Color.rgb * 255.0));
    return c.r == 7 && c.g == 3 && c.b >= 16 && c.b <= 116 ? float(c.b - 16) / 100.0 : -1.0;
}
#endif

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);

#ifdef IS_GUI
    // The title is 1024x576 around the middle of the screen. Stretch it to the edges of whatever size the screen is
    darkEdges = vec3(0.0, 0.0, -1.0);
    float darkness = edgeDarkness();
    if (darkness >= 0.0) {
        gl_Position.xy *= 1.004 / (vec2(512.0, 288.0) * abs(vec2(ProjMat[0][0], ProjMat[1][1])));
        darkEdges = vec3(gl_Position.xy, darkness);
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
