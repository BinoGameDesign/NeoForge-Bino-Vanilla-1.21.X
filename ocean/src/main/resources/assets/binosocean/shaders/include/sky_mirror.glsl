// Ceu de anime refletido (AnimeSky.drawMirror): imagem do ceu com o mundo de ponta-cabeca.
uniform sampler2D SkyMirror;
uniform mat4 MirrorProj;   // direcao refletida -> lugar na imagem
uniform float MirrorOn;

// cor ja multiplicada pelo alfa
vec4 skyMirror(vec3 r) {
    vec4 h = MirrorProj * vec4(r, 0.0);
    if (h.w <= 0.0) return vec4(0.0);
    return texture(SkyMirror, clamp(h.xy / h.w * 0.5 + 0.5, 0.002, 0.998));
}
