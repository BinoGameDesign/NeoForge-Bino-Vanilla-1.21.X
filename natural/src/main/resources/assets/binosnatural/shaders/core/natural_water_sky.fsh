#version 150
#moj_import <binosnatural:sky_mirror.glsl>
// Natural+ (26/12): o ceu de anime refletido na agua do jogo (e do shaderpack). Tela inteira: acha a agua pela profundidade
// (algo transparente, virado para cima, na altura da superficie da agua dentro do bloco: 8/9).
uniform sampler2D SceneDepth;   // com a agua
uniform sampler2D SolidDepth;   // sem a agua
uniform mat4 InvProj;
uniform mat4 InvView;
uniform vec3 Cam;       // x e z repetem a cada 64 blocos, y a cada 1
uniform float Time;     // repete a cada 200 pi
uniform float Open;     // 0 = camera longe do ceu (caverna)
uniform vec2 FogRange;
in vec2 uv;
out vec4 fragColor;

vec3 viewAt(vec2 s, float z) {
    vec4 h = InvProj * vec4(vec3(s, z) * 2.0 - 1.0, 1.0);
    return h.xyz / h.w;
}

// k inteiro: a onda fecha certinho nos 64 blocos
vec2 ripple(vec2 p, vec2 k, float speed) { return normalize(k) * cos(dot(p, k) * 6.2831853 / 64.0 + Time * speed); }

// arvore, casa ou morro no caminho do reflexo: ali fica a agua como estava
bool blocked(vec3 q, vec3 way, float len) {
    for (int i = 0; i < 24; i++) {
        q += way * len;
        vec4 h = MirrorProj * vec4(q.x, -q.y, q.z, 1.0);
        if (h.w <= 0.0) return false;
        vec3 s = h.xyz / h.w * 0.5 + 0.5;
        if (any(lessThan(s.xy, vec2(0.0))) || any(greaterThan(s.xy, vec2(1.0)))) return false;
        float there = texture(SolidDepth, s.xy).r;
        float behind = h.w + viewAt(s.xy, there).z;   // quanto o raio passou para tras do que esta na tela
        if (there < 0.9999999 && behind > 0.0 && behind < len * 1.5 + 0.5) return true;
        len *= 1.28;
    }
    return false;
}

void main() {
    float z = texture(SceneDepth, uv).r;
    vec3 rel = (InvView * vec4(viewAt(uv, z), 1.0)).xyz;   // 1.0: com shaderpack, o balanco do andar vem nesta matriz
    vec3 face = cross(dFdx(rel), dFdy(rel));   // antes de qualquer discard
    if (z >= 0.9999999 || rel.y >= 0.0 || texture(SolidDepth, uv).r <= z) discard;
    float dist = length(rel);
    // para baixo cabe a onda do shaderpack (o Complementary desce a agua ate 0,075: a folga curta fazia listas escuras);
    // para cima nao: vidro e gelo ficam em 1,0
    float off = fract(Cam.y + rel.y) - 8.0 / 9.0;
    float water = 1.0 - (off < 0.0 ? smoothstep(0.12, 0.18, -off) : smoothstep(0.05, 0.09, off));
    water *= mix(smoothstep(0.80, 0.95, abs(face.y) / max(length(face), 1e-9)), 1.0, smoothstep(40.0, 80.0, dist));   // longe a conta da face treme
    water *= 1.0 - smoothstep(FogRange.x, FogRange.y, dist);
    if (water <= 0.0) discard;

    vec2 p = Cam.xz + rel.xz;
    vec2 slope = 0.012 * ripple(p, vec2(23.0, 11.0), 1.1) + 0.010 * ripple(p, vec2(-17.0, 31.0), 1.4)
               + 0.008 * ripple(p, vec2(47.0, -29.0), 1.9) + 0.006 * ripple(p, vec2(-61.0, -43.0), 2.3);
    vec3 n = normalize(vec3(slope.x, 1.0, slope.y) * vec3(1.0 / (1.0 + dist * 0.03), 1.0, 1.0 / (1.0 + dist * 0.03)));
    vec3 dir = rel / dist, r = reflect(dir, n);
    r.y = abs(r.y);

    // 4 raios com desvios pequenos: a borda entre a margem e o ceu sai gradual, sem degraus
    float grain = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715))));
    vec2 ahead = normalize(rel.xz + 1e-5);
    float open = 0.0;
    for (int k = 0; k < 4; k++) {
        vec2 tilt = ahead * (((float(k) + grain) / 4.0 - 0.5) * 0.008);
        vec3 way = reflect(dir, normalize(n + vec3(tilt.x, 0.0, tilt.y)));
        way.y = abs(way.y);
        if (!blocked(rel, way, 0.35 + 0.3 * fract(grain + float(k) * 0.618))) open += 0.25;
    }
    if (open <= 0.0) discard;
    float fresnel = 0.16 + 0.84 * pow(1.0 - max(dot(-dir, n), 0.0), 4.0);
    fragColor = skyMirror(r) * (0.9 * fresnel * water * open * Open);
}
