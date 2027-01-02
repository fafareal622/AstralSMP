#version 330

#moj_import <minecraft:light.glsl>
#moj_import <minecraft:fog.glsl>
#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>
#moj_import <minecraft:sample_lightmap.glsl>

in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV1;
in ivec2 UV2;
in vec3 Normal;

uniform sampler2D Sampler1;
uniform sampler2D Sampler2;

out float sphericalVertexDistance;
out float cylindricalVertexDistance;
out vec4 vertexColor;
out vec4 lightMapColor;
out vec4 overlayColor;

out vec2 texCoord0;

// AstralSMP: the smooth ball. Its model is a square that always faces the camera, with an invisible texture whose
// colour tells each corner which one it is (see black_hole in art.py). The fragment shader draws the ball on it
uniform sampler2D Sampler0;
out vec3 ballView;           // where this is, seen from the camera
out vec2 ballAt;             // -1 to 1 across the square
flat out vec3 ballCorner;    // both of these again at one of the corners
flat out vec3 ballCornerAt; // and then 1 if this is a ball, or 0 if it is any other item
flat out vec3 ballEye;

//!corners

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);

    sphericalVertexDistance = fog_spherical_distance(Position);
    cylindricalVertexDistance = fog_cylindrical_distance(Position);

    vertexColor = minecraft_mix_light(Light0_Direction, Light1_Direction, Normal, Color);
    lightMapColor = sample_lightmap(Sampler2, UV2);
    overlayColor = texelFetch(Sampler1, UV1, 0);

    texCoord0 = UV0;
    astralBall();
}
