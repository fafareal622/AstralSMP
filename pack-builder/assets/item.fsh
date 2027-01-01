#version 330
#extension GL_ARB_separate_shader_objects : require

#if !defined(OIT) && !defined(GLINT)
#define ASTRAL_BALL
#include <minecraft:projection.glsl>
#endif
#if defined(GLINT) || defined(ASTRAL_BALL)
#include <minecraft:globals.glsl>
#endif
#include <minecraft:fog.glsl>
#include <minecraft:dynamictransforms.glsl>
#include <minecraft:oit.glsl>

uniform sampler2D Sampler0;

#ifdef GLINT
uniform sampler2D GlintSampler;
#endif

#ifndef OIT_ALPHA_ONLY
layout(location = 0) in float sphericalVertexDistance;
layout(location = 1) in float cylindricalVertexDistance;
#endif
layout(location = 2) in vec4 vertexColor;
#ifndef OIT_ALPHA_ONLY
layout(location = 3) in vec4 lightMapColor;
layout(location = 4) in vec4 overlayColor;
#endif
layout(location = 5) in vec2 texCoord0;
#ifdef GLINT
layout(location = 6) in vec2 texCoordGlint;
#endif

#ifndef OIT_ALPHA_ONLY
layout(location = 0) out vec4 fragColor;
#endif

#ifndef OIT_ALPHA_ONLY
vec4 calculateFinalColor(vec4 color) {
    color.rgb = mix(overlayColor.rgb, color.rgb, overlayColor.a);
    color *= lightMapColor;

    #ifdef GLINT
    vec4 glintColor = GlintAlpha * texture(GlintSampler, texCoordGlint);// Glint color modulator?
    // Matches BlendFuntion.GLINT
    color.rgb += glintColor.rgb * glintColor.rgb;
    #endif

    #ifdef OIT_ACCUMULATE
    color = sampleColorForAccumulation(color);
    vec4 fogColor = vec4(FogColor.rgb * color.a, FogColor.a);
    #else
    vec4 fogColor = FogColor;
    #endif

    return apply_fog(color, sphericalVertexDistance, cylindricalVertexDistance, FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd, fogColor);
}
#endif

#ifdef ASTRAL_BALL
// AstralSMP: a smooth ball, drawn on a square that faces the camera. See item.vsh
layout(location = 7) in vec3 ballView;
layout(location = 8) in vec2 ballAt;
layout(location = 9) flat in vec3 ballCorner;
layout(location = 10) flat in vec3 ballCornerAt;
layout(location = 11) flat in vec3 ballEye;
layout(location = 12) flat in vec2 ballPhase;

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

void drawBall() {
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
    vec4 clip = ProjMat * vec4(near > 0.05 ? hit : ballEye + ray * 0.1, 1.0);
    #ifdef RENDERPEARL_DEPTH_IS_ZERO_TO_ONE
    gl_FragDepth = clamp(clip.z / clip.w, 0.0, 1.0);
    #else
    gl_FragDepth = clamp(clip.z / clip.w * 0.5 + 0.5, 0.0, 1.0);
    #endif
    fragColor = apply_fog(vec4(color, 1.0), sphericalVertexDistance, cylindricalVertexDistance, FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd, FogColor);
}

// The stardust summoning ritual. The phases are 1 opening, 2 steady, 3 closing, 4 summoning and 5 the burst

const float TAU = 6.28318531;
// Gold, iron, diamond, redstone, lapis, coal, copper, emerald, netherite. The same as in Ore.java
const vec3 ORES[9] = vec3[](vec3(1.000, 0.847, 0.239), vec3(0.949, 0.949, 0.949), vec3(0.361, 0.957, 0.941),
        vec3(1.000, 0.165, 0.122), vec3(0.184, 0.357, 1.000), vec3(0.169, 0.169, 0.188), vec3(0.941, 0.478, 0.235),
        vec3(0.173, 0.910, 0.420), vec3(0.431, 0.353, 0.400));

/** A whole number is exactly that ore. In between, one melts into the next. */
vec3 oreColor(float i) {
    float whole = floor(i);
    int k = int(mod(whole, 9.0));
    return mix(ORES[k], ORES[(k + 1) % 9], smoothstep(0.2, 0.8, i - whole));
}

/** Turns in a cycle that fits into the 1200 seconds GameTime takes to start over, so that nothing jumps when it does. */
float turns(float per1200) {
    return fract(GameTime * per1200);
}

float phaseAge() {
    return mod(GameTime * 24000.0 - ballPhase.y + 48000.0, 24000.0);
}

// ---- The ritual's magic circle ----

const float CIRCLE_TAU = 6.28318531;

/** An angle after this many whole turns in 1200 seconds, which is when the clock starts over. */
float circleSpin(float time, float turns) {
    return fract(time * turns / 1200.0) * CIRCLE_TAU;
}

vec2 circleRotate(vec2 p, float angle) {
    float c = cos(angle), s = sin(angle);
    return vec2(c * p.x + s * p.y, c * p.y - s * p.x);
}

/** How much of this pixel a line covers. off is the way to its middle, and px how much of it one pixel spans. */
float circleLine(float off, float halfWidth, float px) {
    float w = max(halfWidth, px * 0.6);
    return clamp((w - abs(off)) / max(px, 1.0e-5) + 0.5, 0.0, 1.0) * halfWidth / w;
}

float circleGlow(float off, float reach) {
    float x = max(0.0, 1.0 - abs(off) / reach);
    return x * x * x;
}

/** The ore's colour as light. The dark ones shine pale, or nobody could see them at night. */
vec3 circleLight(float i) {
    vec3 c = oreColor(i);
    float dark = 1.0 - smoothstep(0.30, 0.75, max(c.r, max(c.g, c.b)));
    return mix(c, c * 0.9 + vec3(0.42, 0.40, 0.52), dark);
}

/** Lays light on what is there already. lit.rgb is colour times strength, lit.a the strength. */
void circleAdd(inout vec4 lit, vec3 color, float strength) {
    lit += vec4(color, 1.0) * max(strength, 0.0);
}

/** One of 512 angular runes, in a box from -1 to 1. */
float circleRune(vec2 q, int seed, float halfWidth, float px) {
    int bits = (seed * 181 + 77) & 511;
    bits |= 1 << (seed * 5 % 3);                                  // never an empty one
    float far = 9.0;
    const vec2 at[6] = vec2[6](vec2(-0.55, -0.9), vec2(0.55, -0.9), vec2(-0.55, 0.0), vec2(0.55, 0.0), vec2(-0.55, 0.9), vec2(0.55, 0.9));
    const ivec2 ends[9] = ivec2[9](ivec2(0, 4), ivec2(1, 5), ivec2(0, 3), ivec2(2, 1), ivec2(2, 5), ivec2(4, 3), ivec2(0, 1), ivec2(2, 3), ivec2(4, 5));
    for (int k = 0; k < 9; k++) {
        if ((bits >> k & 1) == 0) continue;
        vec2 a = at[ends[k].x], ab = at[ends[k].y] - a, ap = q - a;
        far = min(far, length(ap - ab * clamp(dot(ap, ab) / dot(ab, ab), 0.0, 1.0)));
    }
    return circleLine(far, halfWidth, px);
}

/** x: whether the light drawing the circle has been here. y: whether it is here right now. along goes from 0 to 1. */
vec2 circleDrawn(float along, float progress) {
    float head = progress * 1.06 - along;
    return vec2(smoothstep(0.0, 0.015, head), progress < 1.0 ? smoothstep(0.0, 0.022, head) * (1.0 - smoothstep(0.022, 0.09, head)) : 0.0);
}

/**
 * A flat circle of light: a nine-pointed star with a medallion for each ore at its points, in rings that turn
 * against each other.
 *
 * p: blocks from the middle. phase, age: see RitualLight, in ticks. time: seconds
 */
vec4 ritualCircle(vec2 p, int phase, float age, float time) {
    vec2 px_ = dFdx(p), py_ = dFdy(p);                            // before anything that could skip them
    float open = phase == 1 ? clamp(age / 60.0, 0.0, 1.0) : 1.0;
    float shut = phase == 3 ? clamp(age / 30.0, 0.0, 1.0) : 0.0;
    float build = phase == 4 ? clamp(age / 270.0, 0.0, 1.0) : phase == 5 ? 1.0 - smoothstep(0.0, 30.0, age) : 0.0;
    float flash = phase == 5 ? pow(1.0 - clamp(age / 30.0, 0.0, 1.0), 2.0) : 0.0;
    p /= 1.0 + 0.10 * shut * shut;                                // drifts apart as it closes

    float r = max(length(p), 1.0e-3);
    if (r > 4.5 || shut >= 1.0) return vec4(0.0);
    vec2 out_ = p / r;
    float px = abs(dot(px_, out_)) + abs(dot(py_, out_));         // how much one pixel spans, outwards
    float wide = max(length(px_), length(py_));                   // and in its longest direction
    float steadyBreath = 0.5 + 0.5 * sin(circleSpin(time, 300.0));

    float spinA = circleSpin(time, 12.0), spinB = -circleSpin(time, 15.0), spinC = -circleSpin(time, 8.0);
    vec2 a = circleRotate(p, spinA), b = circleRotate(p, spinB), c = circleRotate(p, spinC);
    float turnA = fract(atan(a.y, a.x) / CIRCLE_TAU), turnB = fract(atan(b.y, b.x) / CIRCLE_TAU), turnC = fract(atan(c.y, c.x) / CIRCLE_TAU);
    vec3 hue = circleLight(turnA * 9.0);
    const vec3 PALE = vec3(0.93, 0.88, 1.0);

    vec2 drawOuter = circleDrawn(turnB, clamp(open / 0.55, 0.0, 1.0));
    vec2 drawMain = circleDrawn(fract(1.0 - turnA), clamp((open - 0.12) / 0.55, 0.0, 1.0));
    float drawStar = clamp((open - 0.35) / 0.45, 0.0, 1.0);
    vec2 drawInner = circleDrawn(turnC, clamp((open - 0.5) / 0.5, 0.0, 1.0));
    vec4 lit = vec4(0.0);

    // Soft light within, drifting like mist
    vec3 drift = vec3(cos(circleSpin(time, 30.0)), sin(circleSpin(time, 30.0)), 0.0) * 0.5;
    float mist = ballNoise(vec3(a * 1.1, 3.0) + drift) * 0.65 + ballNoise(vec3(a * 2.6, 9.0) - drift) * 0.35;
    float within = smoothstep(4.25, 2.6, r) * mix(0.35, 1.0, smoothstep(0.9, 1.7, r));         // the altar stays clear
    vec3 haze = mix(PALE, hue, smoothstep(0.3, 1.4, r) * 0.75);
    circleAdd(lit, haze, within * open * (0.05 + 0.26 * smoothstep(0.35, 0.85, mist)) * (0.8 + 0.2 * steadyBreath + build * 1.3));
    circleAdd(lit, vec3(0.72, 0.52, 1.0), exp(-abs(r - 1.55) * (r < 1.55 ? 2.0 : 2.6)) * open * (0.20 + 0.06 * steadyBreath + 0.5 * build));

    // Outer rings, with ticks between them
    float ring = circleLine(r - 4.10, 0.014, px) + 0.9 * circleLine(r - 3.93, 0.024, px);
    circleAdd(lit, mix(hue, PALE, 0.35), ring * 1.1 * drawOuter.x);
    circleAdd(lit, hue, (circleGlow(r - 3.93, 0.24) * 0.34 + circleGlow(r - 4.10, 0.14) * 0.16) * drawOuter.x);
    float tick = (fract(turnB * 72.0) - 0.5) * CIRCLE_TAU * r / 72.0;
    bool big = int(floor(turnB * 72.0)) % 8 == 4;
    circleAdd(lit, big ? PALE : mix(hue, PALE, 0.5), circleLine(tick, big ? 0.020 : 0.009, wide) * smoothstep(px, 0.0, abs(r - 4.015) - (big ? 0.085 : 0.045)) * 0.9 * drawOuter.x);

    // Main ring, and a thread through the medallions that is one arc for each ore
    circleAdd(lit, mix(hue, PALE, 0.3), (circleLine(r - 3.02, 0.022, px) * 1.1 + circleLine(r - 3.10, 0.008, px) * 0.8) * drawMain.x);
    circleAdd(lit, hue, circleGlow(r - 3.04, 0.26) * 0.34 * drawMain.x);

    // The medallions
    float spot = floor(turnA * 9.0 + 0.5);                        // the nearest one
    int ore = int(spot) % 9;
    vec2 m = circleRotate(a, spot * CIRCLE_TAU / 9.0) - vec2(3.515, 0.0);
    float md = length(m), pop = 1.0;
    if (open < 1.0) {
        float since = clamp((open - 0.12) / 0.55, 0.0, 1.0) * 1.06 - fract(1.0 - float(ore) / 9.0);
        pop = smoothstep(0.0, 0.12, since) * (1.0 + 0.5 * smoothstep(0.25, 0.08, since));
    }
    vec3 own = oreColor(float(ore)), shine = circleLight(float(ore));
    float body = 0.315 * min(pop, 1.0);
    float arc = circleLine(r - 3.515, 0.030, px) * smoothstep(0.0, 0.03, md - 0.43);
    circleAdd(lit, circleLight(float(ore)), (arc * 0.95 + circleGlow(r - 3.515, 0.17) * 0.30 * smoothstep(0.3, 0.6, md)) * drawMain.x);
    // beads where one arc becomes the next
    vec2 bead = circleRotate(a, (floor(turnA * 9.0) + 0.5) * CIRCLE_TAU / 9.0) - vec2(3.515, 0.0);
    float bd = abs(bead.x) + abs(bead.y);
    circleAdd(lit, PALE, (smoothstep(wide, -wide, bd - 0.075) + circleGlow(bd, 0.22) * 0.5) * drawMain.x);
    if (body > 0.01) {
        circleAdd(lit, shine, circleGlow(md - body, 0.20) * (0.55 + 0.5 * build) * min(pop, 1.0));
        float disc = smoothstep(wide * 0.7, -wide * 0.7, md - body);
        if (disc > 0.0) {                                         // solid, in the ore's true colour, lit from its edge
            vec3 face = own * (0.50 + 0.55 * smoothstep(0.0, body, md)) + shine * 0.10;
            bool bright = dot(own, vec3(0.30, 0.59, 0.11)) > 0.57;
            float rune = circleRune(vec2(-m.y, -m.x) / (body * 0.58), ore + 3, 0.13, wide / (body * 0.58));
            face = mix(face, bright ? own * 0.16 : mix(shine, vec3(1.0), 0.75), rune);
            lit = mix(lit, vec4(face, 1.0) * 1.9, disc);
        }
        circleAdd(lit, mix(shine, vec3(1.0), 0.45), (circleLine(md - body, 0.020, wide) * 1.5 + circleLine(md - body * 1.22, 0.007, wide) * 0.9) * min(pop, 1.3));
    }

    // The star: three triangles, each side running from one ore's colour into another's. And a finer one turning against it
    if (r < 3.3) {
        vec2 ax = circleRotate(px_, spinA), ay = circleRotate(py_, spinA);
        for (int i = 0; i < 9; i++) {
            float angle = (float(i) + 1.5) * CIRCLE_TAU / 9.0;
            vec2 n = vec2(cos(angle), sin(angle));
            float off = dot(a, n) - 1.51, along = dot(a, vec2(-n.y, n.x)) / 2.615;    // 3.02 * cos and sin of 60 degrees
            if (abs(off) < 0.25 && abs(along) < 1.03) {
                float there = smoothstep(1.015, 0.995, abs(along)) * step(along * 0.5 + 0.5, drawStar * 1.04 - 0.01);
                float span = abs(dot(ax, n)) + abs(dot(ay, n));
                vec3 color = circleLight(mod(float(i) + 1.5 * (along + 1.0), 9.0));
                circleAdd(lit, mix(color, vec3(1.0), 0.22), circleLine(off, 0.019, span) * 1.15 * there);
                circleAdd(lit, color, circleGlow(off, 0.20) * (0.30 + 0.35 * build) * there);
                float tip = (along * 0.5 + 0.5 - drawStar) * 5.23;
                if (drawStar > 0.0 && drawStar < 1.0) circleAdd(lit, vec3(1.0), 2.0 * circleGlow(length(vec2(off, tip)), 0.25));
            }
            vec2 thin = b;
            angle = (float(i) + 1.0) * CIRCLE_TAU / 9.0;
            n = vec2(cos(angle), sin(angle));
            off = dot(thin, n) - 2.313; along = dot(thin, vec2(-n.y, n.x)) / 1.941;   // 3.02 * cos and sin of 40 degrees
            if (abs(off) < 0.12 && abs(along) < 1.0) circleAdd(lit, PALE, smoothstep(1.0, 0.985, abs(along)) * (circleLine(off, 0.006, wide) * 0.65 + circleGlow(off, 0.10) * (0.06 + 0.5 * build)) * drawStar);
        }
    }

    // A band of small runes around the altar
    circleAdd(lit, mix(hue, PALE, 0.5), (circleLine(r - 1.80, 0.012, px) + circleLine(r - 2.20, 0.012, px) + circleGlow(r - 1.80, 0.12) * 0.25 + circleGlow(r - 2.20, 0.12) * 0.25) * drawInner.x);
    if (abs(r - 2.0) < 0.16) {
        float cell = turnC * 36.0;
        vec2 q = vec2((0.5 - fract(cell)) * CIRCLE_TAU * 2.0 / 36.0, r - 2.0) / 0.105;
        float shown = circleRune(q, int(floor(cell)) * 7 + 5, 0.15, wide / 0.105);
        shown = mix(shown, 0.22, smoothstep(0.035, 0.09, wide));   // just a soft band once they are too small to make out
        float wink = 0.55 + 0.45 * sin(circleSpin(time, 400.0) + floor(cell) * 2.4);
        circleAdd(lit, mix(hue, vec3(1.0), 0.6), shown * (0.55 + 0.45 * wink + build) * drawInner.x);
    }

    // While something is being summoned: rays from the altar to each medallion, and sparks running faster and faster
    if (build > 0.0) {
        float side = (fract(turnA * 9.0 + 0.5) - 0.5) * CIRCLE_TAU * r / 9.0;
        float ray = exp(-side * side / (0.006 + 0.03 * build)) * smoothstep(1.5, 1.9, r) * smoothstep(3.3, 2.7, r);
        circleAdd(lit, mix(shine, vec3(1.0), 0.3), ray * smoothstep(0.15, 0.7, build) * 0.9);
        float run = phase == 4 ? age : 270.0 + age;
        float lap = fract(turnA * 3.0 - run * 0.004 - run * run * 0.00006);
        circleAdd(lit, vec3(1.0), pow(lap, 9.0) * smoothstep(1.0, 0.97, lap) * (circleGlow(r - 3.04, 0.20) + circleGlow(r - 3.93, 0.20)) * smoothstep(0.0, 0.25, build) * 1.8);
        float petal = abs(r - 2.62 - 0.30 * cos(turnB * CIRCLE_TAU * 9.0)), petal2 = abs(r - 2.62 + 0.30 * cos(turnB * CIRCLE_TAU * 9.0));
        circleAdd(lit, mix(hue, PALE, 0.5), (circleLine(petal, 0.012, wide) + circleLine(petal2, 0.012, wide) + (circleGlow(petal, 0.14) + circleGlow(petal2, 0.14)) * 0.3) * smoothstep(0.35, 0.8, build));
    }

    // The light that draws it
    circleAdd(lit, vec3(1.0), 2.2 * (drawOuter.y * circleGlow(r - 4.0, 0.30) + drawMain.y * (circleGlow(r - 3.04, 0.26) + circleGlow(r - 3.515, 0.2)) + drawInner.y * circleGlow(r - 2.0, 0.34)));

    // A wave from the middle: each pulse, when the beam fires, and a big one at the burst
    float since = phase == 2 ? age / 40.0 : phase == 1 ? (age - 30.0) / 30.0 : phase == 5 ? age / 22.0 : -1.0;
    if (since > 0.0 && since < 1.0) {
        float reach = 1.0 + 3.5 * (1.0 - (1.0 - since) * (1.0 - since)), behind = reach - r;
        float crest = behind > 0.0 ? exp(-behind * 2.6) : exp(behind * 14.0);
        float force = crest * (1.0 - since * since) * (phase == 5 ? 2.0 : 1.0);
        lit *= 1.0 + 1.1 * force;
        circleAdd(lit, mix(hue, vec3(1.0), 0.55), force * 0.42);
    }
    lit *= 1.0 + 0.5 * build;
    circleAdd(lit, vec3(1.0), flash * (0.5 * within + 1.3 * smoothstep(4.3, 3.9, r) * min(lit.a, 1.5)));

    if (shut > 0.0) {                                             // crumbles into glowing pieces
        float grain = ballNoise(vec3(a * 3.4, 1.0)) * 0.7 + ballNoise(vec3(a * 9.0, 5.0)) * 0.3;
        float gone = shut * 0.95 + 0.02 - grain;
        lit *= 1.0 - smoothstep(-0.05, 0.05, gone);
        lit = vec4(mix(lit.rgb, vec3(lit.a), 0.7 * smoothstep(-0.14, -0.03, gone)), lit.a) * (1.0 - shut * shut);
    }

    float strength = lit.a * smoothstep(4.45, 4.22, r);
    vec3 color = lit.rgb / max(lit.a, 1.0e-4);
    color = mix(color, vec3(1.0), smoothstep(1.6, 4.5, strength) * 0.6);                // white hot where it all adds up
    float light = 1.0 - exp(-strength * 1.7);
    // A thin veil of night sky under it all, so that it stands out in daylight too
    float veil = 0.46 * smoothstep(0.1, 0.8, open) * (1.0 - shut) * (1.0 - shut) * smoothstep(4.13, 4.06, r) * smoothstep(1.3, 1.9, r) * (0.75 + 0.5 * mist);
    float alpha = light + veil * (1.0 - light);
    if (alpha < 0.004) return vec4(0.0);
    return vec4((min(color, vec3(1.0)) * light + vec3(0.050, 0.030, 0.120) * veil * (1.0 - light)) / alpha, alpha);
}

void drawCircle() {
    vec4 color = ritualCircle(ballAt * 4.5, int(ballPhase.x + 0.5), phaseAge(), GameTime * 1200.0);
    color.a *= 1.0 - total_fog_value(sphericalVertexDistance, cylindricalVertexDistance, FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd);
    if (color.a < 0.004) discard;
    gl_FragDepth = gl_FragCoord.z;
    fragColor = color;
}

/** Lays a colour over what is there. Both already multiplied by how solid they are. */
void lay(inout vec4 under, vec3 color, float solid) {
    solid = clamp(solid, 0.0, 1.0);
    under = vec4(color * solid, solid) + under * (1.0 - solid);
}

/** Nine threads of light winding up around the beam, each in the colour of one ore, where the ray meets their cylinder. */
void threads(inout vec4 under, vec3 at, float radius, float pixel, float facing, float strength, float heat) {
    float u = atan(at.z, at.x) / TAU * 9.0 + at.y * 1.15 - turns(60.0) * 9.0;
    float n = round(u);
    float off = abs(u - n) / 9.0 * TAU * radius * 0.62;                  // in blocks, across the thread
    float width = max(0.030, pixel * 0.8);
    float bead = 0.65 + 0.35 * sin((at.y * 0.55 - turns(900.0)) * TAU + n * TAU * 4.0 / 9.0);
    vec3 ore = oreColor(n);
    float line = exp(-off * off / (width * width)) * 0.030 / width;
    float haze = exp(-off * off / 0.018) * 0.38;
    float show = strength * smoothstep(0.0, 0.35, facing) * bead;
    lay(under, ore + 0.12, haze * show);
    lay(under, mix(ore, vec3(1.0), 0.40 + 0.25 * heat), line * show * 1.3);
}

void drawLight() {
    int phase = int(ballPhase.x + 0.5);
    float age = phaseAge();
    vec3 ray = normalize(ballView - ballEye), from = ballEye - ballCorner;
    float flat_ = max(length(ray.xz), 1.0e-4);
    float along = -dot(from.xz, ray.xz) / (flat_ * flat_);               // how far to where the ray passes the middle of the
    float line = abs(from.x * ray.z - from.z * ray.x) / flat_;           // beam, even if that is behind you, and how far from it
    float distance_ = length(from.xz);
    float nearest = max(along, 0.0);                                     // and the same without looking backwards
    float miss = along > 0.0 ? line : distance_;
    vec3 close = from + ray * nearest;
    float pixel = nearest * 2.0 / (ProjMat[1][1] * ScreenSize.y);

    // What the phase does to it
    float charge = phase == 4 ? smoothstep(0.0, 1.0, age / 270.0) : phase == 5 ? 1.0 - smoothstep(0.0, 30.0, age) : 0.0;
    float flash = phase == 5 ? exp(-age / 7.0) : 0.0;
    float life = phase == 3 ? 1.0 - smoothstep(0.0, 28.0, age) : 1.0;
    float fired = max(age - 30.0, 0.0);
    float top = phase == 1 ? 0.45 * fired * fired + 2.0 * fired : 1.0e4;    // how high the light has come
    float thread = phase == 1 ? smoothstep(4.0, 30.0, age) * (1.0 - smoothstep(30.0, 34.0, age)) : 0.0;
    float breath = sin(turns(300.0) * TAU);
    float core = (0.335 + 0.012 * breath + 0.10 * charge + 0.30 * flash) * (0.25 + 0.75 * life);
    if (phase == 1) core *= 1.0 + 0.9 * exp(-fired / 6.0);
    core *= max(1.0, distance_ / 85.0);                                  // Minecraft widens its own beam far away. This hides it
    float around_ = mix(0.95, 0.66, charge) + 0.25 * flash + (1.0 - life) * 0.5;

    float y = close.y;
    float head = smoothstep(top + 2.0, top - 6.0, y) * smoothstep(-0.15, 0.10, y);
    float flare = 0.0;                                                   // the pulse running up the beam
    if (phase == 2 || phase == 5) {
        float gap = (y - age * 3.2) / (3.0 + age * 0.10);
        flare = exp(-gap * gap) * exp(-age / 45.0) * smoothstep(0.0, 5.0, age);
    }
    if (phase == 1) flare = exp(-abs(y - top) / 5.0) * step(30.0, age);
    if (phase == 4) {                                                    // rings climbing faster the nearer it is
        float ring = fract(y * 0.16 - age * 0.02 - age * age * 0.0001);
        flare = charge * 0.55 * exp(-pow((ring - 0.5) * 7.0, 2.0));
    }

    vec4 color = vec4(0.0);
    float depthAt = -1.0;
    // The colours climb, and wind around the beam as they do
    float climb = y * 0.22 - turns(200.0) * 9.0;

    // Behind it: the far side of the threads
    float half_ = around_ * around_ - line * line;
    float back = 0.0, front = 0.0, side = 0.0;
    if (half_ > 0.0) {
        side = sqrt(half_) / around_;
        back = along + sqrt(half_) / flat_;
        front = along - sqrt(half_) / flat_;
        vec3 at = from + ray * back;
        if (back > 0.0 && at.y > 0.0 && at.y < top) threads(color, at, around_, pixel, side, 0.55 * life, charge + flash);
    }

    // The glow around it
    float out_ = max(miss - core, 0.0);
    float edge = 1.0 - smoothstep(1.05, 1.46, miss);
    float wave = 0.5 + 0.5 * sin((y * 0.11 - turns(400.0)) * TAU + 2.0 * sin((y * 0.037 - turns(150.0)) * TAU));
    vec3 tint = oreColor(climb + 0.6 + miss * 1.5);
    tint = mix(tint, vec3(dot(tint, vec3(0.333))) + tint * 0.5 + 0.10, 0.25) + 0.05;
    float glow = (0.50 * exp(-out_ * 7.0) + (0.13 + 0.09 * wave) * exp(-out_ * 2.3)) * edge;
    glow *= 1.0 + 0.9 * charge + 2.2 * flare + 2.5 * flash;
    lay(color, mix(tint, vec3(1.0), clamp(flare * 0.35 + flash * 0.7 + charge * 0.05, 0.0, 0.9)), min(glow, 0.9) * head * life);

    // The beam
    float deep = sqrt(max(core * core - line * line, 0.0));
    float solid = smoothstep(core + max(0.02, pixel), core - max(0.02, pixel), line) * head * life;
    float hit = along - deep / flat_;
    if (hit < 0.02) hit = along + deep / flat_;                          // from inside, its far wall
    if (solid > 0.0 && hit > 0.0) {
        vec3 at = from + ray * hit;
        float angle = atan(at.z, at.x) / TAU;
        float facing = deep / core;
        float u = angle * 9.0 + at.y * 1.05 - turns(120.0) * 9.0;
        u += 0.35 * sin((at.y * 0.21 - turns(240.0)) * TAU + angle * TAU * 2.0);   // the bands sway
        vec3 ore = oreColor(u);
        // light running up it in streaks
        float streak = sin(angle * TAU * 5.0 + at.y * 1.3 - turns(1100.0) * TAU) * sin(angle * TAU * 3.0 - at.y * 0.7 + turns(700.0) * TAU);
        float seam = exp(-pow((fract(u) - 0.5) * 9.0, 2.0));
        vec3 body = ore * (0.80 + 0.30 * facing + 0.16 * streak) + seam * 0.20;
        body = mix(body, vec3(1.0), 0.20 * pow(1.0 - facing, 2.0));                    // a bright rim
        body += (flare * 0.45 + charge * 0.10 + flash) * vec3(1.0, 0.97, 0.92);
        lay(color, min(body, vec3(1.0)), solid * 0.97);
        if (solid > 0.5) depthAt = hit;
    }
    // Before it fires: a thin white thread
    if (thread > 0.0) {
        float width = max(0.035, pixel);
        float reach = smoothstep(age * 0.30, age * 0.30 - 2.0, y) * smoothstep(-0.1, 0.1, y);
        lay(color, vec3(1.0, 0.98, 0.93), (exp(-miss * miss / (width * width)) + 0.30 * exp(-miss * 6.0)) * thread * reach * edge);
    }

    // In front of it: the near side of the threads
    if (half_ > 0.0 && front > 0.0) {
        vec3 at = from + ray * front;
        if (at.y > 0.0 && at.y < top) threads(color, at, around_, pixel, side, life, charge + flash);
    }

    // See-through parts end at their far side, or at the ground, so that what is behind them stays visible
    if (depthAt < 0.0) {
        depthAt = along + sqrt(max(1.46 * 1.46 - line * line, 0.0)) / flat_;
        if (ray.y < 0.0) depthAt = min(depthAt, (from.y - 0.02) / -ray.y);
    }
    vec3 at = ballCorner + from + ray * depthAt;
    float fog = total_fog_value(length(at), max(length(at.xz), abs(at.y)), FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd);
    float solidNow = color.a * (1.0 - fog);
    if (solidNow < 0.004 || depthAt < 0.05) discard;
    vec4 clip = ProjMat * ModelViewMat * vec4(at, 1.0);
    #ifdef RENDERPEARL_DEPTH_IS_ZERO_TO_ONE
    gl_FragDepth = clamp(clip.z / clip.w, 0.0, 1.0);
    #else
    gl_FragDepth = clamp(clip.z / clip.w * 0.5 + 0.5, 0.0, 1.0);
    #endif
    float grain = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715)))) - 0.5;
    fragColor = vec4(color.rgb / max(color.a, 1.0e-4) + grain / 255.0, solidNow);
}
#endif

void main() {
    #ifdef ASTRAL_BALL
    int kind = int(ballCornerAt.z + 0.5);
    if (kind == 4) discard;
    if (kind > 0) {
        if (kind == 1) drawBall(); else if (kind == 2) drawLight(); else drawCircle();
        return;
    }
    gl_FragDepth = gl_FragCoord.z;
    #endif
    vec4 color = texture(Sampler0, texCoord0);
    #ifdef ALPHA_CUTOUT
    if (color.a < ALPHA_CUTOUT) {
        discard;
    }
    #endif

    color *= vertexColor * ColorModulator;

    #ifdef GLINT
    color.a = max(color.a, GlintAlpha);
    #endif

    #ifdef OIT_ALPHA_ONLY
    executeAlphaOnlyPhase(gl_FragCoord.z, color.a);
    #else
    fragColor = calculateFinalColor(color);
    #endif
}
