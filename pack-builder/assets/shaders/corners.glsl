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
}
