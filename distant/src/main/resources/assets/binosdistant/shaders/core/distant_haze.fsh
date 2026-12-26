#version 150
// Nevoa da visao humana (Haze.java)
uniform sampler2D SceneDepth;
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
    fragColor = vec4(color + grain / 255.0, haze);
}
