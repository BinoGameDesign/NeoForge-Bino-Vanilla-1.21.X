#version 150

// Efeitos de filme do Cinema+ (30/11), nesta ordem:
//  1) desfoque de movimento (pela camera: onde cada ponto estava no quadro anterior)
//  2) aberracao cromatica (as cores se separam um pouco nas bordas)
//  3) reflexo de lente do sol (brilho + "fantasmas" na linha sol -> centro), so com o sol visivel
//  4) exposicao automatica, cor (tinta, saturacao, contraste, levantar pretos)
//  5) vinheta e granulacao de filme
// (30/11) + distorcao de calor (antes de tudo: muda de onde a imagem e' lida) e halos nas luzes no escuro (depois do
// reflexo do sol, antes da exposicao)
uniform sampler2D ColorTex;
uniform sampler2D DepthTex;
uniform mat4 InvProj;
uniform mat4 InvRot;
uniform mat4 PrevViewProj;
uniform vec2 ScreenSize;
uniform float Time;
uniform float MotionBlur;
uniform float Exposure;
uniform vec3 Tint;
uniform vec3 Grade;      // saturacao, contraste, levantar pretos
uniform float Grain;
uniform float Vignette;
uniform float Chromatic; // pixels na borda
uniform vec3 Sun;        // x, y (0..1 na tela), forca
uniform float Scotopic;  // acostumado ao escuro (cores somem, leve azul)
uniform sampler2D HaloTex; // a imagem reduzida (256x144) para os halos
uniform float Halo;
uniform vec4 Heat0; uniform vec4 Heat1; uniform vec4 Heat2; uniform vec4 Heat3;   // x, y (tela), tamanho, forca
uniform vec4 Heat4; uniform vec4 Heat5; uniform vec4 Heat6; uniform vec4 Heat7;
uniform vec4 HeatZ0; uniform vec4 HeatZ1;   // distancia de cada fonte (profundidade da camera)
uniform float DesertHaze;

in vec2 uv;
out vec4 fragColor;

float hash(vec2 p) { return fract(sin(dot(p, vec2(12.9898, 78.233))) * 43758.5453); }

vec3 sampleCA(vec2 p) {
    if (Chromatic <= 0.01) return texture(ColorTex, p).rgb;
    vec2 d = (p - 0.5);
    vec2 off = d * length(d) * 2.0 * Chromatic / ScreenSize;
    return vec3(texture(ColorTex, p + off).r, texture(ColorTex, p).g, texture(ColorTex, p - off).b);
}

// distancia (ao longo da visao) do que esta neste pixel
float viewDepth(vec2 q) {
    float d = texture(DepthTex, q).r;
    vec4 v = InvProj * vec4(q * 2.0 - 1.0, d * 2.0 - 1.0, 1.0);
    return d >= 1.0 ? 10000.0 : -v.z / v.w;
}

// ar quente subindo: ondas que sobem, um pouco tortas
vec2 shimmer(vec2 q, float scale, float speed) {
    float a = sin(q.y * 140.0 * scale - Time * 7.0 * speed + sin(q.x * 70.0 * scale + Time * 1.3) * 1.6);
    float b = cos(q.x * 95.0 * scale + q.y * 40.0 * scale - Time * 5.0 * speed);
    return vec2(a * 0.75 + b * 0.25, b * 0.6 - a * 0.2);
}

float heatMask(vec4 h, float hz, vec2 q, float aspect, float dist) {
    if (h.w <= 0.001) return 0.0;
    if (dist < hz - 0.6) return 0.0;               // na frente do calor: nao ondula
    vec2 d = (q - h.xy) / h.z;
    d.x *= aspect;
    float side = exp(-d.x * d.x * 1.6);            // coluna de ar quente
    float up = smoothstep(-0.6, 0.3, d.y) * (1.0 - smoothstep(0.8, 3.5, d.y));   // sobe e se desfaz
    return side * up * h.w;
}

void main() {
    vec2 p = uv;
    // ---- 0) distorcao de calor
    float aspect0 = ScreenSize.x / ScreenSize.y;
    float dist0 = viewDepth(p);
    float hm = heatMask(Heat0, HeatZ0.x, p, aspect0, dist0) + heatMask(Heat1, HeatZ0.y, p, aspect0, dist0)
             + heatMask(Heat2, HeatZ0.z, p, aspect0, dist0) + heatMask(Heat3, HeatZ0.w, p, aspect0, dist0)
             + heatMask(Heat4, HeatZ1.x, p, aspect0, dist0) + heatMask(Heat5, HeatZ1.y, p, aspect0, dist0)
             + heatMask(Heat6, HeatZ1.z, p, aspect0, dist0) + heatMask(Heat7, HeatZ1.w, p, aspect0, dist0);
    if (hm > 0.001) p += shimmer(p, 1.0, 1.0) * min(hm, 1.2) * 0.0035;
    if (DesertHaze > 0.001 && dist0 > 25.0) {
        // ao longe, perto do horizonte, o chao quente tremula (miragem); o ceu logo acima tambem um pouco
        float far = smoothstep(25.0, 90.0, min(dist0, 400.0));
        if (dist0 >= 10000.0) {   // ceu: so a faixa logo acima do horizonte
            vec4 vd = InvProj * vec4(p * 2.0 - 1.0, 1.0, 1.0);
            vec3 wd = normalize((InvRot * vec4(vd.xyz / vd.w, 0.0)).xyz);
            far = 0.5 * (1.0 - smoothstep(0.0, 0.06, wd.y));
        }
        p += shimmer(p, 2.2, 0.8) * vec2(1.0, 0.4) * far * DesertHaze * 0.0016;
    }
    p = clamp(p, vec2(0.0005), vec2(0.9995));
    // ---- 1) desfoque de movimento
    vec3 col;
    float depth = texture(DepthTex, p).r;
    vec2 vel = vec2(0.0);
    if (MotionBlur > 0.01) {
        vec4 v = InvProj * vec4(p * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0);
        vec3 view = v.xyz / v.w;
        vec4 world = InvRot * vec4(view, depth >= 1.0 ? 0.0 : 1.0);   // ceu: so a direcao
        vec4 prev = PrevViewProj * world;
        if (prev.w > 0.001) {
            vec2 puv = prev.xy / prev.w * 0.5 + 0.5;
            vel = (p - puv) * MotionBlur;
            float l = length(vel);
            if (l > 0.04) vel *= 0.04 / l;
        }
    }
    if (length(vel * ScreenSize) > 1.0) {
        col = vec3(0.0);
        for (int i = 0; i < 8; i++) {
            float t = float(i) / 7.0 - 0.5;
            col += sampleCA(p + vel * t);
        }
        col /= 8.0;
    } else {
        col = sampleCA(p);
    }

    // ---- 3) reflexo de lente do sol
    if (Sun.z > 0.01 && Sun.x > -0.5 && Sun.x < 1.5 && Sun.y > -0.5 && Sun.y < 1.5) {
        vec2 sp = Sun.xy;
        // o sol esta encoberto? (a profundidade onde ele esta nao e' ceu)
        float vis = 0.0;
        if (sp.x > 0.0 && sp.x < 1.0 && sp.y > 0.0 && sp.y < 1.0) {
            for (int i = 0; i < 5; i++) {
                vec2 o = vec2(float(i % 3) - 1.0, float(i / 3) - 0.5) * 0.006;
                vis += texture(DepthTex, sp + o).r >= 1.0 ? 0.2 : 0.0;
            }
        }
        vis *= Sun.z;
        if (vis > 0.0) {
            float aspect = ScreenSize.x / ScreenSize.y;
            vec2 a = vec2(aspect, 1.0);
            float dsun = length((p - sp) * a);
            col += vec3(1.0, 0.85, 0.6) * exp(-dsun * 9.0) * 0.35 * vis;      // brilho em volta do sol
            col += vec3(1.0, 0.9, 0.75) * exp(-dsun * 40.0) * 0.4 * vis;
            vec2 axis = vec2(0.5) - sp;
            float k[4] = float[](0.45, 0.8, 1.25, 1.7);
            vec3 tint[4] = vec3[](vec3(0.5, 0.7, 1.0), vec3(1.0, 0.6, 0.3), vec3(0.6, 1.0, 0.6), vec3(0.9, 0.5, 1.0));
            float rad[4] = float[](0.035, 0.06, 0.025, 0.08);
            for (int i = 0; i < 4; i++) {
                vec2 gp = sp + axis * k[i];
                float d = length((p - gp) * a);
                float ring = smoothstep(rad[i], rad[i] * 0.7, d);
                col += tint[i] * ring * 0.07 * vis;
            }
        }
    }

    // ---- halos: as partes bem claras da imagem espalham um brilho suave em volta (como a luz no olho/lente a noite)
    if (Halo > 0.01) {
        vec3 glow = vec3(0.0);
        float wsum = 0.0;
        vec2 ax = vec2(1.0 / aspect0, 1.0);
        float rads[3] = float[](0.012, 0.03, 0.06);
        float wts[3] = float[](1.0, 0.65, 0.4);
        for (int r = 0; r < 3; r++) {
            for (int i = 0; i < 8; i++) {
                float ang = (float(i) + float(r) * 0.5) * 0.785398;
                vec3 s = texture(HaloTex, p + vec2(cos(ang), sin(ang)) * ax * rads[r]).rgb;
                float sl = dot(s, vec3(0.299, 0.587, 0.114));
                glow += s * max(sl - 0.55, 0.0) / max(sl, 0.001) * wts[r];
                wsum += wts[r];
            }
        }
        col += glow / wsum * Halo * 1.8;
    }

    // ---- 4) exposicao e cor
    // (30/11) clarear (olho acostumado ao escuro / estouro ao sair para o claro) levanta os escuros como uma curva,
    // nao so multiplica - senao o preto da caverna continuava preto; escurecer multiplica
    // (30/11, 2a) clarear so levanta o que JA tem alguma luz: o escuro de verdade continua escuro (antes a curva
    // levantava ate o preto e a caverna ficava clara sem tocha). Escurecer multiplica.
    if (Exposure > 1.0) {
        float el = dot(col, vec3(0.299, 0.587, 0.114));
        col *= mix(1.0, Exposure, smoothstep(0.015, 0.12, el));
    } else {
        col *= Exposure;
    }
    col *= Tint;
    float l = dot(col, vec3(0.299, 0.587, 0.114));
    col = mix(vec3(l), col, Grade.x);
    col = (col - 0.5) * Grade.y + 0.5;
    col = col + Grade.z * (1.0 - col);   // levanta os pretos (desbotado)
    col = max(col, 0.0);
    // estoura suave (sem cortar duro no branco quando a exposicao sobe)
    col = col / (1.0 + max(col - 1.0, 0.0) * 0.5);

    // visao acostumada ao escuro: as cores somem e puxa para o azul (como o olho a noite)
    if (Scotopic > 0.01) {
        float sl = dot(col, vec3(0.299, 0.587, 0.114));
        col = mix(col, vec3(sl) * vec3(0.85, 0.95, 1.12), Scotopic * 0.65);
    }
    // ---- 5) vinheta e granulacao
    vec2 c = p - 0.5;
    float vig = 1.0 - Vignette * smoothstep(0.25, 0.85, length(c * vec2(ScreenSize.x / ScreenSize.y, 1.0) * 0.85));
    col *= vig;
    if (Grain > 0.0) {
        float n = hash(p * ScreenSize + fract(Time * 13.7) * 1000.0) - 0.5;
        float lum = dot(col, vec3(0.299, 0.587, 0.114));
        col += n * Grain * 0.12 * (1.0 - lum * 0.6);   // mais visivel nos tons medios/escuros, como filme
    }
    fragColor = vec4(clamp(col, 0.0, 1.0), 1.0);
}
