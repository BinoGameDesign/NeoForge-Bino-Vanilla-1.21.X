#version 150

// Efeitos de filme do Cinema+ (30/11), nesta ordem:
//  1) desfoque de movimento (pela camera: onde cada ponto estava no quadro anterior)
//  2) aberracao cromatica (as cores se separam um pouco nas bordas)
//  3) reflexo de lente do sol (brilho + "fantasmas" na linha sol -> centro), so com o sol visivel
//  4) exposicao automatica, cor (tinta, saturacao, contraste, levantar pretos)
//  5) vinheta e granulacao de filme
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
uniform vec3 Lens;       // molhada, congelada, pouca vida (pulso)
uniform float Scotopic;  // acostumado ao escuro (cores somem, leve azul)

in vec2 uv;
out vec4 fragColor;

float hash(vec2 p) { return fract(sin(dot(p, vec2(12.9898, 78.233))) * 43758.5453); }

vec3 sampleCA(vec2 p) {
    if (Chromatic <= 0.01) return texture(ColorTex, p).rgb;
    vec2 d = (p - 0.5);
    vec2 off = d * length(d) * 2.0 * Chromatic / ScreenSize;
    return vec3(texture(ColorTex, p + off).r, texture(ColorTex, p).g, texture(ColorTex, p - off).b);
}

// gotas na lente: cada celula pode ter uma gota (mais gotas quanto mais molhada), que escorrega devagar
vec2 drops(vec2 p, float amount, out float rim) {
    rim = 0.0;
    if (amount <= 0.01) return vec2(0.0);
    vec2 a = vec2(ScreenSize.x / ScreenSize.y, 1.0);
    vec2 q = p * a * 9.0;
    vec2 off = vec2(0.0);
    for (int layer = 0; layer < 2; layer++) {
        vec2 g = q * (layer == 0 ? 1.0 : 1.9);
        vec2 cell = floor(g);
        float h = hash(cell + float(layer) * 17.0);
        if (h > amount * 0.9) continue;
        float slide = fract(Time * (0.02 + 0.05 * hash(cell + 3.1)));
        vec2 c = vec2(hash(cell + 1.7), fract(hash(cell + 5.3) - slide * 0.6));
        float r = 0.18 + 0.22 * hash(cell + 9.1);
        vec2 d = fract(g) - c;
        float len = length(d);
        if (len < r) {
            float k = 1.0 - len / r;
            off += d * (0.6 + k) * 0.012 / (layer == 0 ? 1.0 : 1.9);
            rim += smoothstep(0.0, 0.25, k) * (1.0 - smoothstep(0.25, 0.6, k)) * 0.5;
        }
    }
    return off;
}

void main() {
    // ---- 0) lente molhada: as gotas desviam a imagem (como uma lentezinha cada)
    float rim;
    vec2 wetOff = drops(uv, Lens.x, rim);
    vec2 p = uv + wetOff;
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
            vel = (p - puv) * MotionBlur * 0.6;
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

    // ---- 4) exposicao e cor
    col *= Exposure;
    col += rim * 0.08 * Lens.x;   // borda clara das gotas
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
    // pouca vida: cores somem e as bordas pulsam vermelhas com o coracao
    vec2 cc = p - 0.5;
    float edge = smoothstep(0.25, 0.75, length(cc * vec2(ScreenSize.x / ScreenSize.y, 1.0)));
    if (Lens.z > 0.01) {
        float hl = dot(col, vec3(0.299, 0.587, 0.114));
        col = mix(col, vec3(hl), Lens.z * 0.55);
        col = mix(col, vec3(0.45, 0.02, 0.02), edge * Lens.z * 0.55);
    }
    // lente congelando: geada branca-azulada vindo das bordas
    if (Lens.y > 0.01) {
        float n = hash(floor(p * ScreenSize / 3.0)) * 0.5 + hash(floor(p * ScreenSize / 9.0)) * 0.5;
        float f = smoothstep(0.55 - Lens.y * 0.35, 0.95, edge + n * 0.35) * Lens.y;
        col = mix(col, vec3(0.86, 0.93, 1.0), f * 0.75);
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
