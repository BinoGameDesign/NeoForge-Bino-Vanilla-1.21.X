# Natural+: gera shaders/core/natural_ocean.{vsh,fsh,json} (12 ondas = 24 uniforms; escrever a mao da erro).
# Rodar:  python3 tools/natural/gen_ocean_shader.py   (depois validar com o glslangValidator)
import json, os
N = 16
OUT = 'natural/src/main/resources/assets/binosnatural/shaders/core/'
WA = ", ".join(f"WaveA{i}" for i in range(N)); WB = ", ".join(f"WaveB{i}" for i in range(N))
decl = "\n".join(f"uniform vec4 WaveA{i};\nuniform vec4 WaveB{i};" for i in range(N))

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

vec2 maskAt(vec2 p) {{
    vec2 t = p - 0.5;
    ivec2 i = ivec2(floor(t));
    vec2 f = t - vec2(i);
    vec2 a = texelFetch(MaskTex, i & 1023, 0).rg;
    vec2 b = texelFetch(MaskTex, (i + ivec2(1, 0)) & 1023, 0).rg;
    vec2 c = texelFetch(MaskTex, (i + ivec2(0, 1)) & 1023, 0).rg;
    vec2 d = texelFetch(MaskTex, (i + ivec2(1, 1)) & 1023, 0).rg;
    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}}

void main() {{
    vec4 WA[{N}] = vec4[]({WA});
    vec4 WB[{N}] = vec4[]({WB});
    vec2 rel = Position.xz + SnapRel;
    vec2 p = CamMod + rel;
    vec2 m = maskAt(p);
    float amp = m.x;
    // tamanho da celula da malha (cresce com a distancia): ondas mais curtas que ~4 celulas somem (sem serrilhado)
    float cell = 0.25 + 0.0327 * length(Position.xz);
    vec3 d = vec3(0.0);
    for (int i = 0; i < {N}; i++) {{
        float L = 6.2831853 / WA[i].z;
        float fade = clamp(L / (cell * 4.0) - 1.0, 0.0, 1.0);
        float ph = WA[i].z * dot(WA[i].xy, p) + WB[i].x;
        d.xz += WA[i].xy * (WB[i].y * cos(ph) * fade);
        d.y += WA[i].w * sin(ph) * fade;
    }}
    d *= amp;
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
uniform float DayLight;
uniform float Storm;
uniform float Rain;
uniform float Time;
uniform float MaxDist;
uniform float WaveH;          // tamanho do mar agora (blocos)
uniform float UseSceneDepth;  // 1 = comparar com SceneDepth (com shaderpack)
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
    for (int i = 0; i < {N}; i++) {{
        float L = 6.2831853 / WA[i].z;
        float fade = clamp(L / (pix * 4.0) - 1.0, 0.0, 1.0);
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
    vec4 d1 = texture(DetailTex, (vP0 + Wind * Time * 1.3) / 19.0);
    vec4 d2 = texture(DetailTex, (vP0 * 1.37 + side * Time * 0.8) / 7.0);
    vec4 d3 = texture(DetailTex, (vP0 - Wind * Time * 0.4) / 53.0);
    float k2 = clamp(1.0 - dist / 60.0, 0.0, 1.0), k1 = clamp(1.0 - dist / 160.0, 0.0, 1.0);
    float chop = 0.55 + 0.45 * clamp(Storm + Rain * 0.3, 0.0, 1.0);
    vec3 ng = normalize(n);   // so as ondas grandes
    n.xz += ((d1.xy * 2.0 - 1.0) * 0.6 * k1 + (d2.xy * 2.0 - 1.0) * 0.5 * k2 + (d3.xy * 2.0 - 1.0) * 0.3) * chop * max(vAmp, 0.35);
    n = normalize(n);

    bool below = vRel.y > 0.0;
    vec3 V = normalize(-vRel);
    if (below) {{ n = -n; ng = -ng; }}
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
    float tip = smoothstep(0.78, 0.97, crest) * mix(0.25, 1.0, Storm);
    float cover = max(max(cap, trail * 0.8), tip);
    float lt = 1.0 - cover * 0.9;   // pouca cobertura: so as linhas da renda; muita: a crista inteira branca
    float foam = smoothstep(lt - 0.14, lt + 0.14, lace) * smoothstep(0.02, 0.3, cover) * smoothstep(0.05, 0.35, vAmp);
    vec3 foamCol = vec3(0.9, 0.95, 0.96) * light * (0.65 + 0.35 * max(n.y, 0.0));
    col = mix(col, foamCol * 0.55 + scat * light * 0.35, smoothstep(0.1, 0.8, cover) * 0.35);   // espuma "afundada" clareando a agua
    col = mix(col, foamCol, foam * 0.92);

    float alpha = max(max(mix(0.5, 0.94, 1.0 - shallow), fres), foam);

    if (below) {{
        // vista de baixo: janela para o ceu (Snell) no meio; fora dela a agua reflete o fundo azul
        float window = smoothstep(0.62, 0.72, ndv);
        col = mix(deep * 1.4 * light, SkyCol * light * 1.15 + vec3(0.06), window);
        alpha = 0.88;
    }}

    float fd = OFogShape == 0 ? dist : max(length(vRel.xz), abs(vRel.y));
    float fogV = fd <= OFogStart ? 0.0 : (fd < OFogEnd ? smoothstep(OFogStart, OFogEnd, fd) : 1.0);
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
U += [f("SunDir", 3, [0, 1, 0]), f("SkyCol", 3, [0.5, 0.7, 1]), f("DayLight", 1, [1]), f("Storm", 1, [0]),
      f("Rain", 1, [0]), f("Time", 1, [0]), f("WaveH", 1, [1]), f("UseSceneDepth", 1, [0]), f("ScreenSize", 2, [1, 1]),
      f("Wind", 2, [1, 0]), f("OFogColor", 4, [0, 0, 0, 0]), f("OFogStart", 1, [0]), f("OFogEnd", 1, [1]),
      {"name": "OFogShape", "type": "int", "count": 1, "values": [0]}]
json.dump({"vertex": "binosnatural:natural_ocean", "fragment": "binosnatural:natural_ocean", "attributes": ["Position"],
           "samplers": [{"name": "MaskTex"}, {"name": "ColorTex"}, {"name": "DetailTex"}, {"name": "SceneDepth"}, {"name": "SceneDepth2"}], "uniforms": U},
          open(OUT + 'natural_ocean.json', 'w'), indent=2)
print('ok')
