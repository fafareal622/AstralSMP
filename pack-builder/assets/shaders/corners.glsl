void astralBall() {
    ivec4 mark = ivec4(round(texelFetch(Sampler0, ivec2(UV0 * vec2(textureSize(Sampler0, 0))), 0) * 255.0));
    bool ball = mark.a == 0 && mark.r == 137 && mark.g == 42 && mark.b >= 200 && mark.b < 204;
    int corner = mark.b - 200;
    ballView = (ModelViewMat * vec4(Position, 1.0)).xyz;
    ballAt = vec2(corner % 2, corner / 2) * 2.0 - 1.0;
    ballCorner = ballView;
    ballCornerAt = vec3(ballAt, ball ? 1.0 : 0.0);
    ballEye = vec3(0.0);
    if (ball) {
        vec4 eye = inverse(ProjMat) * vec4(0.0, 0.0, 1.0, 0.0); // not quite 0 while the view bobs
        ballEye = eye.xyz / eye.w;
    }
    // The bubble around the God armour (Bubble.java): the inside of a box, where every corner knows where the middle is.
    // Its tint says when it began to open or close
    if (mark.a == 0 && mark.r == 137 && mark.g == 43 && mark.b >= 200 && mark.b < 208) {
        corner = mark.b - 200;
        vec3 side = vec3(corner % 2, corner / 2 % 2, corner / 4) * 2.0 - 1.0;
        ivec3 tint = ivec3(round(Color.rgb * 255.0)) / 4;
        ballCorner = (ModelViewMat * vec4(Position - 11.0 * side, 1.0)).xyz;
        ballAt = vec2(0.0);
        ballCornerAt = vec3(float(tint.r % 8 * 4096 + tint.g * 64 + tint.b), tint.r >= 8 ? 1.0 : 0.0, 2.0);
        vec4 eye = inverse(ProjMat) * vec4(0.0, 0.0, 1.0, 0.0);
        ballEye = eye.xyz / eye.w;
    }
}
