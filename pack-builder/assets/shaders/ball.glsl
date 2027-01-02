const float BALL_SIZE = 0.55 / 1.5; // its radius next to half the square. The plain ball inside has a radius of 0.5

float ballHash(vec3 p) {
    p = fract(p * vec3(0.1031, 0.1030, 0.0973));
    p += dot(p, p.yxz + 33.33);
    return fract((p.x + p.y) * p.z);
}

float ballNoise(vec3 p) {
    vec3 i = floor(p), f = fract(p);
    f = f * f * f * (f * (f * 6.0 - 15.0) + 10.0);
    vec2 o = vec2(0.0, 1.0);
    return mix(mix(mix(ballHash(i), ballHash(i + o.yxx), f.x), mix(ballHash(i + o.xyx), ballHash(i + o.yyx), f.x), f.y),
            mix(mix(ballHash(i + o.xxy), ballHash(i + o.yxy), f.x), mix(ballHash(i + o.xyy), ballHash(i + o.yyy), f.x), f.y), f.z);
}

float ballClouds(vec3 p) {
    return ballNoise(p) * 0.70 + ballNoise(p * 2.1 + 7.3) * 0.25 + ballNoise(p * 4.3 + 19.1) * 0.05;
}

vec3 ballTurn(vec3 p, float angle) {
    float c = cos(angle), s = sin(angle);
    return vec3(c * p.x - s * p.z, p.y, s * p.x + c * p.z);
}

/** Soft violet clouds winding around a dark middle. outwards is the way out of the ball here, and edge is 1 at its outline. */
vec3 ballColor(vec3 outwards, float edge) {
    // One slow turn every 24 seconds, and everything else repeats with it. GameTime starts over every 1200 seconds, which
    // is exactly 50 turns, so the clouds never jump
    float turn = fract(GameTime * 50.0) * 6.28318531;
    vec3 p = ballTurn(outwards, turn + outwards.y * 0.9);
    vec3 drift = 0.35 * vec3(cos(turn), sin(turn), cos(turn + 2.1));
    vec3 bend = vec3(ballNoise(p * 1.6 + drift), ballNoise(p * 1.6 + 31.7 - drift), ballNoise(p * 1.6 + 57.1 + drift.zxy)) - 0.5;
    float thick = ballClouds(vec3(p.x * 1.5, p.y * 2.0, p.z * 1.5) + bend * 1.3);
    thick = mix(thick, 0.52, smoothstep(0.80, 1.0, edge) * 0.85);       // squeezed together at the outline, they would flicker
    float wisps = smoothstep(0.22, 0.84, thick);
    float open = smoothstep(0.34, 1.04, edge + (thick - 0.5) * 0.7);   // the dark middle has a ragged edge
    float light = open * (0.20 + 0.78 * wisps) + 0.12 * wisps;
    vec3 color = mix(vec3(0.016, 0.006, 0.040), vec3(0.175, 0.060, 0.400), smoothstep(0.0, 0.42, light));
    color = mix(color, vec3(0.450, 0.200, 0.860), smoothstep(0.34, 0.86, light));
    color = mix(color, vec3(0.700, 0.500, 1.000), smoothstep(0.74, 1.30, light));
    color += vec3(0.120, 0.080, 0.260) * pow(edge, 8.0);          // light bent around the outline
    float grain = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715)))) - 0.5;
    return color + grain / 255.0;                                      // hides banding
}

void setBallDepth(vec3 at) {
    vec4 clip = ProjMat * vec4(at, 1.0);
    #ifdef RENDERPEARL_DEPTH_IS_ZERO_TO_ONE
    gl_FragDepth = clamp(clip.z / clip.w, 0.0, 1.0);
    #elif defined(ASTRAL_GUESS_DEPTH)
    // Before 26.3 nothing says which of the two it is, but the depth the game gave the square does
    vec4 square = ProjMat * vec4(ballView, 1.0);
    float plain = square.z / square.w, halved = plain * 0.5 + 0.5, depth = clip.z / clip.w;
    bool zeroToOne = abs(gl_FragCoord.z - plain) < abs(gl_FragCoord.z - halved);
    gl_FragDepth = clamp(zeroToOne ? depth : depth * 0.5 + 0.5, 0.0, 1.0);
    #else
    gl_FragDepth = clamp(clip.z / clip.w * 0.5 + 0.5, 0.0, 1.0);
    #endif
}

/** How strongly water-like rings cross a bubble here: drops fall on it all over, and each sends out a few rings. */
float bubbleRipples(vec3 outwards, float time) {
    float sum = 0.0;
    for (int i = 0; i < 6; i++) {
        float turns = time / 50.0 + float(i) / 6.0, part = fract(turns);
        vec3 seed = vec3(floor(turns) * 0.37 + 1.0, float(i) * 1.7, 3.1);
        float height = ballHash(seed) * 2.0 - 1.0, around = ballHash(seed + 5.3) * 6.28318531;
        vec3 drop_ = vec3(sqrt(1.0 - height * height) * vec2(cos(around), sin(around)), height).xzy;
        float away = acos(clamp(dot(outwards, drop_), -1.0, 1.0)) - part * 2.2; // behind the first ring is less than 0
        float rings = away > 0.06 ? 0.0 : pow(0.5 + 0.5 * cos(away * 42.0), 6.0) * exp(away * 5.0);
        sum += rings * (1.0 - part) * smoothstep(0.0, 0.06, part);
    }
    return sum;
}

/** The clear ball of the God armour. It can't be see-through in this pass, so it leaves out pixels instead. */
void drawBubble() {
    float time = GameTime * 24000.0, age = mod(time - ballCornerAt.x, 24000.0);
    bool closing = ballCornerAt.y > 0.5;
    age = age > 23900.0 ? 0.0 : age > 1200.0 && !closing ? 1200.0 : age;
    float size = clamp(age / 10.0, 0.0, 1.0);
    size = closing ? 1.0 - size * size : 1.0 - pow(1.0 - size, 3.0);
    float radius = 10.0 * size;
    vec3 ray = normalize(ballView - ballEye), from = ballEye - ballCorner;
    float b = dot(from, ray), d = b * b - dot(from, from) + radius * radius;
    if (d < 0.0 || radius < 0.05) discard;
    float grain = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715))));
    for (int i = 0; i < 2; i++) { // its near side, then the far one behind it
        float reach = -b + (i == 0 ? -sqrt(d) : sqrt(d));
        if (reach <= 0.05) continue;
        vec3 hit = ballEye + ray * reach, outwards = (hit - ballCorner) / radius;
        float facing = clamp(abs(dot(outwards, ray)), 0.0, 1.0);
        outwards = transpose(mat3(ModelViewMat)) * outwards;
        float ripples = bubbleRipples(outwards, time), rim = pow(1.0 - facing, 3.0);
        float burst = (1.0 - clamp(age / 16.0, 0.0, 1.0)) * 0.35;           // brighter while it opens or closes
        float cover = clamp(ripples * 0.75 + rim * 0.6 + burst + 0.02, 0.0, 0.9);
        if (cover <= grain) continue;
        float hue = outwards.y * 1.4 + atan(outwards.z, outwards.x) + time * 0.02;
        vec3 color = 0.55 + 0.45 * cos(hue + vec3(2.6, 0.3, 5.6));
        color = mix(color, vec3(0.25, 0.95, 1.0), 0.45);
        color = mix(color, vec3(1.0), clamp(ripples * 0.6 + rim * 0.2, 0.0, 0.7));
        setBallDepth(hit);
        fragColor = apply_fog(vec4(color, 1.0), sphericalVertexDistance, cylindricalVertexDistance, FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd, FogColor);
        return;
    }
    discard;
}

void drawBall() {
    if (ballCornerAt.z > 1.5) {
        drawBubble();
        return;
    }
    vec3 across = ballView - ballCorner;
    vec2 step_ = ballAt - ballCornerAt.xy;
    float half_ = length(across) / max(length(step_), 1.0e-4);          // half the square, in blocks
    vec3 center = vec3(ballView.xy - half_ * ballAt * sign(across.xy * step_), ballView.z);
    float radius = half_ * BALL_SIZE;
    vec3 ray = normalize(ballView - ballEye), from = ballEye - center;
    float b = dot(from, ray), c = dot(from, from) - radius * radius;
    float d = b * b - c;
    if (d < 0.0) discard;
    float far = -b + sqrt(d), near = -b - sqrt(d);
    float reach = near > 0.05 ? near : far;                            // from inside, its far wall
    if (reach <= 0.05) discard;
    vec3 hit = ballEye + ray * reach;
    vec3 outwards = (hit - center) / radius;
    float facing = clamp(abs(dot(outwards, ray)), 0.0, 1.0);
    vec3 color = ballColor(transpose(mat3(ModelViewMat)) * outwards, near > 0.05 ? sqrt(1.0 - facing * facing) : 0.75);

    // so that things in front of the ball, behind it and inside it look right
    // From inside, its wall goes in front of everything, as the plain ball is in there too
    setBallDepth(near > 0.05 ? hit : ballEye + ray * 0.1);
    fragColor = apply_fog(vec4(color, 1.0), sphericalVertexDistance, cylindricalVertexDistance, FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd, FogColor);
}
