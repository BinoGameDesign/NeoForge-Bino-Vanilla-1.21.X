#version 150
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
