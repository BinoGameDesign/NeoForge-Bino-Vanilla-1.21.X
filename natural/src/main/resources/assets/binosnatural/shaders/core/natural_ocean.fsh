#version 150
// Natural+ (02/12 v3): cor do mar estilo Sea of Thieves (codigo proprio). (gerado por tools/natural/gen_ocean_shader.py)
uniform sampler2D MaskTex;
uniform sampler2D ColorTex;    // cor da agua do bioma por coluna
uniform sampler2D DetailTex;   // detalhe por FFT: rg inclinacao, a ruido (espuma)
uniform sampler2D SceneDepth;  // com shaderpack: profundidade do mundo (o mar e' desenhado por cima da imagem pronta)
uniform sampler2D SceneDepth2; // ... e a de antes da mao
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
uniform vec3 SunDir;
uniform vec3 SkyCol;
uniform float DayLight;
uniform float Storm;
uniform float Rain;
uniform float Time;
uniform float MaxDist;
uniform float WaveH;          // tamanho do mar agora (blocos)
uniform float UseSceneDepth;  // 1 = comparar com SceneDepth (com shaderpack)
uniform float Near;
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

out vec4 fragColor;


// (v4) "conjuntos" de ondas: duas ondulacoes longas por serie aumentam/diminuem as ondas por regioes (igual a Waves.java)
float grp(vec4 a, vec4 b, vec2 p) {
    return clamp(0.6 + 0.3 * sin(a.z * dot(a.xy, p) + a.w) + 0.25 * sin(b.z * dot(b.xy, p) + b.w), 0.15, 1.1);
}

float linz(float d) {
    float z = d * 2.0 - 1.0;
    return 2.0 * Near * Far / (Far + Near - z * (Far - Near));
}

vec3 waterAt(vec2 p) {
    vec2 t = p - 0.5;
    ivec2 i = ivec2(floor(t));
    vec2 f = t - vec2(i);
    vec3 a = texelFetch(ColorTex, i & 1023, 0).rgb;
    vec3 b = texelFetch(ColorTex, (i + ivec2(1, 0)) & 1023, 0).rgb;
    vec3 c = texelFetch(ColorTex, (i + ivec2(0, 1)) & 1023, 0).rgb;
    vec3 d = texelFetch(ColorTex, (i + ivec2(1, 1)) & 1023, 0).rgb;
    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}

void main() {
    if (length(vRel.xz) > MaxDist) discard;
    if (texelFetch(MaskTex, ivec2(floor(vP)) & 1023, 0).a < 0.5) discard;   // fora do mar: agua do jogo
    if (UseSceneDepth > 0.5) {
        vec2 suv = gl_FragCoord.xy / ScreenSize;
        float sd = min(texture(SceneDepth, suv).r, texture(SceneDepth2, suv).r);   // mundo e mao
        if (gl_FragCoord.z > sd + 1e-6) discard;
    }

    vec4 WA[16] = vec4[](WaveA0, WaveA1, WaveA2, WaveA3, WaveA4, WaveA5, WaveA6, WaveA7, WaveA8, WaveA9, WaveA10, WaveA11, WaveA12, WaveA13, WaveA14, WaveA15);
    vec4 WB[16] = vec4[](WaveB0, WaveB1, WaveB2, WaveB3, WaveB4, WaveB5, WaveB6, WaveB7, WaveB8, WaveB9, WaveB10, WaveB11, WaveB12, WaveB13, WaveB14, WaveB15);
    float dist = length(vRel);
    // normal e "aperto" da crista; ondas curtas demais para este tamanho de tela somem (sem serrilhado)
    vec3 n = vec3(0.0, 1.0, 0.0);
    float jac = 0.0, jacPast = 0.0, jacMax = 1e-4;
    float pix = max(vCell, dist * 0.004);
    float g0 = grp(Group00, Group01, vP0), g1 = grp(Group10, Group11, vP0);
    for (int i = 0; i < 16; i++) {
        float L = 6.2831853 / WA[i].z;
        float fade = clamp(L / (pix * 4.0) - 1.0, 0.0, 1.0) * (1.0 + ((i < 16 / 2 ? g0 : g1) - 1.0) * WB[i].w);
        float ph = WA[i].z * dot(WA[i].xy, vP0) + WB[i].x;
        float c = cos(ph), s = sin(ph);
        float ka = WA[i].z * WA[i].w * vAmp * fade;
        n.xz -= WA[i].xy * (ka * c);
        float kq = WA[i].z * WB[i].y * vAmp * fade;
        n.y -= kq * s;
        jac += kq * s;
        jacPast += kq * sin(ph + 0.8);
        jacMax += kq;
    }
    float jr = jac / jacMax, jrPast = jacPast / jacMax;   // -1..1: 1 = todas as cristas juntas aqui

    // detalhe fino (FFT) em tres escalas andando com o vento; longe usa so a maior
    vec2 side = vec2(-Wind.y, Wind.x);
    // (v4) as tres escalas giradas e entortadas umas pelas outras: o detalhe deixa de repetir
    vec4 d3 = texture(DetailTex, (vP0 - Wind * Time * 0.4) / 53.0);
    vec2 warp = (d3.xy - 0.5) * 6.0;
    vec2 r1 = mat2(0.8, -0.6, 0.6, 0.8) * vP0, r2 = mat2(-0.28, 0.96, -0.96, -0.28) * vP0;
    vec4 d1 = texture(DetailTex, (r1 + warp + Wind * Time * 1.3) / 19.0);
    vec4 d2 = texture(DetailTex, (r2 * 1.37 - warp * 0.6 + side * Time * 0.8) / 7.0);
    float k2 = clamp(1.0 - dist / 60.0, 0.0, 1.0), k1 = clamp(1.0 - dist / 160.0, 0.0, 1.0);
    float chop = 0.55 + 0.45 * clamp(Storm + Rain * 0.3, 0.0, 1.0);
    vec3 ng = normalize(n);   // so as ondas grandes
    n.xz += ((d1.xy * 2.0 - 1.0) * 0.6 * k1 + (d2.xy * 2.0 - 1.0) * 0.5 * k2 + (d3.xy * 2.0 - 1.0) * 0.3) * chop * max(vAmp, 0.35);
    n = normalize(n);

    bool below = vRel.y > 0.0;
    vec3 V = normalize(-vRel);
    if (below) { n = -n; ng = -ng; }
    // o reflexo do ceu usa pouco do detalhe (com ele todo, o ceu virava riscos brancos compridos nas encostas)
    vec3 nf = normalize(mix(ng, n, 0.3));
    float ndv = max(dot(nf, V), 0.0);
    float fres = 0.02 + 0.98 * pow(1.0 - ndv, 5.0);
    vec3 R = reflect(-V, nf);
    vec3 Rd = reflect(-V, n);   // brilho do sol com o detalhe todo (a "purpurina")
    vec3 sun = normalize(SunDir);
    float day = clamp((DayLight - 0.2) / 0.8, 0.0, 1.0);
    float light = mix(0.05, 1.0, day);
    float sunUp = smoothstep(-0.05, 0.25, SunDir.y);

    vec3 wc = waterAt(vP);
    vec3 tint = clamp(wc / vec3(0.247, 0.463, 0.894), vec3(0.55), vec3(1.6));
    tint = mix(vec3(1.0), tint, 0.55);
    float depthBlocks = vDepth * 255.0 / 12.0;
    float shallow = 1.0 - smoothstep(1.0, 14.0, depthBlocks);

    // ceu refletido (degrade do horizonte ao zenite), escurece com a chuva
    float ry = clamp(R.y, 0.0, 1.0);
    vec3 skyR = mix(OFogColor.rgb, SkyCol, pow(ry, 0.45));
    // corpo da agua estilo SoT: azul fundo + turquesa da luz atravessando a agua (crista, contra o sol, faces finas)
    vec3 deep = vec3(0.008, 0.095, 0.235) * tint;
    vec3 scat = vec3(0.04, 0.56, 0.62) * tint;
    float crest = clamp(vH / max(0.3, WaveH) * 0.5 + 0.5, 0.0, 1.0);
    vec2 vh = V.xz / max(length(V.xz), 1e-3);
    vec2 sh = SunDir.xz / max(length(SunDir.xz), 1e-3);
    float against = pow(clamp(dot(-vh, sh) * 0.5 + 0.5, 0.0, 1.0), 2.0);
    float thin = pow(1.0 - ndv, 2.0) * smoothstep(0.35, 0.9, crest);
    float sss = crest * crest * crest * 0.55 + thin * (0.45 + 0.9 * against * sunUp) + max(jr, 0.0) * 0.35;
    vec3 body = deep * (0.55 + 0.45 * max(n.y, 0.0)) + scat * sss;
    body = mix(body, mix(scat * 0.55, wc * 0.6, 0.3), shallow * 0.6);
    body *= light * (1.0 - Rain * 0.35);
    vec3 col = mix(body, skyR * (0.6 + 0.25 * day), fres * 0.85);

    // sol: brilho grande e "purpurina" nas ondinhas; lua
    float rs = max(dot(Rd, sun), 0.0);
    float sunVis = sunUp * (1.0 - Rain * 0.97);
    col += vec3(1.0, 0.93, 0.8) * (pow(rs, 900.0) * 30.0 + pow(rs, 120.0) * 0.8 + pow(rs, 12.0) * 0.06) * sunVis;
    float moonVis = smoothstep(-0.05, 0.12, -SunDir.y) * (1.0 - Rain);
    col += vec3(0.6, 0.7, 0.9) * (pow(max(dot(Rd, -sun), 0.0), 600.0) * 6.0) * moonVis;

    // espuma em renda: na crista que aperta (mais na tempestade), o rastro atras dela e a ponta das cristas altas
    float lace = max(texture(DetailTex, (vP0 + Wind * Time * 0.35) / 9.0).a,
                     texture(DetailTex, (vP0 * 1.13 - side * Time * 0.2) / 4.0).a * 0.85);
    float capThr = mix(0.50, 0.22, Storm);
    float cap = smoothstep(capThr, capThr + 0.25, jr);
    float trail = smoothstep(capThr - 0.05, capThr + 0.35, jrPast) * (0.35 + 0.65 * Storm);
    float tip = smoothstep(0.82, 0.98, crest) * Storm;   // (v4) so na tempestade (no calmo virava manchas ovais)
    float cover = max(max(cap, trail * 0.8), tip);
    // (v4) a espuma da crista quebra em pedacos (ruido grande) e, no calmo, fica so nas linhas da renda (antes: ovais brancas)
    cover *= smoothstep(0.25, 0.75, d3.a * 0.6 + d1.a * 0.4 + Storm * 0.35) * mix(0.5, 1.0, Storm);
    float lt = 1.0 - cover * 0.9;   // pouca cobertura: so as linhas da renda; muita: a crista inteira branca
    float foam = smoothstep(lt - 0.14, lt + 0.14, lace) * smoothstep(0.02, 0.3, cover) * smoothstep(0.05, 0.35, vAmp);
    vec3 foamCol = vec3(0.9, 0.95, 0.96) * light * (0.65 + 0.35 * max(n.y, 0.0));
    col = mix(col, foamCol * 0.55 + scat * light * 0.35, smoothstep(0.1, 0.8, cover) * 0.35 * Storm);   // espuma "afundada" (tempestade)
    col = mix(col, foamCol, foam * 0.92);

    // (v4) agua encostando em qualquer coisa (praia, pedra, barco, mob...): pela profundidade do mundo atras da agua
    vec2 suv = gl_FragCoord.xy / ScreenSize;
    float sceneRaw = texture(SceneDepth2, suv).r;
    float thick = 1e4;
    if (sceneRaw < 0.99999) {
        float fragLin = linz(gl_FragCoord.z);
        thick = max(linz(sceneRaw) - fragLin, 0.0) * dist / max(fragLin, 1e-3);   // agua atravessada pelo olhar
    }
    float thickV = thick * max(abs(V.y), 0.3);   // mais ou menos a profundidade ali
    float surge = 0.5 + 0.5 * sin(Time * 1.6 + dot(vP0, Wind) * 0.3 + lace * 2.5);   // a espuma vai e volta
    float edgeW = (0.35 + 0.65 * surge) * (0.8 + vAmp * 0.8 + Storm * 0.8);
    float contact = 1.0 - smoothstep(0.0, edgeW, thickV);
    float ring = smoothstep(0.25, 0.0, abs(thickV - edgeW * 1.7)) * 0.6;   // segunda linha mais fraca, mais longe
    float shoreFoam = smoothstep(0.35, 0.7, max(contact, ring) * 1.15 + (lace - 0.5) * 0.9) * smoothstep(0.0, 0.08, thickV + 0.02);
    foam = max(foam, shoreFoam * (0.8 + 0.2 * Storm));
    col = mix(col, foamCol, shoreFoam * 0.9);
    float shallowT = 1.0 - smoothstep(0.0, 4.0, thickV);
    col = mix(col, mix(col, scat * light * 0.9 + vec3(0.03), 0.35), shallowT);

    float alpha = max(max(mix(0.5, 0.94, 1.0 - shallow), fres), foam);
    alpha = mix(alpha, max(0.3, foam), shallowT * 0.75);   // rasinho: da para ver o fundo

    if (below) {
        // vista de baixo: janela para o ceu (Snell) no meio; fora dela a agua reflete o fundo azul
        float window = smoothstep(0.62, 0.72, ndv);
        col = mix(deep * 1.4 * light, SkyCol * light * 1.15 + vec3(0.06), window);
        alpha = 0.88;
    }

    float fd = OFogShape == 0 ? dist : max(length(vRel.xz), abs(vRel.y));
    float fogV = fd <= OFogStart ? 0.0 : (fd < OFogEnd ? smoothstep(OFogStart, OFogEnd, fd) : 1.0);
    col = mix(col, OFogColor.rgb, fogV * OFogColor.a);
    fragColor = vec4(col, alpha);
}
