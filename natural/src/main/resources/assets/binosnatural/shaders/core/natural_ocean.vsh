#version 150
// Natural+ (02/12): mar com ondas de Gerstner (as mesmas da Waves.java). Coordenadas relativas a uma ancora fixa do
// mundo (multipla de 4096) para nao perder precisao longe do 0,0.  (gerado por tools/natural/gen_ocean_shader.py)
in vec3 Position;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform vec2 CamMod;      // camera em relacao a ancora
uniform vec2 SnapRel;     // centro da malha (camera em passos de 1/4) - camera
uniform float SurfaceRel; // nivel da agua - altura da camera
uniform sampler2D MaskTex;
uniform vec4 WaveA0;
uniform vec4 WaveB0;
uniform vec4 WaveA1;
uniform vec4 WaveB1;
uniform vec4 WaveA2;
uniform vec4 WaveB2;
uniform vec4 WaveA3;
uniform vec4 WaveB3;
uniform vec4 WaveA4;
uniform vec4 WaveB4;
uniform vec4 WaveA5;
uniform vec4 WaveB5;
uniform vec4 WaveA6;
uniform vec4 WaveB6;
uniform vec4 WaveA7;
uniform vec4 WaveB7;
uniform vec4 WaveA8;
uniform vec4 WaveB8;
uniform vec4 WaveA9;
uniform vec4 WaveB9;
uniform vec4 WaveA10;
uniform vec4 WaveB10;
uniform vec4 WaveA11;
uniform vec4 WaveB11;
uniform vec4 WaveA12;
uniform vec4 WaveB12;
uniform vec4 WaveA13;
uniform vec4 WaveB13;
uniform vec4 WaveA14;
uniform vec4 WaveB14;
uniform vec4 WaveA15;
uniform vec4 WaveB15;
uniform vec4 Group00;
uniform vec4 Group01;
uniform vec4 Group10;
uniform vec4 Group11;

out vec3 vRel;    // posicao em relacao a camera
out vec2 vP0;     // ponto da malha antes da onda (relativo a ancora)
out vec2 vP;      // ponto depois da onda
out float vAmp;   // quanto da onda existe aqui (profundidade)
out float vDepth; // profundidade (0..1 = 0..21 blocos)
out float vH;     // altura da onda
out float vCell;  // tamanho da celula da malha aqui (blocos)
out vec4 vShore;  // fase, zona, "depois da quebra" e "tem crista aqui" da onda da costa
uniform float Storm;
uniform float ShoreH;
uniform float ShoreW;
uniform float Time;
#define K_SHORE 0.3141593
#define L_SHORE 20.0


// (v4) "conjuntos" de ondas: duas ondulacoes longas por serie aumentam/diminuem as ondas por regioes (igual a Waves.java)
float grp(vec4 a, vec4 b, vec2 p) {
    return clamp(0.6 + 0.3 * sin(a.z * dot(a.xy, p) + a.w) + 0.25 * sin(b.z * dot(b.xy, p) + b.w), 0.15, 1.1);
}
// (03/12) ruido macio (0..1) para as ondas da costa nao serem uma linha inteira: trechos sem crista, como no GTA
float h21(vec2 q) {   // (03/12) hash sem seno: o Java (OceanSpray) calcula igual
    vec3 p3 = fract(vec3(q.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}
float vnoise(vec2 q) {
    vec2 i = floor(q), f = q - i;
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(h21(i), h21(i + vec2(1.0, 0.0)), f.x), mix(h21(i + vec2(0.0, 1.0)), h21(i + vec2(1.0, 1.0)), f.x), f.y);
}

vec3 maskAt(vec2 p) {
    vec2 t = p - 0.5;
    ivec2 i = ivec2(floor(t));
    vec2 f = t - vec2(i);
    vec3 a = texelFetch(MaskTex, i & 1023, 0).rgb;
    vec3 b = texelFetch(MaskTex, (i + ivec2(1, 0)) & 1023, 0).rgb;
    vec3 c = texelFetch(MaskTex, (i + ivec2(0, 1)) & 1023, 0).rgb;
    vec3 d = texelFetch(MaskTex, (i + ivec2(1, 1)) & 1023, 0).rgb;
    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}

void main() {
    vec4 WA[16] = vec4[](WaveA0, WaveA1, WaveA2, WaveA3, WaveA4, WaveA5, WaveA6, WaveA7, WaveA8, WaveA9, WaveA10, WaveA11, WaveA12, WaveA13, WaveA14, WaveA15);
    vec4 WB[16] = vec4[](WaveB0, WaveB1, WaveB2, WaveB3, WaveB4, WaveB5, WaveB6, WaveB7, WaveB8, WaveB9, WaveB10, WaveB11, WaveB12, WaveB13, WaveB14, WaveB15);
    vec2 rel = Position.xz + SnapRel;
    vec2 p = CamMod + rel;
    vec3 m = maskAt(p);
    float amp = m.x;
    // tamanho da celula da malha (cresce com a distancia): ondas mais curtas que ~4 celulas somem (sem serrilhado)
    float cell = 0.25 + 0.0327 * length(Position.xz);
    vec3 d = vec3(0.0);
    float g0 = grp(Group00, Group01, p), g1 = grp(Group10, Group11, p);
    for (int i = 0; i < 16; i++) {
        float L = 6.2831853 / WA[i].z;
        float fade = clamp(L / (cell * 4.0) - 1.0, 0.0, 1.0) * (1.0 + ((i < 16 / 2 ? g0 : g1) - 1.0) * WB[i].w);
        float ph = WA[i].z * dot(WA[i].xy, p) + WB[i].x;
        d.xz += WA[i].xy * (WB[i].y * cos(ph) * fade);
        d.y += WA[i].w * sin(ph) * fade;
    }
    d *= amp;
    d *= mix(0.25, 1.0, smoothstep(4.0, 26.0, m.b * 255.0 / 2.0));   // (03/12) perto da praia: marolinha calma
    // (v5) ondas da costa: perto da terra (campo de distancia no B da mascara) um trem de ondas anda EM DIRECAO a terra,
    // cresce quando a agua fica rasa (como na vida real) e fica pontudo ate quebrar em espuma na beira.
    float sd = m.b * 255.0 / 2.0;   // (03/12) distancia ate a terra, ate ~127 blocos
    vec2 gs = vec2(maskAt(p + vec2(1.0, 0.0)).b - maskAt(p - vec2(1.0, 0.0)).b,
                   maskAt(p + vec2(0.0, 1.0)).b - maskAt(p - vec2(0.0, 1.0)).b) * (255.0 / 4.0);
    float gl = length(gs);
    vec2 toLand = gl > 1e-3 ? -gs / gl : vec2(0.0);
    // (02/12 noite, desenho do Bino) ciclo da onda chegando na praia:
    //  1 marola larga la fora -> 2 cresce e a frente empina -> 3/4 a crista passa da base e enrola (na "linha de quebra")
    //  -> 5 desmancha em espuma e chega na praia ja pequenininha -> a proxima vem atras.
    // (03/12, 2o pedido) varias ondas vindo de mais longe (~60 blocos) e maiores; quebram a ~18 (22 na tempestade);
    // a ~10 blocos da praia ja e' marolinha calma. Ao longo da costa a crista nao e' uma linha inteira: tem trechos
    // em que a onda nao quebra (ruido), e as frentes entortam um pouco (fase com ruido).
    // (03/12, 3o pedido) bem mais longe da costa: nascem a ~110 blocos, quebram a ~36 (44 na tempestade), calmas a ~15
    float breakD = 36.0 + 8.0 * Storm;
    float zone = (1.0 - smoothstep(96.0, 118.0, sd)) * smoothstep(0.02, 0.2, gl) * smoothstep(0.0, 0.12, m.x);   // so onde ha mar
    float grow = mix(0.35, 1.0, 1.0 - smoothstep(breakD, 105.0, sd));    // ja chegam com tamanho e crescem
    float after = 1.0 - smoothstep(breakD - 1.5, breakD + 0.5, sd);        // 5: ja quebrou
    float calmS = smoothstep(10.0, breakD - 3.0, sd);                       // depois da quebra encolhe ate a praia
    float sizeF = mix(grow, mix(0.06, 0.55, calmS * calmS), after);
    float crestN = smoothstep(0.3, 0.7, vnoise(p / 34.0 + vec2(Time * 0.015, 0.0)));   // trechos com e sem crista
    float sAmp = ShoreH * zone * sizeF * mix(0.4, 1.0, crestN) * clamp(L_SHORE / (cell * 4.0) - 1.0, 0.0, 1.0);
    float sph = -(K_SHORE * sd + ShoreW * Time) + 2.2 * (vnoise(p / 70.0) - 0.5);   // frentes levemente tortas
    float curl = (1.0 - smoothstep(breakD + 0.5, breakD + 12.0, sd)) * (1.0 - after) * crestN;   // 2 -> 4: empina e enrola
    // (03/12) sem dobra (Q*k*A <= 0,95): a dobra virava pontas e cacos na malha. O "enrolar" vem do labio jogado a frente.
    float sq = min(0.95 / K_SHORE, sAmp * (0.7 + 0.6 * curl));
    float lip = max(sin(sph), 0.0);
    d.xz += toLand * (sq * cos(sph) + min(sAmp * 0.6 * curl * lip * lip * lip, 0.6 / K_SHORE));
    d.y += sAmp * sin(sph);
    vShore = vec4(sph, zone, after, crestN);
    vec3 pos = vec3(rel.x + d.x, SurfaceRel + d.y, rel.y + d.z);
    vRel = pos;
    vP0 = p;
    vP = p + d.xz;
    vAmp = amp;
    vDepth = m.y;
    vH = d.y;
    vCell = cell;
    gl_Position = ProjMat * ModelViewMat * vec4(pos, 1.0);
}
