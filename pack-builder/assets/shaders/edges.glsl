// AstralSMP: what covers the edge of the screen here. It is worked out for every pixel, so the fade has no steps
vec4 edgeColor() {
    bool rainbow = darkEdges.z > 1.5;
    float strength = rainbow ? darkEdges.z - 2.0 : darkEdges.z;
    vec2 pixel = max(fwidth(darkEdges.xy), vec2(1.0e-6));
    vec2 inwards = max(1.0 - abs(darkEdges.xy), 0.0) / pixel;   // pixels to the nearest side, and to the top or bottom
    float reach = (rainbow ? 0.17 : mix(0.12, 0.22, strength)) * 2.0 / pixel.y; // a share of the screen's height
    vec2 near = clamp(1.0 - inwards / reach, 0.0, 1.0);
    vec2 clear = 1.0 - pow(near, vec2(2.6));
    float fade = 1.0 - clear.x * clear.y;                       // darkest at the very edge, blending in the corners
    float grain = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715)))) - 0.5;
    if (rainbow) { // once through all the colours around the screen, turning round every 8 seconds
        float turn = atan(darkEdges.y, darkEdges.x) / 6.28318531 + GameTime * 150.0;
        vec3 color = 0.6 + 0.4 * cos(6.28318531 * (turn - vec3(0.0, 1.0, 2.0) / 3.0));
        return vec4(color, clamp(0.45 * strength * fade + grain / 255.0, 0.0, 1.0));
    }
    return vec4(0.016, 0.006, 0.031, clamp(0.94 * pow(strength, 0.7) * fade + grain / 255.0, 0.0, 1.0)); // the grain hides banding
}
