#version 150
// Nevoa da visao humana (Haze.java)
uniform sampler2D SceneDepth;
uniform sampler2D Heights; // altura do mundo, 1 ponto a cada 16 blocos (Shadows.java)
uniform float Shadow;      // forca da sombra; 0 = sem
uniform vec3 LightDir;     // sol ou lua
uniform vec3 Cam;
uniform float ShadowStart;
uniform mat4 InvProj;
uniform mat4 InvView;
uniform float Height;    // altura da camera acima do mar
uniform float Density;   // quanto o contraste cai por bloco, ao nivel do mar
uniform float Thin;      // 1 = o ar rareia com a altura; 0 = nevoa igual em todo lugar (nevasca)
uniform vec2 Edge;       // onde o terreno distante termina: some antes disso
uniform vec3 Horizon;
uniform vec3 Air;
uniform vec3 SunDir;
uniform vec4 Glow;
in vec2 uv;
out vec4 fragColor;

const float MAP = 16384.0;

float ground(vec2 at) { return texture(Heights, at / MAP).r; }

// quanto da luz do sol chega aqui: anda ate ela pelo mapa de alturas; e o lado da encosta virado para longe fica mais escuro
float sunlight(vec3 at, float grain) {
    float open = 1.0, t = 30.0 * (1.0 + 0.3 * grain);
    for (int i = 0; i < 20; i++) {
        vec3 p = at + LightDir * t;
        if (p.y > 330.0) break;
        open = min(open, 0.5 + (p.y + 5.0 - ground(p.xz)) / (6.0 + t * 0.06));   // penumbra maior com a distancia
        t *= 1.24;
    }
    float x = ground(at.xz + vec2(20.0, 0.0)) - ground(at.xz - vec2(20.0, 0.0)), z = ground(at.xz + vec2(0.0, 20.0)) - ground(at.xz - vec2(0.0, 20.0));
    if (abs(x) + abs(z) > 400.0) return clamp(open, 0.0, 1.0);   // beira do que ja foi calculado
    float slope = dot(normalize(vec3(-x, 40.0, -z)), LightDir) / max(LightDir.y, 0.25);
    return clamp(open, 0.0, 1.0) * clamp(0.35 + 0.65 * slope, 0.0, 1.0);
}

void main() {
    float depth = texture(SceneDepth, uv).r;
    if (depth >= 0.9999999) discard;   // ceu
    vec4 v = InvProj * vec4(vec3(uv, depth) * 2.0 - 1.0, 1.0);
    vec3 pos = (InvView * vec4(v.xyz / v.w, 1.0)).xyz;
    float dist = length(pos);

    // densidade media do ar entre o olho e o ponto (cai pela metade a cada 150 blocos de altura)
    float a = max(Height / 220.0, -0.3), b = max((Height + pos.y) / 220.0, -0.3), d = b - a;
    float mean = abs(d) < 0.001 ? exp(-a) : (exp(-a) - exp(-b)) / d;
    float haze = 1.0 - exp(-Density * dist * mix(1.0, mean, Thin));
    haze = max(haze, smoothstep(Edge.x, Edge.y, length(pos.xz)));

    vec3 color = mix(Air, Horizon, smoothstep(0.0, 0.85, haze));   // primeiro azula, depois some no horizonte
    float sun = max(dot(pos / max(dist, 0.001), SunDir), 0.0);
    color = mix(color, Glow.rgb, Glow.a * 0.55 * pow(sun, 6.0));
    // um tico de ruido: sem ele o degrade longo mostra faixas
    float grain = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715)))) - 0.5;
    float dark = 0.0, far = Shadow * smoothstep(ShadowStart, ShadowStart * 2.0, dist);
    if (far * (1.0 - haze) > 0.004) dark = far * (1.0 - sunlight(Cam + pos, grain));
    // a sombra escurece o que esta la (com um resto azulado, a luz do ceu), e a nevoa cobre os dois
    vec3 fill = Air * dark * 0.12 * (1.0 - haze);
    fragColor = vec4(color * haze + fill + grain / 255.0, 1.0 - (1.0 - haze) * (1.0 - dark));
}
