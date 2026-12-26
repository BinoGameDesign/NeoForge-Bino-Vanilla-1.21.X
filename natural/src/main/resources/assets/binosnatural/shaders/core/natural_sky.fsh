#version 150
// Natural+ (26/12): ceu de anime. De tras para a frente: degrade, sol, riscos altos, nuvens por cima da cabeca, nuvens
// do horizonte e, abaixo do horizonte, mar e campos pintados. Sai com alfa pre-multiplicado: de noite o degrade some e
// aparecem as estrelas e a lua do jogo.
uniform sampler2D CumulusTex;   // cinza = luz, alfa = nuvem
uniform sampler2D CloudTex;
uniform sampler2D SceneDepth;   // so com shaderpack
uniform mat4 InvProj;
uniform mat4 InvView;
uniform vec2 CamMod;      // posicao da camera, repetindo a cada 65536 blocos
uniform float Height;     // altura da camera acima do mar
uniform float SeamDist;   // onde o terreno do jogo some na neblina
uniform vec3 SunDir;
uniform vec3 Haze;        // cor do horizonte = cor da neblina do jogo
uniform vec3 Shift;       // quanto as nuvens ja andaram (xy: por cima; z: horizonte)
uniform float Day;
uniform float Dusk;
uniform float Fade;
uniform float Land;       // desenhar mar e campos
uniform float UseDepth;
in vec2 uv;
out vec4 fragColor;

float hash(ivec2 c) {
    uint n = uint(c.x) * 374761393u + uint(c.y) * 668265263u;
    n = (n ^ (n >> 13u)) * 1274126177u;
    return float((n ^ (n >> 16u)) & 65535u) / 65535.0;
}

// ruido que repete a cada "cells" celulas
float noise(vec2 p, int cells) {
    ivec2 i = ivec2(floor(p));
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    ivec2 a = i & (cells - 1), b = (i + 1) & (cells - 1);
    return mix(mix(hash(a), hash(ivec2(b.x, a.y)), f.x), mix(hash(ivec2(a.x, b.y)), hash(b), f.x), f.y);
}

// soma de ruidos; os detalhes menores que um pixel (px, em blocos) saem para nao cintilar longe
float fbm(vec2 p, int cells, float px) {
    float s = 0.0, w = 0.5;
    float f = float(cells) / 65536.0;
    for (int i = 0; i < 5; i++) {
        s += w * mix(noise(p * f, cells), 0.5, smoothstep(0.35, 1.0, px * f));
        f *= 2.0; cells *= 2; w *= 0.5;
    }
    return s / 0.96875;
}

vec3 cloudColor(float g, float warm, float glow) {
    vec3 day = mix(vec3(0.56, 0.70, 0.93), vec3(1.0), g);
    vec3 dusk = mix(vec3(0.50, 0.40, 0.63), vec3(1.0, 0.82, 0.66), g);
    vec3 night = mix(vec3(0.05, 0.07, 0.14), vec3(0.15, 0.19, 0.33), g);
    return mix(night, mix(day, dusk, warm) + glow * vec3(0.16, 0.13, 0.06), Day);
}

void over(inout vec4 dst, vec3 c, float a) {
    dst = vec4(mix(dst.rgb, c, a), mix(dst.a, 1.0, a));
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
        mask *= Day * smoothstep(0.45, 1.0, open / 9.0);
        if (mask <= 0.0) discard;
    }
    vec4 v = InvProj * vec4(uv * 2.0 - 1.0, 1.0, 1.0);
    vec3 dir = normalize((InvView * vec4(v.xyz / v.w, 0.0)).xyz);
    float up = max(dir.y, 0.0);
    float mu = max(dot(dir, SunDir), 0.0);
    float warm = Dusk * (0.45 + 0.55 * mu * mu);

    // degrade
    vec3 zenith = mix(vec3(0.05, 0.22, 0.66), vec3(0.15, 0.19, 0.46), warm);
    vec3 middle = mix(vec3(0.10, 0.46, 0.89), vec3(0.50, 0.36, 0.62), warm);
    vec3 low = mix(vec3(0.38, 0.74, 0.97), vec3(0.98, 0.60, 0.44), warm);
    vec3 sky = mix(Haze, low, smoothstep(0.0, 0.12, up));
    sky = mix(sky, middle, smoothstep(0.08, 0.42, up));
    sky = mix(sky, zenith, smoothstep(0.35, 0.95, up));
    // sol redondo com brilho em volta
    float sunUp = smoothstep(-0.12, 0.0, SunDir.y);
    sky += sunUp * (pow(mu, 350.0) * 0.45 + pow(mu, 28.0) * 0.18) * mix(vec3(1.0, 0.95, 0.80), vec3(1.0, 0.62, 0.34), Dusk);
    float disc = smoothstep(0.99885, 0.99905, mu) * sunUp;
    sky = mix(sky, mix(vec3(1.0, 0.99, 0.92), vec3(1.0, 0.90, 0.66), Dusk), disc);
    vec4 c = vec4(sky * Day, Day);

    float glow = pow(mu, 8.0);
    // nuvens por cima da cabeca: um teto plano, entao elas abrem em leque
    vec2 p = dir.xz / (up + 0.12);
    vec4 streak = texture(CloudTex, vec2(p.x * 0.09 + p.y * 0.05, p.y * 0.42 - p.x * 0.23) + Shift.xy * 0.5);
    vec4 cloud = texture(CloudTex, p * 0.4 + Shift.xy);
    float ceiling = smoothstep(0.10, 0.26, dir.y);
    over(c, cloudColor(0.9, warm, glow), streak.a * 0.32 * ceiling);
    over(c, cloudColor(cloud.r, warm, glow), cloud.a * ceiling);

    // nuvens grandes do horizonte
    float e = asin(clamp(dir.y, -1.0, 1.0)) / radians(33.75);
    if (e > 0.0 && e < 1.0) {
        vec4 k = textureLod(CumulusTex, vec2(atan(dir.z, dir.x) / 6.2831853 + Shift.z, 1.0 - e), 0.0);
        vec3 kc = mix(cloudColor(k.r, warm, glow), Haze, 0.60 * exp(-e * 9.0) * Day);
        over(c, kc, k.a);
    }

    // abaixo do horizonte: mar e campos no nivel do mar, parados no mundo (a vista muda conforme o jogador anda)
    if (dir.y < 0.0) {
        float dist = Height / max(-dir.y, 1e-5);
        vec3 ground = Haze;
        if (Land > 0.5) {
            float px = dist * dist / Height * 0.0012;   // tamanho de um pixel no chao
            vec2 w = CamMod + dir.xz * min(dist, 60000.0);
            float n = fbm(w, 64, px);
            float edge = 0.006 + 0.03 * smoothstep(50.0, 1500.0, px);
            float land = smoothstep(0.52 - edge, 0.52 + edge, n);
            float shore = 1.0 - smoothstep(0.0, edge * 2.0, abs(n - 0.52));
            float tree = smoothstep(0.50, 0.56, fbm(w + 9000.0, 256, px));
            float glint = smoothstep(0.62, 0.72, fbm(vec2(w.x, w.y * 2.0), 1024, px));
            vec3 sea = mix(vec3(0.09, 0.40, 0.76), vec3(0.24, 0.58, 0.91), smoothstep(400.0, 12000.0, dist)) + glint * 0.10;
            vec3 field = mix(vec3(0.42, 0.70, 0.36), vec3(0.15, 0.42, 0.28), tree);
            field = mix(field, vec3(0.34, 0.62, 0.74), 0.75 * (1.0 - exp(-dist / 7000.0)));
            ground = mix(sea, field, land);
            ground = mix(ground, vec3(0.84, 0.94, 0.90), shore * 0.55 * (1.0 - smoothstep(20.0, 900.0, px)));
            ground = mix(ground, ground * vec3(1.05, 0.74, 0.72) + vec3(0.16, 0.05, 0.02), Dusk);
            float seam = exp(-max(dist - SeamDist, 0.0) / (SeamDist * 0.7));   // comeca na neblina do terreno do jogo
            ground = mix(ground, Haze, max(seam, 0.30 * (1.0 - exp(-dist / 16000.0))));
        }
        c = vec4(ground * Day, Day);
    }
    fragColor = c * mask;
}
