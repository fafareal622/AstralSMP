#version 330

#moj_import <minecraft:fog.glsl>
#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>
#moj_import <minecraft:sample_lightmap.glsl>

in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV2;

uniform sampler2D Sampler2;

out float sphericalVertexDistance;
out float cylindricalVertexDistance;
out vec4 vertexColor;
out vec2 texCoord0;

out vec3 darkEdges; // -1 to 1 across the screen, then how dark its edges are from 0 to 1, or 2 to 3 for a rainbow

//!darkness

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);

    // The title is 1024x576 around the middle of the screen. Stretch it to the edges of whatever size the screen is
    darkEdges = vec3(0.0, 0.0, -1.0);
    float darkness = ProjMat[3][3] > 0.5 ? edgeDarkness() : -1.0; // only on the screen, not on text in the world
    if (darkness >= 0.0) {
        gl_Position.xy *= 1.004 / (vec2(512.0, 288.0) * abs(vec2(ProjMat[0][0], ProjMat[1][1])));
        darkEdges = vec3(gl_Position.xy, darkness);
    }

    sphericalVertexDistance = fog_spherical_distance(Position);
    cylindricalVertexDistance = fog_cylindrical_distance(Position);
    vertexColor = Color * sample_lightmap(Sampler2, UV2);
    texCoord0 = UV0;
}
