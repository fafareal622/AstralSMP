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
