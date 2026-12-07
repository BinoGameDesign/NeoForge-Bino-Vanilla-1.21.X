#version 150

// Profundidade de campo do Cinema+ (bokeh redondo por espiral de angulo de ouro, coletando ao redor de cada pixel).
uniform sampler2D ColorTex;
uniform sampler2D DepthTex;
uniform mat4 InvProj;
uniform vec2 ScreenSize;
uniform float Focus;      // blocos
uniform float Strength;
uniform float MaxRadius;  // pixels
uniform float NearBlur;
uniform float Bokeh;

in vec2 uv;
out vec4 fragColor;

const int SAMPLES = 48;
const float GOLDEN = 2.39996323;

float viewDist(vec2 p) {
    float d = texture(DepthTex, p).r;
    if (d >= 1.0) return 100000.0;   // ceu
    vec4 v = InvProj * vec4(p * 2.0 - 1.0, d * 2.0 - 1.0, 1.0);
    return length(v.xyz / v.w);
}

// tamanho do desfoque (0..1) para esta distancia - em DIOPTRIAS, como o olho e a lente de verdade:
// desfoque ~ |1/foco - 1/distancia|. Focando a 20 blocos, o horizonte quase nao desfoca (0,05 dioptria de diferenca);
// focando a 1 bloco, o fundo desfoca muito (1 dioptria). Assim espacos abertos ficam naturais.
float coc(float dist) {
    // (07/12) mao/item da primeira pessoa (com shaderpack o Iris desenha a mao antes do desfoque): sempre nitido
    if (dist < 1.2) return 0.0;
    float diff = 1.0 / max(Focus, 0.05) - 1.0 / max(dist, 0.05);   // >0 atras do foco, <0 na frente
    if (diff < 0.0 && NearBlur < 0.5) return 0.0;
    return clamp(abs(diff) * Strength, 0.0, 1.0);
}

void main() {
    vec3 base = texture(ColorTex, uv).rgb;
    // seguranca: se a profundidade nao veio (alguns shaderpacks), o meio da tela parece "ceu" mesmo com o foco perto:
    // ai nao desfoca nada (senao a tela toda ficaria borrada)
    if (Focus < 120.0 && texture(DepthTex, vec2(0.5)).r >= 1.0) { fragColor = vec4(base, 1.0); return; }
    float dist = viewDist(uv);
    float own = coc(dist);
    float ownR = own * MaxRadius;
    if (ownR < 0.5 && NearBlur < 0.5) { fragColor = vec4(base, 1.0); return; }

    vec2 px = 1.0 / ScreenSize;
    vec3 acc = base;
    float wsum = 1.0;
    float r0 = max(ownR, 0.5);
    for (int i = 1; i < SAMPLES; i++) {
        float t = sqrt(float(i) / float(SAMPLES));
        float a = float(i) * GOLDEN;
        vec2 o = vec2(cos(a), sin(a)) * t * MaxRadius;
        float len = t * MaxRadius;
        vec2 suv = uv + o * px;
        float sd = viewDist(suv);
        float sR = coc(sd) * MaxRadius;
        // atras de mim: so entra ate o meu proprio raio; na frente: espalha pelo raio dele (borda borrada por cima)
        float reach = sd >= dist ? min(ownR, sR) : sR;
        float w = clamp(reach - len + 1.0, 0.0, 1.0);
        if (w <= 0.0) continue;
        vec3 c = texture(ColorTex, suv).rgb;
        if (Bokeh > 0.5) {
            float l = dot(c, vec3(0.299, 0.587, 0.114));
            w *= 1.0 + 6.0 * pow(l, 5.0);   // pontos claros viram bolinhas de luz
        }
        acc += c * w;
        wsum += w;
    }
    vec3 col = acc / wsum;
    // pixel em foco cercado de coisa desfocada da frente: mistura pelo que coletou
    fragColor = vec4(col, 1.0);
}
