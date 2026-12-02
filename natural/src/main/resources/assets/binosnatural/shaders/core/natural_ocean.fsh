#version 150
// Natural+ (02/12): cor do mar estilo Sea of Thieves (codigo proprio).
uniform sampler2D MaskTex;
uniform sampler2D DetailTex;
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
uniform vec3 SunDir;
uniform vec3 SkyCol;
uniform vec3 WaterCol;
uniform float DayLight;
uniform float Storm;
uniform float Rain;
uniform float Time;
uniform float MaxDist;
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

void main() {
    if (length(vRel.xz) > MaxDist) discard;
    if (texelFetch(MaskTex, ivec2(floor(vP)) & 1023, 0).a < 0.5) discard;   // fora do mar aberto: agua do jogo

    vec4 WA[12] = vec4[](WaveA0, WaveA1, WaveA2, WaveA3, WaveA4, WaveA5, WaveA6, WaveA7, WaveA8, WaveA9, WaveA10, WaveA11);
    vec4 WB[12] = vec4[](WaveB0, WaveB1, WaveB2, WaveB3, WaveB4, WaveB5, WaveB6, WaveB7, WaveB8, WaveB9, WaveB10, WaveB11);
    // normal e "aperto" (crista) das ondas de Gerstner
    vec3 n = vec3(0.0, 1.0, 0.0);
    float jac = 0.0;
    for (int i = 0; i < 12; i++) {
        float ph = WA[i].z * dot(WA[i].xy, vP0) + WB[i].x;
        float c = cos(ph), s = sin(ph);
        float ka = WA[i].z * WA[i].w * vAmp;
        n.xz -= WA[i].xy * (ka * c);
        float kq = WA[i].z * WB[i].y * vAmp * s;
        n.y -= kq;
        jac += kq;
    }
    // detalhe fino (textura de FFT em duas escalas, andando com o vento)
    float dist = length(vRel);
    vec2 side = vec2(-Wind.y, Wind.x);
    vec4 d1 = texture(DetailTex, (vP0 + Wind * Time * 1.1) / 23.0);
    vec4 d2 = texture(DetailTex, (vP0 * 1.37 + side * Time * 0.7) / 9.0);
    float detail = exp(-dist / 90.0) * (0.45 + 0.55 * clamp(Storm + Rain * 0.3, 0.0, 1.0));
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

    float depthBlocks = vDepth * 255.0 / 12.0;
    float shallow = 1.0 - smoothstep(3.0, 14.0, depthBlocks);
    float edge = 1.0 - smoothstep(3.0, 7.0, depthBlocks);   // perto da agua do jogo: parecida com ela

    // reflexo do ceu
    vec3 skyR = mix(FogColor.rgb, SkyCol, smoothstep(0.0, 0.35, clamp(R.y, 0.0, 1.0)));
    // corpo da agua: fundo escuro + luz atravessando a crista (mais quando se olha contra o sol)
    vec3 deep = mix(vec3(0.010, 0.055, 0.085), WaterCol * 0.12, 0.25);
    vec3 sssCol = vec3(0.05, 0.40, 0.36);
    float crest = clamp(vH / max(0.3, 0.5 + Storm * 3.5) * 0.5 + 0.5, 0.0, 1.0);
    vec2 vh = V.xz / max(length(V.xz), 1e-3);
    vec2 sh = SunDir.xz / max(length(SunDir.xz), 1e-3);
    float back = pow(clamp(dot(-vh, sh) * 0.5 + 0.5, 0.0, 1.0), 3.0);
    float sss = crest * crest * (0.35 + 0.9 * back * smoothstep(-0.1, 0.3, SunDir.y));
    vec3 body = deep + sssCol * sss * 0.75;
    body = mix(body, vec3(0.07, 0.32, 0.34), shallow * 0.5);
    body *= light;
    vec3 col = mix(body, skyR, fres);

    // sol e lua
    float sunVis = smoothstep(-0.05, 0.12, SunDir.y) * (1.0 - Rain * 0.85);
    float rs = max(dot(R, sun), 0.0);
    col += vec3(1.0, 0.92, 0.78) * (pow(rs, 700.0) * 18.0 + pow(rs, 70.0) * 0.35) * sunVis;
    float moonVis = smoothstep(-0.05, 0.12, -SunDir.y) * (1.0 - Rain);
    col += vec3(0.6, 0.7, 0.9) * pow(max(dot(R, -sun), 0.0), 500.0) * 4.0 * moonVis;

    // espuma: onde a crista aperta (tempestade) e no topo das cristas grandes
    float fn = d1.a * 0.6 + d2.a * 0.4;
    float foam = smoothstep(0.42, 0.75, jac + fn * 0.35) * smoothstep(0.15, 0.6, Storm + 0.1);
    foam = max(foam, smoothstep(0.85, 1.0, crest) * fn * Storm);
    col = mix(col, vec3(0.92, 0.95, 0.95) * light, foam * 0.9);

    float alpha = max(max(mix(0.62, 0.95, 1.0 - shallow), fres), foam);
    // beira do mar aberto: perto da cor/transparencia da agua do jogo (sem costura)
    col = mix(col, WaterCol * 0.85 * light + skyR * fres * 0.5, edge * 0.8);
    alpha = mix(alpha, 0.72, edge);

    if (below) {
        // vista de baixo: a janela para o ceu (Snell) no meio; fora dela a agua reflete o fundo escuro
        float window = smoothstep(0.62, 0.72, ndv);
        col = mix(vec3(0.02, 0.12, 0.14) * light, SkyCol * light * 1.2 + vec3(0.08), window);
        alpha = 0.85;
    }

    float fd = FogShape == 0 ? length(vRel) : max(length(vRel.xz), abs(vRel.y));
    float fogV = fd <= FogStart ? 0.0 : (fd < FogEnd ? smoothstep(FogStart, FogEnd, fd) : 1.0);
    col = mix(col, FogColor.rgb, fogV * FogColor.a);
    fragColor = vec4(col, alpha);
}
