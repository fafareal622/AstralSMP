#version 330

#if !defined(IS_GUI) && !defined(IS_SEE_THROUGH)
#moj_import <minecraft:fog.glsl>
#moj_import <minecraft:sample_lightmap.glsl>
#endif

#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>

in vec3 Position;
in vec4 Color;
in vec2 UV0;
#if !defined(IS_GUI) && !defined(IS_SEE_THROUGH)
in ivec2 UV2;
#endif

#if !defined(IS_GUI) && !defined(IS_SEE_THROUGH)
uniform sampler2D Sampler2;
out float sphericalVertexDistance;
out float cylindricalVertexDistance;
#endif

out vec4 vertexColor;
out vec2 texCoord0;

#ifdef IS_GUI
out vec3 darkEdges; // -1 to 1 across the screen, then how dark its edges are from 0 to 1, or 2 to 3 for a rainbow

//!darkness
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
