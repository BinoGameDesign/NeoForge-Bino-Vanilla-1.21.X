# Natural+: gera shaders/core/natural_ocean.{vsh,fsh,json} (12 ondas = 24 uniforms; escrever a mao da erro).
# Rodar:  python3 tools/natural/gen_ocean_shader.py   (depois validar com o glslangValidator)
import json, os
N = 16
OUT = 'natural/src/main/resources/assets/binosnatural/shaders/core/'
WA = ", ".join(f"WaveA{i}" for i in range(N)); WB = ", ".join(f"WaveB{i}" for i in range(N))
decl = "\n".join(f"uniform vec4 WaveA{i};\nuniform vec4 WaveB{i};" for i in range(N)) + "\nuniform vec4 Group00;\nuniform vec4 Group01;\nuniform vec4 Group10;\nuniform vec4 Group11;"
GROUP = """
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
"""

vsh = f"""#version 150
// Natural+ (02/12): mar com ondas de Gerstner (as mesmas da Waves.java). Coordenadas relativas a uma ancora fixa do
// mundo (multipla de 4096) para nao perder precisao longe do 0,0.  (gerado por tools/natural/gen_ocean_shader.py)
in vec3 Position;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform vec2 CamMod;      // camera em relacao a ancora
uniform vec2 SnapRel;     // centro da malha (camera em passos de 1/4) - camera
uniform float SurfaceRel; // nivel da agua - altura da camera
uniform sampler2D MaskTex;
{decl}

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

{GROUP}
vec3 maskAt(vec2 p) {{
    vec2 t = p - 0.5;
    ivec2 i = ivec2(floor(t));
    vec2 f = t - vec2(i);
    vec3 a = texelFetch(MaskTex, i & 1023, 0).rgb;
    vec3 b = texelFetch(MaskTex, (i + ivec2(1, 0)) & 1023, 0).rgb;
    vec3 c = texelFetch(MaskTex, (i + ivec2(0, 1)) & 1023, 0).rgb;
    vec3 d = texelFetch(MaskTex, (i + ivec2(1, 1)) & 1023, 0).rgb;
    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}}

void main() {{
    vec4 WA[{N}] = vec4[]({WA});
    vec4 WB[{N}] = vec4[]({WB});
    vec2 rel = Position.xz + SnapRel;
    vec2 p = CamMod + rel;
    vec3 m = maskAt(p);
    float amp = m.x;
    // tamanho da celula da malha (cresce com a distancia): ondas mais curtas que ~4 celulas somem (sem serrilhado)
    float cell = 0.25 + 0.0327 * length(Position.xz);
    vec3 d = vec3(0.0);
    float g0 = grp(Group00, Group01, p), g1 = grp(Group10, Group11, p);
    for (int i = 0; i < {N}; i++) {{
        float L = 6.2831853 / WA[i].z;
        float fade = clamp(L / (cell * 4.0) - 1.0, 0.0, 1.0) * (1.0 + ((i < {N} / 2 ? g0 : g1) - 1.0) * WB[i].w);
        float ph = WA[i].z * dot(WA[i].xy, p) + WB[i].x;
        d.xz += WA[i].xy * (WB[i].y * cos(ph) * fade);
        d.y += WA[i].w * sin(ph) * fade;
    }}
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
}}
"""

fsh = f"""#version 150
// Natural+ (02/12 v3): cor do mar estilo Sea of Thieves (codigo proprio). (gerado por tools/natural/gen_ocean_shader.py)
uniform sampler2D MaskTex;
uniform sampler2D ColorTex;    // cor da agua do bioma por coluna
uniform sampler2D DetailTex;   // detalhe por FFT: rg inclinacao, a ruido (espuma)
uniform sampler2D SceneDepth;  // com shaderpack: profundidade do mundo (o mar e' desenhado por cima da imagem pronta)
uniform sampler2D SceneDepth2; // ... e a de antes da mao
{decl}
uniform vec3 SunDir;
uniform vec3 SkyCol;
#moj_import <binosnatural:sky_mirror.glsl>
uniform float DayLight;
uniform float Storm;
uniform float Rain;
uniform float Time;
uniform float MaxDist;
uniform float WaveH;          // tamanho do mar agora (blocos)
uniform float UseSceneDepth;  // 1 = comparar com SceneDepth (com shaderpack)
uniform float Near;
uniform float ShoreH;
uniform float Far;
uniform vec2 ScreenSize;
uniform vec2 Wind;
uniform vec4 OFogColor;
uniform float OFogStart;
uniform float OFogEnd;
uniform int OFogShape;

in vec3 vRel;
in vec2 vP0;
in vec2 vP;
in float vAmp;
in float vDepth;
in float vH;
in float vCell;
in vec4 vShore;

out vec4 fragColor;

{GROUP}
vec3 maskAtF(vec2 p) {{
    vec2 t = p - 0.5;
    ivec2 i = ivec2(floor(t));
    vec2 f = t - vec2(i);
    vec3 a = texelFetch(MaskTex, i & 1023, 0).rgb;
    vec3 b = texelFetch(MaskTex, (i + ivec2(1, 0)) & 1023, 0).rgb;
    vec3 c = texelFetch(MaskTex, (i + ivec2(0, 1)) & 1023, 0).rgb;
    vec3 d = texelFetch(MaskTex, (i + ivec2(1, 1)) & 1023, 0).rgb;
    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}}

float linz(float d) {{
    float z = d * 2.0 - 1.0;
    return 2.0 * Near * Far / (Far + Near - z * (Far - Near));
}}

vec3 waterAt(vec2 p) {{
    vec2 t = p - 0.5;
    ivec2 i = ivec2(floor(t));
    vec2 f = t - vec2(i);
    vec3 a = texelFetch(ColorTex, i & 1023, 0).rgb;
    vec3 b = texelFetch(ColorTex, (i + ivec2(1, 0)) & 1023, 0).rgb;
    vec3 c = texelFetch(ColorTex, (i + ivec2(0, 1)) & 1023, 0).rgb;
    vec3 d = texelFetch(ColorTex, (i + ivec2(1, 1)) & 1023, 0).rgb;
    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}}

void main() {{
    if (length(vRel.xz) > MaxDist) discard;
    if (texelFetch(MaskTex, ivec2(floor(vP)) & 1023, 0).a < 0.5) discard;   // fora do mar: agua do jogo
    if (UseSceneDepth > 0.5) {{
        vec2 suv = gl_FragCoord.xy / ScreenSize;
        float sd = min(texture(SceneDepth, suv).r, texture(SceneDepth2, suv).r);   // mundo e mao
        if (gl_FragCoord.z > sd + 1e-6) discard;
    }}

    vec4 WA[{N}] = vec4[]({WA});
    vec4 WB[{N}] = vec4[]({WB});
    float dist = length(vRel);
    // normal e "aperto" da crista; ondas curtas demais para este tamanho de tela somem (sem serrilhado)
    vec3 n = vec3(0.0, 1.0, 0.0);
    float jac = 0.0, jacPast = 0.0, jacMax = 1e-4;
    float pix = max(vCell, dist * 0.004);
    float g0 = grp(Group00, Group01, vP0), g1 = grp(Group10, Group11, vP0);
    for (int i = 0; i < {N}; i++) {{
        float L = 6.2831853 / WA[i].z;
        float fade = clamp(L / (pix * 4.0) - 1.0, 0.0, 1.0) * (1.0 + ((i < {N} / 2 ? g0 : g1) - 1.0) * WB[i].w);
        float ph = WA[i].z * dot(WA[i].xy, vP0) + WB[i].x;
        float c = cos(ph), s = sin(ph);
        float ka = WA[i].z * WA[i].w * vAmp * fade;
        n.xz -= WA[i].xy * (ka * c);
        float kq = WA[i].z * WB[i].y * vAmp * fade;
        n.y -= kq * s;
        jac += kq * s;
        jacPast += kq * sin(ph + 0.8);
        jacMax += kq;
    }}
    float jr = jac / jacMax, jrPast = jacPast / jacMax;   // -1..1: 1 = todas as cristas juntas aqui

    // detalhe fino (FFT) em tres escalas andando com o vento; longe usa so a maior
    vec2 side = vec2(-Wind.y, Wind.x);
    // (v4) as tres escalas giradas e entortadas umas pelas outras: o detalhe deixa de repetir
    vec4 d3 = texture(DetailTex, (vP0 - Wind * Time * 0.4) / 53.0);
    vec2 warp = (d3.xy - 0.5) * 6.0;
    vec2 r1 = mat2(0.8, -0.6, 0.6, 0.8) * vP0, r2 = mat2(-0.28, 0.96, -0.96, -0.28) * vP0;
    vec4 d1 = texture(DetailTex, (r1 + warp + Wind * Time * 1.3) / 19.0);
    vec4 d2 = texture(DetailTex, (r2 * 1.37 - warp * 0.6 + side * Time * 0.8) / 7.0);
    float k2 = clamp(1.0 - dist / 90.0, 0.0, 1.0), k1 = clamp(1.0 - dist / 200.0, 0.0, 1.0);
    float chop = 0.9 + 0.35 * clamp(Storm + Rain * 0.3, 0.0, 1.0);   // (03/12) agua mais rugosa (GTA VI / SoT); era 0,55..1
    vec3 ng = normalize(n);   // so as ondas grandes
    n.xz += ((d1.xy * 2.0 - 1.0) * 0.85 * k1 + (d2.xy * 2.0 - 1.0) * 0.8 * k2 + (d3.xy * 2.0 - 1.0) * 0.4) * chop * max(vAmp, 0.45);
    n = normalize(n);

    vec3 V = normalize(-vRel);
    // (v5) "de baixo" = a face da onda virada para longe da camera (antes: a onda mais alta que a camera, o que fazia uma
    // faixa escura no horizonte quando se boiava no vale das ondas)
    bool below = dot(ng, V) < 0.0 && vRel.y > -0.2;
    if (below) {{ n = -n; ng = -ng; }}
    // o reflexo do ceu usa pouco do detalhe (com ele todo, o ceu virava riscos brancos compridos nas encostas)
    vec3 nf = normalize(mix(ng, n, 0.45));   // (03/12) reflexo do ceu mais quebrado
    float ndv = max(dot(nf, V), 0.0);
    float fres = 0.02 + 0.98 * pow(1.0 - ndv, 5.0);
    vec3 R = reflect(-V, nf);
    vec3 Rd = reflect(-V, n);   // brilho do sol com o detalhe todo (a "purpurina")
    vec3 sun = normalize(SunDir);
    float day = clamp((DayLight - 0.2) / 0.8, 0.0, 1.0);
    float light = mix(0.34, 1.0, day);   // (v5) a noite ainda da para ver o mar (luz da lua)
    float sunUp = smoothstep(-0.05, 0.25, SunDir.y);

    vec3 wc = waterAt(vP);
    vec3 tint = clamp(wc / vec3(0.247, 0.463, 0.894), vec3(0.55), vec3(1.6));
    tint = mix(vec3(1.0), tint, 0.55);
    float depthBlocks = vDepth * 255.0 / 12.0;
    float shallow = 1.0 - smoothstep(1.0, 14.0, depthBlocks);

    // ceu refletido (degrade do horizonte ao zenite), escurece com a chuva
    float ry = clamp(R.y, 0.0, 1.0);
    vec3 skyR = mix(OFogColor.rgb, SkyCol, pow(ry, 0.45));
    float skyGain = 0.6 + 0.25 * day;
    if (MirrorOn > 0.5) {{   // (26/12) o ceu de anime refletido, com nuvens e estrelas; menos detalhe, senao vira chuvisco
        vec4 m = skyMirror(reflect(-V, normalize(mix(ng, n, 0.2))));
        skyR = m.rgb + skyR * (1.0 - m.a);
        skyGain = mix(skyGain, 0.92, m.a);
        fres = mix(fres, 0.06 + 0.94 * pow(1.0 - ndv, 4.0), m.a);
    }}
    // corpo da agua estilo SoT: azul fundo + turquesa da luz atravessando a agua (crista, contra o sol, faces finas)
    vec3 deep = vec3(0.008, 0.095, 0.235) * tint;
    vec3 scat = vec3(0.04, 0.56, 0.62) * tint;
    float crest = clamp(vH / max(0.3, WaveH) * 0.5 + 0.5, 0.0, 1.0);
    vec2 vh = V.xz / max(length(V.xz), 1e-3);
    vec2 sh = SunDir.xz / max(length(SunDir.xz), 1e-3);
    float against = pow(clamp(dot(-vh, sh) * 0.5 + 0.5, 0.0, 1.0), 2.0);
    float thin = pow(1.0 - ndv, 2.0) * smoothstep(0.35, 0.9, crest);
    float sss = crest * crest * crest * 0.18 + thin * (0.45 + 0.9 * against * sunUp) + max(jr, 0.0) * 0.35;
    // (v5) luz e sombra nas faces das ondas (sol de dia, lua de noite): tira o aspecto de "gelatina"
    vec3 Ld = SunDir.y > -0.05 ? sun : -sun;
    float lam = 0.45 + 0.75 * max(dot(ng, Ld), 0.0) * (0.55 + 0.45 * max(dot(n, Ld), 0.0));
    sss *= 1.0 - 0.6 * clamp(V.y, 0.0, 1.0);   // de cima a luz da crista quase nao aparece (eram manchas claras)
    vec3 body = deep * lam * (0.55 + 0.45 * max(n.y, 0.0)) + scat * sss;
    body += vec3(0.03, 0.09, 0.16) * (1.0 - day);   // azul da noite (luar)
    body = mix(body, mix(scat * 0.55, wc * 0.6, 0.3), shallow * 0.6);
    body *= light * (1.0 - Rain * 0.35);
    vec3 col = mix(body, max(skyR, vec3(0.05, 0.07, 0.12)) * skyGain, fres * 0.85);   // de noite reflete um ceu minimo

    // sol: brilho grande e "purpurina" nas ondinhas; lua
    float rs = max(dot(Rd, sun), 0.0);
    float sunVis = sunUp * (1.0 - Rain * 0.97);
    col += vec3(1.0, 0.93, 0.8) * (pow(rs, 900.0) * 30.0 + pow(rs, 120.0) * 0.8 + pow(rs, 12.0) * 0.06) * sunVis;
    float moonVis = smoothstep(-0.05, 0.12, -SunDir.y) * (1.0 - Rain);
    float rm = max(dot(Rd, -sun), 0.0);
    col += vec3(0.6, 0.7, 0.9) * (pow(rm, 600.0) * 6.0 + pow(rm, 60.0) * 0.35 + pow(rm, 8.0) * 0.05) * moonVis;   // trilha do luar

    // espuma em renda: na crista que aperta (mais na tempestade), o rastro atras dela e a ponta das cristas altas
    float lace = max(texture(DetailTex, (vP0 + Wind * Time * 0.35) / 9.0).a,
                     texture(DetailTex, (vP0 * 1.13 - side * Time * 0.2) / 4.0).a * 0.85);
    // (v5) perto da costa as ondas empinam e formam crista branca; longe so na tempestade
    vec3 mF = maskAtF(vP);
    float sdF = mF.b * 255.0 / 2.0;
    float nearS = (1.0 - smoothstep(16.0, 80.0, sdF)) * step(0.01, mF.g + mF.r);
    float rough = max(Storm, nearS * 0.7);
    float capThr = mix(0.58, 0.34, Storm) - 0.14 * nearS;   // (02/12 noite) alto mar: marola, poucas cristas quebrando
    float cap = smoothstep(capThr, capThr + 0.25, jr);
    float trail = smoothstep(capThr - 0.05, capThr + 0.35, jrPast) * (0.25 + 0.35 * Storm);
    float tip = smoothstep(0.82, 0.98, crest) * rough;   // (v4) so na tempestade (no calmo virava manchas ovais)
    float cover = max(max(cap, trail * 0.8), tip);
    // (v4) a espuma da crista quebra em pedacos (ruido grande) e, no calmo, fica so nas linhas da renda (antes: ovais brancas)
    cover *= smoothstep(0.25, 0.75, d3.a * 0.6 + d1.a * 0.4 + Storm * 0.35) * mix(0.5, 1.0, rough);
    float lt = 1.0 - cover * 0.9;   // pouca cobertura: so as linhas da renda; muita: a crista inteira branca
    float foam = smoothstep(lt - 0.14, lt + 0.14, lace) * smoothstep(0.02, 0.3, cover) * smoothstep(0.05, 0.35, vAmp);
    vec3 foamCol = vec3(0.9, 0.95, 0.96) * max(light, 0.42) * (0.65 + 0.35 * max(n.y, 0.0));   // espuma aparece de noite
    col = mix(col, foamCol * 0.55 + scat * light * 0.35, smoothstep(0.1, 0.8, cover) * 0.35 * Storm);   // espuma "afundada" (tempestade)
    col = mix(col, foamCol, foam * 0.92);
    // (v5) veios de espuma velha espalhados (como no SoT): finos no calmo, mais na tempestade
    float veins = smoothstep(0.80, 0.97, texture(DetailTex, (r1 * 0.7 + warp * 1.5 + Wind * Time * 0.25) / 14.0).a)
                * (0.08 + 0.22 * Storm + 0.25 * max(jr, 0.0)) * smoothstep(0.05, 0.4, vAmp) * clamp(1.0 - dist / 120.0, 0.0, 1.0);
    col = mix(col, foamCol, veins * 0.8);
    foam = max(foam, veins * 0.6);

    // (v4) agua encostando em qualquer coisa (praia, pedra, barco, mob...): pela profundidade do mundo atras da agua
    vec2 suv = gl_FragCoord.xy / ScreenSize;
    float sceneRaw = texture(SceneDepth2, suv).r;
    float thick = 1e4;
    vec2 bottomP = vP0;   // ponto do fundo visto atraves da agua (para a luz do fundo)
    vec3 bottomRel = vRel;
    if (sceneRaw < 0.99999) {{
        float fragLin = linz(gl_FragCoord.z);
        float ratio = linz(sceneRaw) / max(fragLin, 1e-3);
        thick = max(linz(sceneRaw) - fragLin, 0.0) * dist / max(fragLin, 1e-3);   // agua atravessada pelo olhar
        bottomP = vP + vRel.xz * (ratio - 1.0);
        bottomRel = vRel * ratio;
    }}
    float thickV = thick * max(abs(V.y), 0.3);   // mais ou menos a profundidade ali
    // ruido macio (sem as linhas da renda: no raso viravam teia de aranha)
    float soft = texture(DetailTex, (vP0 + Wind * Time * 0.3) / 6.0).b * 0.6 + texture(DetailTex, (r2 - Wind * Time * 0.2) / 2.7).b * 0.4;
    // (v5) espuma da praia pelo campo de distancia ate a terra: curvas redondas em volta da costa e das pedras.
    // A faixa da beira vai e volta com cada onda que chega; a onda da costa quebra em espuma pouco antes da beira.
    float arrive = 0.5 + 0.5 * sin(vShore.x + 1.2);
    float beachW = (0.7 + 1.1 * arrive) * (0.8 + 0.4 * Storm + 0.3 * ShoreH);
    float beach = 1.0 - smoothstep(beachW * 0.45, beachW, sdF + (soft - 0.5) * 0.8);
    // (02/12 noite) espuma da onda que quebra: o labio branco no momento da quebra e a espuma rolando ate a praia
    float breakDF = 36.0 + 8.0 * Storm;
    float atBreak = (1.0 - smoothstep(breakDF, breakDF + 4.0, sdF)) * smoothstep(breakDF - 4.0, breakDF - 2.0, sdF);
    float rolling = vShore.z * smoothstep(14.0, breakDF - 1.0, sdF);   // (03/12) a espuma some antes da praia calma
    // so na frente de cada onda (faixas que andam para a praia), nao um anel inteiro
    // (03/12) so onde a onda tem crista (vShore.w); o labio branco mais largo, puxado para a frente da onda
    float breaking = vShore.y * vShore.w * (smoothstep(0.55, 0.97, sin(vShore.x - 0.25)) * atBreak
                                 + smoothstep(0.6, 0.97, sin(vShore.x + 0.5)) * rolling * 0.75);
    // face da onda antes de quebrar: luz atravessando (turquesa), como no 3o print do Bino
    float face = vShore.y * vShore.w * atBreak * smoothstep(-0.3, 0.7, sin(vShore.x + 0.9)) * (1.0 - smoothstep(0.85, 1.0, sin(vShore.x)));
    col += scat * light * 0.55 * face;
    float incoming = vShore.y * vShore.w * (1.0 - vShore.z) * smoothstep(breakDF + 2.0, breakDF + 16.0, sdF) * (1.0 - smoothstep(90.0, 112.0, sdF))
                   * smoothstep(0.9, 0.99, sin(vShore.x)) * 0.55;   // espuminha nas cristas que ainda estao chegando
    float shoreFoam = clamp(max(beach, max(breaking, incoming) * smoothstep(0.35, 0.7, soft + 0.1)), 0.0, 1.0);
    // barcos, pedras soltas, mobs (nao estao no campo): a agua encostando, pela profundidade do mundo
    float contact = (1.0 - smoothstep(0.0, 0.3 + 0.25 * arrive, thickV)) * smoothstep(0.3, 0.7, soft + 0.2);
    shoreFoam = max(shoreFoam, contact);
    foam = max(foam, shoreFoam);
    col = mix(col, foamCol, shoreFoam * 0.92);
    // (03/12) agua cada vez mais densa com a profundidade (como na vida real): no raso ve o fundo todo, la pelos
    // 10-12 blocos de agua atravessada ja nao ve mais nada
    float trans = exp(-thick * 0.2);
    col = mix(col, mix(col, scat * light * 0.9 + vec3(0.03), 0.4), trans);
    float alpha = max(max(mix(0.94, 0.1, trans), fres * 0.9), foam);
    // luz do sol desenhando no fundo do raso (caustica): linhas claras que andam, somem com a profundidade
    if (trans > 0.02 && !below) {{
        vec2 bq = mat2(0.8, -0.6, 0.6, 0.8) * bottomP;
        float cA = texture(DetailTex, bottomP / 4.2 + vec2(Time * 0.045, Time * 0.03)).b;
        float cB = texture(DetailTex, bq / 3.3 - vec2(Time * 0.03, -Time * 0.04)).b;
        float caust = pow(clamp(1.0 - abs(cA - cB) * 3.6, 0.0, 1.0), 10.0);
        // (03/12) so em cima dos blocos (face virada para cima), nao nas laterais
        vec3 nb = cross(dFdx(bottomRel), dFdy(bottomRel));
        float topFace = smoothstep(0.8, 0.95, abs(nb.y) / max(length(nb), 1e-6));
        float cs = caust * topFace * exp(-thickV * 0.3) * sunUp * day * (1.0 - Rain * 0.8) * (1.0 - foam);
        col = mix(col, vec3(1.0, 1.0, 0.9) * light * 1.5, clamp(cs * 0.6 / max(alpha + cs * 0.4, 0.2), 0.0, 1.0));
        alpha = max(alpha, cs * 0.5);
    }}

    if (below) {{
        // vista de baixo: janela para o ceu (Snell) no meio; fora dela a agua reflete o fundo azul
        // (v5) a janela segue o "para cima" (levemente entortado pela onda), nao a normal toda: um circulo claro em
        // cima, e fora dele o azul da agua (antes: manchas grandes e nao dava para ver nada)
        vec3 upw = normalize(mix(vec3(0.0, -1.0, 0.0), n, 0.25));
        float window = smoothstep(0.64, 0.74, max(dot(V, upw), 0.0));
        col = mix(mix(deep * 2.2, scat * 0.35, 0.3) * light, SkyCol * light * 1.1 + vec3(0.05), window);
        alpha = mix(0.7, 0.85, window);
        if (UseSceneDepth > 0.5) discard;   // (02/12 noite) com shaderpack a agua do jogo continua: de baixo, so o shaderpack
    }}

    float fd = OFogShape == 0 ? dist : max(length(vRel.xz), abs(vRel.y));
    // (v5) o mar some na nevoa antes de a malha acabar (de cima, a borda parecia um planeta)
    float fEnd = min(OFogEnd, MaxDist * 0.95), fStart = min(OFogStart, fEnd * 0.6);
    float fogV = fd <= fStart ? 0.0 : (fd < fEnd ? smoothstep(fStart, fEnd, fd) : 1.0);
    col = mix(col, OFogColor.rgb, fogV * OFogColor.a);
    fragColor = vec4(col, alpha);
}}
"""
open(OUT + 'natural_ocean.vsh', 'w').write(vsh)
open(OUT + 'natural_ocean.fsh', 'w').write(fsh)
I = [1.0, 0, 0, 0, 0, 1.0, 0, 0, 0, 0, 1.0, 0, 0, 0, 0, 1.0]
def f(name, n, v): return {"name": name, "type": "float", "count": n, "values": v}
U = [{"name": "ModelViewMat", "type": "matrix4x4", "count": 16, "values": I},
     {"name": "ProjMat", "type": "matrix4x4", "count": 16, "values": I},
     f("CamMod", 2, [0, 0]), f("SnapRel", 2, [0, 0]), f("SurfaceRel", 1, [0]), f("MaxDist", 1, [256])]
for i in range(N):
    U += [f(f"WaveA{i}", 4, [1, 0, 0, 0]), f(f"WaveB{i}", 4, [0, 0, 0, 0])]
U += [f("Group00", 4, [1, 0, 0, 0]), f("Group01", 4, [1, 0, 0, 0]), f("Group10", 4, [1, 0, 0, 0]), f("Group11", 4, [1, 0, 0, 0]),
      f("Near", 1, [0.05]), f("Far", 1, [1000]), f("ShoreH", 1, [0.5]), f("ShoreW", 1, [0.9]),
      {"name": "MirrorProj", "type": "matrix4x4", "count": 16, "values": [1.0, 0, 0, 0, 0, 1.0, 0, 0, 0, 0, 1.0, 0, 0, 0, 0, 1.0]}, f("MirrorOn", 1, [0]),
      f("SunDir", 3, [0, 1, 0]), f("SkyCol", 3, [0.5, 0.7, 1]), f("DayLight", 1, [1]), f("Storm", 1, [0]),
      f("Rain", 1, [0]), f("Time", 1, [0]), f("WaveH", 1, [1]), f("UseSceneDepth", 1, [0]), f("ScreenSize", 2, [1, 1]),
      f("Wind", 2, [1, 0]), f("OFogColor", 4, [0, 0, 0, 0]), f("OFogStart", 1, [0]), f("OFogEnd", 1, [1]),
      {"name": "OFogShape", "type": "int", "count": 1, "values": [0]}]
json.dump({"vertex": "binosnatural:natural_ocean", "fragment": "binosnatural:natural_ocean", "attributes": ["Position"],
           "samplers": [{"name": "MaskTex"}, {"name": "ColorTex"}, {"name": "DetailTex"}, {"name": "SceneDepth"}, {"name": "SceneDepth2"}, {"name": "SkyMirror"}], "uniforms": U},
          open(OUT + 'natural_ocean.json', 'w'), indent=2)
# (03/12) luz do sol no fundo vista de dentro da agua
CAUSTICS_VSH = r'''#version 150
// Natural+ (03/12): luz do sol no fundo do mar vista de dentro da agua. Desenha a tela inteira; o fundo vem da
// profundidade do mundo. (gerado por tools/natural/gen_ocean_shader.py)
in vec3 Position;
out vec2 uv;
void main() {
    uv = Position.xy * 0.5 + 0.5;
    gl_Position = vec4(Position.xy, 0.0, 1.0);
}
'''
CAUSTICS_FSH = r'''#version 150
// Natural+ (03/12): luz do sol no fundo do mar vista de dentro da agua (com e sem shaderpack). So em cima dos blocos,
// so no mar aberto (mascara), mais fraca quanto mais fundo e quanto mais longe.  (gerado por gen_ocean_shader.py)
uniform sampler2D SceneDepth;
uniform sampler2D MaskTex;
uniform sampler2D DetailTex;
uniform mat4 InvProj;
uniform mat4 InvView;
uniform vec2 CamMod;
uniform float SurfaceRel;
uniform float Time;
uniform float Strength;
in vec2 uv;
out vec4 fragColor;

void main() {
    float d = texture(SceneDepth, uv).r;
    if (d >= 0.99999) discard;
    vec4 v = InvProj * vec4(uv * 2.0 - 1.0, d * 2.0 - 1.0, 1.0);
    v /= v.w;
    vec3 rel = (InvView * vec4(v.xyz, 0.0)).xyz;   // em relacao a camera, no mundo
    float under = SurfaceRel - rel.y;               // quanto abaixo da superficie
    if (under < 0.2) discard;
    vec2 p = CamMod + rel.xz;
    if (texelFetch(MaskTex, ivec2(floor(p)) & 1023, 0).a < 0.5) discard;   // so no mar aberto
    vec3 nb = cross(dFdx(rel), dFdy(rel));
    float topFace = smoothstep(0.8, 0.95, abs(nb.y) / max(length(nb), 1e-6));
    vec2 bq = mat2(0.8, -0.6, 0.6, 0.8) * p;
    float cA = texture(DetailTex, p / 4.2 + vec2(Time * 0.045, Time * 0.03)).b;
    float cB = texture(DetailTex, bq / 3.3 - vec2(Time * 0.03, -Time * 0.04)).b;
    float caust = pow(clamp(1.0 - abs(cA - cB) * 3.6, 0.0, 1.0), 10.0);
    float k = caust * topFace * exp(-under * 0.14) * exp(-length(rel) / 26.0) * Strength;
    fragColor = vec4(vec3(0.75, 0.95, 1.0) * k, 1.0);
}
'''
open(OUT + 'natural_caustics.vsh', 'w').write(CAUSTICS_VSH)
open(OUT + 'natural_caustics.fsh', 'w').write(CAUSTICS_FSH)
json.dump({'vertex': 'binosnatural:natural_caustics', 'fragment': 'binosnatural:natural_caustics', 'attributes': ['Position'], 'samplers': [{'name': 'SceneDepth'}, {'name': 'MaskTex'}, {'name': 'DetailTex'}], 'uniforms': [{'name': 'InvProj', 'type': 'matrix4x4', 'count': 16, 'values': [1.0, 0, 0, 0, 0, 1.0, 0, 0, 0, 0, 1.0, 0, 0, 0, 0, 1.0]}, {'name': 'InvView', 'type': 'matrix4x4', 'count': 16, 'values': [1.0, 0, 0, 0, 0, 1.0, 0, 0, 0, 0, 1.0, 0, 0, 0, 0, 1.0]}, {'name': 'CamMod', 'type': 'float', 'count': 2, 'values': [0, 0]}, {'name': 'SurfaceRel', 'type': 'float', 'count': 1, 'values': [0]}, {'name': 'Time', 'type': 'float', 'count': 1, 'values': [0]}, {'name': 'Strength', 'type': 'float', 'count': 1, 'values': [0]}]}, open(OUT + 'natural_caustics.json', 'w'), indent=2)
print('ok')
