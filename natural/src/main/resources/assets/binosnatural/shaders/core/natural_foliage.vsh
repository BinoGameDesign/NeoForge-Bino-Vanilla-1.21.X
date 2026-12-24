#version 150

#moj_import <light.glsl>
#moj_import <fog.glsl>

// Folhagem do Natural+ sem shaderpack: igual ao recortado do jogo, mais o vento.
// Color.a = altura do vertice acima do chao (1.0 = 2 blocos); nao e' transparencia.
in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV2;
in vec3 Normal;

uniform sampler2D Sampler2;
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform vec3 ChunkOffset;
uniform int FogShape;
uniform vec2 CamXZ;     // camera, dentro de 4096 blocos
uniform vec2 Scroll;    // quanto as rajadas ja andaram
uniform vec4 Wind;      // direcao x, z, forca, opcao
uniform float Time;
uniform float FadeEnd;

out float vertexDistance;
out vec4 vertexColor;
out vec2 texCoord0;

float hash(vec2 p) {                     // celulas repetem a cada 512 (= 4096 blocos / 8)
    vec3 q = fract(vec3(mod(p, 512.0).xyx) * 0.1031);
    q += dot(q, q.yzx + 33.33);
    return fract((q.x + q.y) * q.z);
}

float noise(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1, 0)), f.x), mix(hash(i + vec2(0, 1)), hash(i + vec2(1, 1)), f.x), f.y);
}

void main() {
    vec3 pos = Position + ChunkOffset;
    float h = Color.a * 2.0;
    vec2 world = pos.xz + CamXZ;
    vec2 g = (world - Scroll) / 8.0;
    float gust = smoothstep(0.25, 0.85, noise(g) * 0.7 + noise(g * 4.0) * 0.3);
    float open = mix(0.15, 1.0, clamp(float(UV2.y) / 240.0, 0.0, 1.0));   // dentro de caverna e casa quase nao venta
    float force = (0.25 + Wind.z) * Wind.w * open;
    float flutter = sin(Time * 5.0 + world.x * 1.7 + world.y * 2.3) * 0.05 * force;
    float bend = min(1.1, force * (0.12 + 0.55 * gust)) + flutter;
    pos.xz += (Wind.xy * bend + vec2(-Wind.y, Wind.x) * flutter * 0.6) * h;
    pos.y -= h * min(0.6, bend * bend * 0.45);
    // perto do limite a grama vai baixando ate sumir no chao
    pos.y -= h * smoothstep(FadeEnd * 0.8, FadeEnd, length(pos.xz)) * 1.02;

    gl_Position = ProjMat * ModelViewMat * vec4(pos, 1.0);
    vertexDistance = fog_distance(pos, FogShape);
    float shine = 1.0 + 0.10 * gust * min(1.0, h * 1.5) * min(1.0, force * 1.5);   // a rajada clareia as pontas
    vertexColor = vec4(min(Color.rgb * shine, vec3(1.0)), 1.0) * minecraft_sample_lightmap(Sampler2, UV2);
    texCoord0 = UV0;
}
