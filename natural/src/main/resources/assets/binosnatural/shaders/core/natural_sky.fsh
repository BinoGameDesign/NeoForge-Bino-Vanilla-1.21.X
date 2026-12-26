#version 150
// Natural+ (26/12): ceu de anime. De tras para a frente: degrade, estrelas, sol e lua, nuvens por cima da cabeca e nuvens
// do horizonte. As cores de cada horario vem do AnimeSky (tabela LOOKS), ja misturadas.
uniform sampler2D CumulusTex;   // cinza = luz, alfa = nuvem
uniform sampler2D CloudTex;
uniform sampler2D SceneDepth;   // so com shaderpack
uniform mat4 InvProj;
uniform mat4 InvView;
uniform vec3 SunDir;
uniform vec3 Zenith;      // degrade: alto, meio, baixo
uniform vec3 Middle;
uniform vec3 Low;
uniform vec3 Haze;        // cor do horizonte = cor da neblina do jogo
uniform vec3 CloudDark;   // sombra, corpo e borda iluminada das nuvens
uniform vec3 CloudMid;
uniform vec3 CloudLight;
uniform vec3 Shift;       // quanto as nuvens ja andaram (xy: por cima; z: horizonte)
uniform float Stars;
uniform float MoonPhase;  // 0 = cheia, 0.5 = nova
uniform float Time;       // repete a cada 200 pi
uniform float Fade;
uniform float UseDepth;
in vec2 uv;
out vec4 fragColor;

float hash(ivec2 c, int salt) {
    uint n = uint(c.x) * 374761393u + uint(c.y) * 668265263u + uint(salt) * 2246822519u;
    n = (n ^ (n >> 13u)) * 1274126177u;
    n = (n ^ (n >> 16u)) * 2654435769u;
    return float(n >> 16u) / 65535.0;
}

// uma camada de estrelas: no maximo uma por celula. size em radianos; cross = comprimento do brilho em cruz (0 = sem)
vec3 starLayer(vec2 face, int side, float cells, float chance, float size, float cross, float gold) {
    vec2 p = face * cells;
    ivec2 c = ivec2(floor(p));
    int s = side * 16 + int(cells) * 128;
    if (hash(c, s) > chance) return vec3(0.0);
    vec2 d = (fract(p) - 0.25 - 0.5 * vec2(hash(c, s + 1), hash(c, s + 2))) / cells;
    float big = 0.8 + 0.7 * hash(c, s + 3) * hash(c, s + 4);
    float r = length(d) / (size * big);
    float light = exp(-r * r);
    if (cross > 0.0) {
        vec2 q = abs(d);
        float len = cross * big;
        light += 0.22 * exp(-r * 0.55);
        light += exp(-q.x / len - q.y / 0.0009) + exp(-q.y / len - q.x / 0.0009);
        light *= smoothstep(0.24, 0.12, max(abs(d.x), abs(d.y)) * cells);   // some antes da borda da celula
    }
    float twinkle = 0.75 + 0.25 * sin(Time * (0.5 + floor(hash(c, s + 5) * 4.0) * 0.5) + hash(c, s + 6) * 6.2831853);
    vec3 tint = hash(c, s + 7) < gold ? vec3(1.0, 0.88, 0.55) : mix(vec3(0.72, 0.86, 1.0), vec3(1.0), hash(c, s + 8));
    return tint * light * twinkle;
}

vec3 stars(vec3 d) {
    vec3 a = abs(d);   // seis faces de um cubo
    vec2 f; int side;
    if (a.x >= a.y && a.x >= a.z) { f = d.yz / a.x; side = d.x > 0.0 ? 0 : 1; }
    else if (a.y >= a.z) { f = d.xz / a.y; side = d.y > 0.0 ? 2 : 3; }
    else { f = d.xy / a.z; side = d.z > 0.0 ? 4 : 5; }
    float band = dot(d, normalize(vec3(0.45, 0.35, 0.82)));   // faixa mais cheia, como uma via lactea
    band = exp(-band * band * 9.0);
    return vec3(0.05, 0.11, 0.24) * band
            + starLayer(f, side, 110.0, 0.10 + 0.40 * band, 0.0012, 0.0, 0.25) * 0.75
            + starLayer(f, side, 46.0, 0.14 + 0.30 * band, 0.0017, 0.0, 0.35)
            + starLayer(f, side, 11.0, 0.22, 0.0022, 0.004, 0.6)
            + starLayer(f, side, 4.0, 0.12, 0.0030, 0.011, 0.3);
}

vec3 cloudColor(float g, vec3 glow) {
    return mix(mix(CloudDark, CloudMid, smoothstep(0.05, 0.60, g)), CloudLight, smoothstep(0.55, 0.95, g)) + glow * (0.3 + 0.7 * g);
}

void main() {
    float mask = Fade;
    if (UseDepth > 0.5) {
        // com shaderpack: so onde nao ha nada na frente, com a borda macia
        vec2 px = 1.0 / vec2(textureSize(SceneDepth, 0));
        float open = 0.0;
        for (int i = -1; i <= 1; i++)
            for (int j = -1; j <= 1; j++)
                open += step(0.9999999, texture(SceneDepth, uv + vec2(i, j) * px).r);
        mask *= smoothstep(0.45, 1.0, open / 9.0);
    }
    vec4 v = InvProj * vec4(uv * 2.0 - 1.0, 1.0, 1.0);
    vec3 dir = normalize((InvView * vec4(v.xyz / v.w, 0.0)).xyz);
    // com shaderpack a neblina do terreno tem a cor dele: o ceu novo entra aos poucos acima do horizonte
    if (UseDepth > 0.5) mask *= smoothstep(-0.01, 0.06, dir.y);
    if (mask <= 0.0) discard;
    float up = max(dir.y, 0.0);
    float mu = max(dot(dir, SunDir), 0.0);
    float sunUp = smoothstep(-0.12, 0.0, SunDir.y);
    float sunLow = exp(-SunDir.y * SunDir.y * 14.0);

    // degrade; com o sol baixo, o lado oposto ao sol e' menos quente
    float away = sunLow * (0.5 - 0.5 * dot(normalize(dir.xz + 1e-5), vec2(SunDir.x < 0.0 ? -1.0 : 1.0, 0.0)));
    vec3 c = mix(Haze, mix(Low, Middle, away * 0.6), smoothstep(0.0, 0.14, up));
    c = mix(c, Middle, smoothstep(0.08, 0.48, up));
    c = mix(c, Zenith, smoothstep(0.35, 0.95, up));

    // o ceu gira com o sol: x = direcao do sol, y = para onde ele anda, z = eixo
    vec3 turn = vec3(dot(dir, SunDir), dot(dir, vec3(-SunDir.y, SunDir.x, 0.0)), dir.z);
    float moonUp = smoothstep(-0.12, 0.02, -SunDir.y);
    vec2 q = turn.yz / 0.045;
    float moon = turn.x < 0.0 ? 1.0 - smoothstep(0.95, 1.0, length(q)) : 0.0;
    if (Stars > 0.0) c += stars(turn) * Stars * smoothstep(0.02, 0.25, up) * (1.0 - moon * moonUp);

    // sol redondo com brilho em volta
    vec3 sunColor = mix(vec3(1.0, 0.99, 0.92), vec3(1.0, 0.88, 0.56), sunLow);
    vec3 halo = mix(vec3(0.75, 0.85, 0.90), vec3(1.0, 0.56, 0.26), sunLow) * sunUp;
    c += halo * (pow(mu, 350.0) * 0.45 + pow(mu, 28.0) * 0.18);
    c = mix(c, sunColor, smoothstep(0.99885, 0.99905, mu) * sunUp);
    // lua com as fases do jogo
    if (moonUp > 0.0) {
        float full = 0.5 + 0.5 * cos(MoonPhase * 6.2831853);
        c += vec3(0.30, 0.50, 0.80) * pow(max(-turn.x, 0.0), 120.0) * (0.10 + 0.40 * full) * moonUp;
        float bulge = sqrt(max(1.0 - dot(q, q), 0.0));
        float lit = smoothstep(-0.04, 0.10, q.x * sin(MoonPhase * 6.2831853) + bulge * cos(MoonPhase * 6.2831853));
        c = mix(c, mix(c * 0.85, vec3(1.0, 0.98, 0.88), lit), moon * moonUp);
    }

    // nuvens por cima da cabeca: um teto plano, entao elas abrem em leque
    vec3 glow = halo * pow(mu, 8.0) * 0.16;
    vec4 cloud = texture(CloudTex, dir.xz / (up + 0.12) * 0.4 + Shift.xy);
    c = mix(c, cloudColor(cloud.r, glow), cloud.a * smoothstep(0.10, 0.26, dir.y));
    // nuvens grandes do horizonte
    float e = asin(clamp(dir.y, -1.0, 1.0)) / radians(33.75);
    if (e > 0.0 && e < 1.0) {
        vec4 k = textureLod(CumulusTex, vec2(atan(dir.z, dir.x) / 6.2831853 + Shift.z, 1.0 - e), 0.0);
        c = mix(c, mix(cloudColor(k.r, glow), Haze, 0.70 * exp(-e * 9.0)), k.a);
    }
    fragColor = vec4(c * mask, mask);
}
