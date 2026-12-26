#version 150
#moj_import <binosnatural:anime_sky.glsl>
// Natural+ (26/12): ceu de anime. De tras para a frente: degrade, estrelas, sol e lua e nuvens do
// horizonte (as do alto vem depois, em natural_sky_cloud). As cores de cada horario vem do AnimeSky (tabela LOOKS), ja misturadas.
uniform sampler2D CumulusTex;   // cinza = luz, alfa = nuvem
uniform mat4 InvProj;
uniform mat4 InvView;
uniform vec3 Zenith;      // degrade: alto, meio, baixo
uniform vec3 Middle;
uniform vec3 Low;
uniform vec2 FogRange;     // com shaderpack: a nevoa do terreno, em blocos
uniform float FogOn;
uniform float Shade;      // com shaderpack: quanto o mundo escurece com o sol tampado
uniform float Turn;       // quanto as nuvens do horizonte ja andaram
uniform float Stars;
uniform float MoonPhase;  // 0 = cheia, 0.5 = nova
uniform float Time;       // repete a cada 200 pi
in vec2 uv;
out vec4 fragColor;

float cloudy3(vec3 p) { return puffNoise(p) * 0.5 + puffNoise(p * 2.1 + 7.0) * 0.27 + puffNoise(p * 4.3 + 19.0) * 0.15 + puffNoise(p * 8.9 + 41.0) * 0.08; }

vec3 cubeDir(vec2 f, int side) {
    float s = (side & 1) == 0 ? 1.0 : -1.0;
    return normalize(side < 2 ? vec3(s, f) : side < 4 ? vec3(f.x, s, f.y) : vec3(f, s));
}

// uma camada de estrelas: no maximo uma por celula. A distancia e' medida no ceu (e nao na face do cubo), senao as
// estrelas esticam nos cantos. dim = brilho das mais fracas; flare = comprimento da cruz (0 = sem)
vec3 starLayer(vec3 d, vec2 face, int side, float cells, float chance, float size, float dim, float flare, vec3 right) {
    ivec2 c = ivec2(floor(face * cells));
    int s = side * 16 + int(cells) * 128;
    if (hash(c, s) > chance) return vec3(0.0);
    float room = flare > 0.0 ? 0.5 : 0.94;   // as pequenas usam a celula quase toda: sem cara de grade
    vec2 at = (vec2(c) + 0.5 + room * (vec2(hash(c, s + 1), hash(c, s + 2)) - 0.5)) / cells;
    vec3 off = d - cubeDir(at, side);
    float power = hash(c, s + 3);
    power = dim + (1.0 - dim) * power * power * power * power;   // muitas fracas, poucas fortes
    float r = length(off) / (size * (0.75 + 0.5 * power));
    float light = exp(-r * r);
    if (flare > 0.0) {
        float x = abs(dot(off, right)), y = sqrt(max(dot(off, off) - x * x, 0.0));
        float len = flare * power;
        light += 0.20 * exp(-r * 0.5) + 0.8 * (exp(-x / len - y / 0.0009) + exp(-y / len - x / 0.0009));
        light *= smoothstep(0.17, 0.08, length(off) * cells);   // some antes da borda da celula
    }
    float twinkle = 0.8 + 0.2 * sin(Time * (0.5 + floor(hash(c, s + 5) * 4.0) * 0.5) + hash(c, s + 6) * 6.2831853);
    float warm = hash(c, s + 7);
    vec3 tint = warm < 0.18 ? vec3(1.0, 0.80, 0.52) : warm < 0.45 ? vec3(1.0, 0.95, 0.86) : vec3(0.70, 0.83, 1.0);
    return tint * light * power * twinkle;
}

vec3 stars(vec3 d) {
    vec3 a = abs(d);   // seis faces de um cubo
    vec2 f; int side;
    if (a.x >= a.y && a.x >= a.z) { f = d.yz / a.x; side = d.x > 0.0 ? 0 : 1; }
    else if (a.y >= a.z) { f = d.xz / a.y; side = d.y > 0.0 ? 2 : 3; }
    else { f = d.xy / a.z; side = d.z > 0.0 ? 4 : 5; }
    vec3 right = normalize(dFdx(d) + vec3(1e-9, 0.0, 0.0));   // cruzes sempre retas na tela
    // via lactea: brilho difuso em nuvem, com falhas escuras no meio
    float band = dot(d, normalize(vec3(0.45, 0.35, 0.82))) + 0.22 * (puffNoise(d * 2.3 + 5.0) - 0.5);
    float n = cloudy3(d * 4.0 + 20.0);
    float core = exp(-band * band * 40.0), wide = exp(-band * band * 9.0);
    float dust = smoothstep(0.40, 0.62, cloudy3(d * 5.5 + 60.0)) * exp(-band * band * 90.0);
    float milk = (0.35 * wide + 0.9 * core) * smoothstep(0.28, 0.75, n) * (1.0 - 0.75 * dust);
    vec3 c = milk * mix(vec3(0.10, 0.22, 0.46), vec3(0.34, 0.28, 0.52), smoothstep(0.42, 0.66, puffNoise(d * 3.1 + 33.0)) * core);
    // grupos e vazios
    float crowd = smoothstep(0.38, 0.72, puffNoise(d * 3.4 + 11.0) * 0.6 + puffNoise(d * 8.0 + 3.0) * 0.4);
    // tamanhos perto de 1 pixel: menores que isso, a maioria sumia entre um pixel e outro
    c += starLayer(d, f, side, 95.0, 0.12 + 0.34 * crowd + 0.50 * milk, 0.0013, 0.22, 0.0, right) * 0.8;
    c += starLayer(d, f, side, 61.0, 0.10 + 0.32 * crowd, 0.0014, 0.30, 0.0, right);
    c += starLayer(d, f, side, 37.0, 0.12 + 0.36 * crowd, 0.0016, 0.38, 0.0, right);
    c += starLayer(d, f, side, 9.0, 0.14 + 0.30 * crowd, 0.0021, 0.50, 0.0038, right);
    c += starLayer(d, f, side, 3.0, 0.24, 0.0028, 0.65, 0.011, right);
    return c;
}

// de dia, o papel da nebulosa da noite: veus claros, manchas mais fundas e um tom vizinho, com as cores do horario
vec3 veils(vec3 c, vec3 dir) {
    float a = Turn * 6.2831853;   // anda junto com as nuvens do horizonte
    vec3 d = vec3(dir.x * cos(a) - dir.z * sin(a), dir.y * 1.4, dir.x * sin(a) + dir.z * cos(a));
    vec3 bend = vec3(puffNoise(d * 1.7 + 50.0), puffNoise(d * 1.7 + 70.0), puffNoise(d * 1.7 + 90.0)) - 0.5;
    vec3 p = d + bend * 0.7;
    float band = dot(dir, normalize(vec3(0.55, 0.30, -0.78))) + bend.x * 0.5;
    band = 0.45 + 0.55 * exp(-band * band * 6.0);   // uma faixa mais forte atravessa o ceu
    float light = smoothstep(0.40, 0.74, cloudy3(p * 2.2 + 20.0)) * (0.65 + 0.7 * (cloudy3(p * 6.5 + 40.0) - 0.25));
    float deep = smoothstep(0.46, 0.74, cloudy3(p * 1.6 + 110.0));
    float tint = smoothstep(0.44, 0.72, cloudy3(p * 1.9 + 140.0));
    // bem leve: quase nao se percebe (pedido do Bino)
    c = mix(c, Zenith * 0.86, deep * 0.10);
    c = mix(c, Middle + vec3(0.16, -0.02, 0.08), tint * band * 0.11);
    return mix(c, mix(Low, Haze, 0.45), light * band * 0.12);
}

// sol e lua redondos em qualquer canto da tela (a perspectiva estica o que esta longe do meio). center = 1 sol, -1 lua
vec2 disc(vec3 turn, float center) {
    vec3 look = -InvView[2].xyz;
    vec3 f = vec3(dot(look, SunDir), dot(look, vec3(-SunDir.y, SunDir.x, 0.0)), look.z);
    vec2 toMiddle = f.yz / max(length(f.yz), 1e-4);
    return turn.yz + toMiddle * dot(turn.yz, toMiddle) * (1.0 / clamp(f.x * center, 0.35, 1.0) - 1.0);
}

void main() {
    vec4 v = InvProj * vec4(uv * 2.0 - 1.0, 1.0, 1.0);
    vec3 dir = normalize((InvView * vec4(v.xyz / v.w, 0.0)).xyz);
    float mask = skyMask(uv);
    // com shaderpack, o terreno: some na mesma cor do horizonte (senao fica uma faixa entre ele e o ceu) e escurece com o sol tampado
    vec4 ground = vec4(0.0);
    if (UseDepth > 0.5 && mask < 1.0) {
        // o mais perto em volta: na beirada de um bloco, o proprio pixel pode ser ceu, e a distancia infinita virava um contorno de nevoa
        vec2 px = 1.0 / vec2(textureSize(SceneDepth, 0));
        float z = 1.0;
        for (int i = -1; i <= 1; i++)
            for (int j = -1; j <= 1; j++)
                z = min(z, texture(SceneDepth, uv + vec2(i, j) * px).r);
        if (texture(SceneDepth, uv).r < 0.9999999) z = texture(SceneDepth, uv).r;
        vec4 w = InvProj * vec4(vec3(uv, z) * 2.0 - 1.0, 1.0);
        vec3 rel = (InvView * vec4(w.xyz / w.w, 1.0)).xyz;
        float fog = smoothstep(FogRange.x, FogRange.y, max(length(rel.xz), abs(rel.y))) * FogOn * Fade;
        ground = vec4(Haze * fog, fog + (1.0 - fog) * Shade);
    }
    if (mask <= 0.0) {
        if (ground.a <= 0.0) discard;
        fragColor = ground;
        return;
    }
    float up = max(dir.y, 0.0);
    float mu = max(dot(dir, SunDir), 0.0);
    float sunUp = smoothstep(-0.12, 0.0, SunDir.y);
    float low = sunLow();

    // degrade; com o sol baixo, o lado oposto ao sol e' menos quente
    float away = low * (0.5 - 0.5 * dot(normalize(dir.xz + 1e-5), vec2(SunDir.x < 0.0 ? -1.0 : 1.0, 0.0)));
    vec3 c = mix(Haze, mix(Low, Middle, away * 0.6), smoothstep(0.0, 0.14, up));
    c = mix(c, Middle, smoothstep(0.08, 0.48, up));
    c = mix(c, Zenith, smoothstep(0.35, 0.95, up));

    if (Stars < 1.0) c = mix(c, veils(c, dir), (1.0 - Stars) * smoothstep(0.02, 0.25, up));

    // o ceu gira com o sol: x = direcao do sol, y = para onde ele anda, z = eixo
    vec3 turn = vec3(dot(dir, SunDir), dot(dir, vec3(-SunDir.y, SunDir.x, 0.0)), dir.z);
    float moonUp = smoothstep(-0.12, 0.02, -SunDir.y);
    vec2 q = disc(turn, -1.0) / 0.045;
    float moon = turn.x < 0.0 ? 1.0 - smoothstep(0.95, 1.0, length(q)) : 0.0;
    float full = 0.5 + 0.5 * cos(MoonPhase * 6.2831853);
    if (Stars > 0.0) {   // perto do horizonte e em volta da lua cheia, menos estrelas
        float wash = 0.60 * full * moonUp * exp((-turn.x - 1.0) * 14.0);
        c += stars(turn) * Stars * smoothstep(0.0, 0.20, up) * (1.0 - wash) * (1.0 - moon * moonUp);
    }

    float seen = 1.0 - smoothstep(0.45, 0.95, SunCover);   // atras da nuvem o disco nao aparece pelas partes finas
    // sol redondo com brilho em volta
    vec3 sunColor = mix(vec3(1.0, 0.99, 0.92), vec3(1.0, 0.88, 0.56), low);
    c += sunHalo() * (pow(mu, 350.0) * 0.45 + pow(mu, 28.0) * 0.18) * (1.0 - 0.85 * SunCover);
    if (turn.x > 0.0) c = mix(c, sunColor, (1.0 - smoothstep(0.0455, 0.0480, length(disc(turn, 1.0)))) * sunUp * seen);
    // lua com as fases do jogo
    if (moonUp > 0.0) {
        c += vec3(0.30, 0.50, 0.80) * pow(max(-turn.x, 0.0), 120.0) * (0.10 + 0.40 * full) * moonUp * (1.0 - 0.85 * SunCover);
        float bulge = sqrt(max(1.0 - dot(q, q), 0.0));
        float lit = smoothstep(-0.04, 0.10, q.x * sin(MoonPhase * 6.2831853) + bulge * cos(MoonPhase * 6.2831853));
        c = mix(c, mix(c * 0.85, vec3(1.0, 0.98, 0.88), lit), moon * moonUp * seen);
    }

    // nuvens grandes do horizonte
    float e = asin(clamp(dir.y, -1.0, 1.0)) / radians(33.75);
    if (e > 0.0 && e < 1.0) {
        vec2 at = vec2(atan(dir.z, dir.x) / 6.2831853 + Turn, 1.0 - e);
        // os tufos incham e rolam devagar; a luz se mexe um pouco diferente do contorno, e isso da volume
        vec3 q = vec3(cos(at.x * 6.2831853), e * 0.6, sin(at.x * 6.2831853)) * 13.0 + 100.0;
        vec2 push = vec2(puffNoise(q - vec3(0.0, CloudTime * 0.07, 0.0)), puffNoise(q + vec3(50.0, CloudTime * 0.06, 0.0))) - 0.5;
        vec2 roll = vec2(puffNoise(q * 1.9 + vec3(0.0, CloudTime * 0.10, 0.0)), puffNoise(q * 1.9 - vec3(70.0, CloudTime * 0.09, 0.0))) - 0.5;
        const vec2 SIZE = vec2(1.0 / 6.2831853, 1.0 / 0.589);   // radianos -> textura
        vec2 edge = at + push * 0.014 * SIZE;
        edge.y = clamp(edge.y, 0.001, 0.999);
        vec4 k = textureLod(CumulusTex, edge, 0.0);
        k.r = textureLod(CumulusTex, vec2(edge.x, min(edge.y, 0.995)) + roll * 0.007 * SIZE, 0.0).r;
        c = mix(c, cloudColor(k.r, dir), k.a);
    }
    c = mix(c, Haze, skyHaze(dir.y));
    c += (hash(ivec2(gl_FragCoord.xy), 3) - 0.5) / 255.0;   // tira as faixas do degrade
    fragColor = vec4(c * mask, mask) + ground * (1.0 - mask);
}
