// AstralSMP: the dark screen edges are a title in a colour that no other text uses. Its blue says how dark they
// are, from 16 to 116 (see VoidFx.java). With one less green they are a rainbow instead, which adds 2
float edgeDarkness() {
    ivec3 c = ivec3(round(Color.rgb * 255.0));
    if (c.r != 7 || c.g < 2 || c.g > 3 || c.b < 16 || c.b > 116) return -1.0;
    return float(c.b - 16) / 100.0 + (c.g == 2 ? 2.0 : 0.0);
}
