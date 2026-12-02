# Natural+: gera shaders/core/natural_ocean.{vsh,fsh,json} (12 ondas = 24 uniforms; escrever a mao da erro).
# Rodar:  python3 tools/natural/gen_ocean_shader.py   (depois validar com o glslangValidator)
import json, os
N = 12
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
    vec3 d = vec3(0.0);
    for (int i = 0; i < {N}; i++) {{
        float ph = WA[i].z * dot(WA[i].xy, p) + WB[i].x;
        d.xz += WA[i].xy * (WB[i].y * cos(ph));
        d.y += WA[i].w * sin(ph);
    }}
    d *= amp;
    vec3 pos = vec3(rel.x + d.x, SurfaceRel + d.y, rel.y + d.z);
    vRel = pos;
    vP0 = p;
    vP = p + d.xz;
    vAmp = amp;
    vDepth = m.y;
    vH = d.y;
    gl_Position = ProjMat * ModelViewMat * vec4(pos, 1.0);
}}
"""

fsh = f"""#version 150
// Natural+ (02/12): cor do mar estilo Sea of Thieves (codigo proprio). (gerado por tools/natural/gen_ocean_shader.py)
uniform sampler2D MaskTex;
uniform sampler2D ColorTex;   // cor da agua do bioma por coluna
uniform sampler2D DetailTex;  // detalhe por FFT: rg inclinacao, a espuma
{decl}
uniform vec3 SunDir;
uniform vec3 SkyCol;
uniform float DayLight;
uniform float Storm;
uniform float Rain;
uniform float Time;
uniform float MaxDist;
uniform float WaveH;      // tamanho do mar agora (blocos)
uniform float LinearOut;  // 1 = com shaderpack (Iris): a cor sai linear, o shaderpack converte no fim
uniform vec2 Wind;
uniform vec4 FogColor;
uniform float FogStart;
uniform float FogEnd;
uniform int FogShape;

in vec3 vRel;
in vec2 vP0;
in vec2 vP;
in float vAmp;
in float vDepth;
in float vH;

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
    if (texelFetch(MaskTex, ivec2(floor(vP)) & 1023, 0).a < 0.5) discard;   // fora do mar aberto: agua do jogo

    vec4 WA[{N}] = vec4[]({WA});
    vec4 WB[{N}] = vec4[]({WB});
    // normal e "aperto" da crista (jac), agora e um pouco antes (o rastro de espuma que fica atras da crista)
    vec3 n = vec3(0.0, 1.0, 0.0);
    float jac = 0.0, jacPast = 0.0, jacMax = 1e-4;
    for (int i = 0; i < {N}; i++) {{
        float ph = WA[i].z * dot(WA[i].xy, vP0) + WB[i].x;
        float c = cos(ph), s = sin(ph);
        float ka = WA[i].z * WA[i].w * vAmp;
        n.xz -= WA[i].xy * (ka * c);
        float kq = WA[i].z * WB[i].y * vAmp;
        n.y -= kq * s;
        jac += kq * s;
        jacPast += kq * sin(ph + 0.75);
        jacMax += kq;
    }}
    float jr = jac / jacMax, jrPast = jacPast / jacMax;   // -1..1: 1 = todas as cristas juntas aqui

    // detalhe fino (textura de FFT em duas escalas, andando com o vento)
    float dist = length(vRel);
    vec2 side = vec2(-Wind.y, Wind.x);
    vec4 d1 = texture(DetailTex, (vP0 + Wind * Time * 1.1) / 23.0);
    vec4 d2 = texture(DetailTex, (vP0 * 1.37 + side * Time * 0.7) / 9.0);
    float detail = exp(-dist / 90.0) * (0.5 + 0.5 * clamp(Storm + Rain * 0.3, 0.0, 1.0));
    n.xz += ((d1.xy * 2.0 - 1.0) * 0.55 + (d2.xy * 2.0 - 1.0) * 0.35) * detail;
    n = normalize(n);

    bool below = vRel.y > 0.0;   // camera embaixo da superficie
    vec3 V = normalize(-vRel);
    if (below) n = -n;
    float ndv = max(dot(n, V), 0.0);
    float fres = 0.02 + 0.98 * pow(1.0 - ndv, 5.0);
    vec3 R = reflect(-V, n);
    vec3 sun = normalize(SunDir);
    float light = mix(0.05, 1.0, clamp((DayLight - 0.2) / 0.8, 0.0, 1.0));

    vec3 wc = waterAt(vP);                     // cor da agua do bioma aqui
    float depthBlocks = vDepth * 255.0 / 12.0;
    float shallow = 1.0 - smoothstep(3.0, 20.0, depthBlocks);
    float edge = 1.0 - smoothstep(3.0, 9.0, depthBlocks);   // perto da agua do jogo: parecida com ela

    // reflexo do ceu
    vec3 skyR = mix(FogColor.rgb, SkyCol, smoothstep(0.0, 0.35, clamp(R.y, 0.0, 1.0)));
    // corpo da agua: fundo escuro na cor do bioma + luz atravessando a crista (mais quando se olha contra o sol)
    vec3 deep = wc * 0.11 + vec3(0.0, 0.018, 0.028);
    vec3 sssCol = mix(vec3(0.05, 0.42, 0.38), wc * 0.8, 0.35);
    float crest = clamp(vH / max(0.3, WaveH) * 0.5 + 0.5, 0.0, 1.0);
    vec2 vh = V.xz / max(length(V.xz), 1e-3);
    vec2 sh = SunDir.xz / max(length(SunDir.xz), 1e-3);
    float back = pow(clamp(dot(-vh, sh) * 0.5 + 0.5, 0.0, 1.0), 3.0);
    float sss = crest * crest * (0.35 + 0.9 * back * smoothstep(-0.1, 0.3, SunDir.y)) + max(jr, 0.0) * 0.25;
    vec3 body = deep + sssCol * sss * 0.8;
    body = mix(body, wc * 0.5, shallow * 0.55);
    body *= light;
    vec3 col = mix(body, skyR, fres);

    // sol e lua
    float sunVis = smoothstep(-0.05, 0.12, SunDir.y) * (1.0 - Rain * 0.85);
    float rs = max(dot(R, sun), 0.0);
    col += vec3(1.0, 0.92, 0.78) * (pow(rs, 700.0) * 18.0 + pow(rs, 70.0) * 0.35) * sunVis;
    float moonVis = smoothstep(-0.05, 0.12, -SunDir.y) * (1.0 - Rain);
    col += vec3(0.6, 0.7, 0.9) * pow(max(dot(R, -sun), 0.0), 500.0) * 4.0 * moonVis;

    // espuma (02/12, mais forte - "a onda quebrando"): branca na crista que aperta, e um rastro em fiapos atras dela
    vec2 wp = vec2(dot(vP0, Wind), dot(vP0, side));
    float streak = texture(DetailTex, wp * vec2(1.0 / 16.0, 1.0 / 5.0) + vec2(Time * 0.015, 0.0)).a;
    float fn = d1.a * 0.55 + d2.a * 0.45;
    float thr = mix(0.62, 0.42, Storm);
    float capFoam = smoothstep(thr, thr + 0.2, jr + (fn - 0.5) * 0.35);
    float trail = smoothstep(thr - 0.15, thr + 0.15, jrPast) * smoothstep(0.35, 0.75, streak);
    float foam = clamp(capFoam + trail * 0.75, 0.0, 1.0) * mix(0.55, 1.0, Storm) * smoothstep(0.05, 0.4, vAmp);
    col = mix(col, vec3(0.93, 0.96, 0.97) * light, foam * 0.95);

    float alpha = max(max(mix(0.55, 0.93, 1.0 - shallow), fres), foam);
    // beira do mar aberto: cor/transparencia da agua do jogo (sem costura)
    col = mix(col, wc * 0.62 * light + skyR * fres * 0.4, edge * 0.85);
    alpha = mix(alpha, 0.68, edge);

    if (below) {{
        // vista de baixo: a janela para o ceu (Snell) no meio; fora dela a agua reflete o fundo escuro
        float window = smoothstep(0.62, 0.72, ndv);
        col = mix(wc * 0.12 * light, SkyCol * light * 1.2 + vec3(0.08), window);
        alpha = 0.85;
    }}

    float fd = FogShape == 0 ? length(vRel) : max(length(vRel.xz), abs(vRel.y));
    float fogV = fd <= FogStart ? 0.0 : (fd < FogEnd ? smoothstep(FogStart, FogEnd, fd) : 1.0);
    col = mix(col, FogColor.rgb, fogV * FogColor.a);
    if (LinearOut > 0.5) col = pow(max(col, vec3(0.0)), vec3(2.2));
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
      f("Rain", 1, [0]), f("Time", 1, [0]), f("WaveH", 1, [1]), f("LinearOut", 1, [0]), f("Wind", 2, [1, 0]),
      f("FogColor", 4, [0, 0, 0, 0]), f("FogStart", 1, [0]), f("FogEnd", 1, [1]),
      {"name": "FogShape", "type": "int", "count": 1, "values": [0]}]
json.dump({"vertex": "binosnatural:natural_ocean", "fragment": "binosnatural:natural_ocean", "attributes": ["Position"],
           "samplers": [{"name": "MaskTex"}, {"name": "ColorTex"}, {"name": "DetailTex"}], "uniforms": U},
          open(OUT + 'natural_ocean.json', 'w'), indent=2)
print('ok')
