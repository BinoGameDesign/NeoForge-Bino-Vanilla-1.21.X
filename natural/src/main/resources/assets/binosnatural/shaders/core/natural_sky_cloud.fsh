#version 150
#moj_import <binosnatural:anime_sky.glsl>
// Natural+ (26/12): uma nuvem solta do alto. O desenho vem da textura; aqui ela ganha vida: os tufos incham, rolam e se
// desfazem devagar, e a beirada virada para o sol (ou a lua) clareia, como num volume.
uniform sampler2D CloudTex;   // cinza = luz, alfa = nuvem; 4 x 4 nuvens
uniform vec2 ScreenSize;
in vec2 uv;
in vec3 toCloud;
in float amount;
in float seed;
out vec4 fragColor;

vec2 cell;

vec2 inCell(vec2 l) { return (cell + clamp(l, 0.004, 0.996)) / 4.0; }

float body(vec2 l) { return textureLod(CloudTex, inCell(l), 4.0).a; }   // silhueta borrada

vec2 noise2(vec2 p, float t) { return vec2(puffNoise(vec3(p, t)), puffNoise(vec3(p + 40.0, t + 9.0))) - 0.5; }

void main() {
    vec2 gx = dFdx(uv), gy = dFdy(uv);
    if (textureLod(CloudTex, uv, 4.0).a < 0.002) discard;   // longe da nuvem: nada a calcular
    cell = floor(uv * 4.0);
    vec2 l = uv * 4.0 - cell;
    vec2 p = l * vec2(2.0, 1.0) + seed * 97.0;
    vec2 push = noise2(p * 3.5, CloudTime * 0.055) * 0.055 + noise2(p * 11.0, CloudTime * 0.11) * 0.012;
    vec2 roll = noise2(p * 6.0 + 20.0, CloudTime * 0.085) * 0.030;
    vec2 edge = l + push * vec2(0.5, 1.0);
    float a = textureGrad(CloudTex, inCell(edge), gx, gy).a;
    float g = textureGrad(CloudTex, inCell(edge + roll * vec2(0.5, 1.0)), gx, gy).r;
    // pedacos da beirada somem e voltam
    float deep = body(edge);
    float gone = smoothstep(0.50, 0.85, puffNoise(vec3(p * 4.5 + 70.0, CloudTime * 0.045))) * 0.55;
    a *= smoothstep(gone - 0.12, gone + 0.12, deep + 0.12);
    if (a * amount < 0.004) discard;

    vec3 dir = normalize(toCloud);
    vec3 light = SunDir.y > -0.05 ? SunDir : -SunDir;
    vec3 right = normalize(vec3(-dir.z, 0.0, dir.x));
    vec2 toLight = vec2(dot(light, right), dot(light, cross(right, dir)));
    toLight /= max(length(toLight), 0.35);
    vec2 slope = vec2(body(edge + vec2(0.02, 0.0)) - body(edge - vec2(0.02, 0.0)), body(edge - vec2(0.0, 0.04)) - body(edge + vec2(0.0, 0.04)));
    g = clamp(g - 0.20 * dot(slope, toLight), 0.0, 1.0);

    // na frente do sol ou da lua: o meio escurece, a beirada fina acende e o disco nao atravessa
    float mu = max(dot(dir, light), 0.0);
    float front = step(0.4, amount);
    g *= 1.0 - 0.60 * pow(mu, 40.0) * deep * front * (SunDir.y > 0.0 ? 1.0 : MoonFull);
    vec3 c = mix(cloudColor(g, dir), Haze, max(0.35 * smoothstep(0.55, 0.20, dir.y), skyHaze(dir.y)));
    c += (sunHalo() + moonHalo()) * pow(mu, 45.0) * (1.0 - smoothstep(0.35, 0.95, deep)) * 0.55;
    a *= mix(amount, 1.0, front * pow(mu, 250.0));
    a *= skyMask(gl_FragCoord.xy / ScreenSize);
    fragColor = vec4(c * a, a);
}
