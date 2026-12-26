#version 330
#extension GL_ARB_separate_shader_objects : require

// Minecraft 26.3's text shader. The only change is move_item_name(), used for GUI text.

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
// Moves the name of the held item from above the hotbar to the right of it.
// The shader isn't told what text it is drawing, so the name is recognised by its height
// on the screen: its top is 59 pixels from the bottom, or 45 in creative mode.
vec3 move_item_name(vec3 pos) {
    vec2 screen = ceil(vec2(2.0 / ProjMat[0][0], 2.0 / abs(ProjMat[1][1])) - 0.01);
    float middle = floor(screen.x / 2.0);
    float space = middle - 91.0; // beside the hotbar
    if (space < 40.0 || abs(pos.x - middle) > 110.0) return pos;

    int corner = gl_VertexID % 4; // 0 and 3 are the top of a letter, 1 and 2 the bottom
    bool top = corner == 0 || corner == 3;
    // Measure from the top of the letter. 8 pixels tall, or 12 for accented letters.
    float up = screen.y - pos.y + (top ? 0.0 : 8.0);
    bool survival = abs(up - 59.0) < 0.1 || abs(up - 58.0) < 0.1 || (top && abs(up - 62.0) < 0.1);
    bool creative = abs(up - 45.0) < 0.1 || abs(up - 44.0) < 0.1;
    if (!survival && !creative) return pos;

    pos.x += 91.0 + min(space, 156.0) / 2.0;
    pos.y += survival ? 44.0 : 30.0;
    return pos;
}
#endif

void main() {
    vec3 pos = Position;
#ifdef IS_GUI
    pos = move_item_name(pos);
#endif
    gl_Position = ProjMat * ModelViewMat * vec4(pos, 1.0);

#if !defined(IS_GUI) && !defined(IS_SEE_THROUGH)
    sphericalVertexDistance = fog_spherical_distance(Position);
    cylindricalVertexDistance = fog_cylindrical_distance(Position);
    vertexColor = Color * sample_lightmap(Sampler2, UV2);
#else
    vertexColor = Color;
#endif
    texCoord0 = UV0;
}
