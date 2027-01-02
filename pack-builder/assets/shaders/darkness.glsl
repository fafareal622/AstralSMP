// AstralSMP: the dark screen edges are a title in a colour that no other text uses. Its blue says how dark they
// are, from 16 to 116 (see VoidFx.java)
float edgeDarkness() {
    ivec3 c = ivec3(round(Color.rgb * 255.0));
    return c.r == 7 && c.g == 3 && c.b >= 16 && c.b <= 116 ? float(c.b - 16) / 100.0 : -1.0;
}
