#version 150
#moj_import <binosnatural:anime_sky.glsl>
// Natural+ (26/12): raios de sol (e de luar) vazando por entre as nuvens do alto. Cada pixel anda ate o sol na tela e soma o clarao
// que as nuvens e o terreno deixam passar.
uniform sampler2D Clouds;   // alfa = nuvem, um quarto da tela
uniform vec2 SunPos;        // na tela, 0 a 1 (pode ficar fora)
uniform float Aspect;
uniform float Strength;
in vec2 uv;
out vec4 fragColor;

void main() {
    vec2 way = SunPos - uv, wide = vec2(Aspect, 1.0);
    float jitter = hash(ivec2(gl_FragCoord.xy), 5), seen = 0.0, all = 1e-4;
    for (int i = 0; i < 32; i++) {
        vec2 s = uv + way * ((float(i) + jitter) / 32.0), o = (s - SunPos) * wide;
        float glow = exp(-dot(o, o) * 24.0);   // o clarao em volta do disco; largo = beirada macia nos feixes
        all += glow;
        if (any(lessThan(s, vec2(0.0))) || any(greaterThan(s, vec2(1.0)))) continue;
        seen += glow * (1.0 - textureLod(Clouds, s, 0.0).a) * step(0.9999999, textureLod(SceneDepth, s, 0.0).r);
    }
    // quanto do clarao escapa nesta direcao: so as frestas viram feixe (somar o clarao inteiro cobria o ceu de leite)
    float gap = smoothstep(0.05, 0.85, seen / all);
    float far = length(way * wide);
    vec2 side = -way * wide / max(far, 1e-4);
    // feixes irregulares: larguras misturadas, contraste baixo e cada direcao com seu comprimento
    float streaks = puffNoise(vec3(side * 2.6 + 30.0, CloudTime * 0.035)) * 0.45 + puffNoise(vec3(side * 7.0 + 60.0, CloudTime * 0.05)) * 0.35
                  + puffNoise(vec3(side * 19.0 + 90.0, CloudTime * 0.07)) * 0.20;
    streaks = smoothstep(0.30, 0.80, streaks);
    float reach = mix(5.5, 2.0, puffNoise(vec3(side * 3.7 + 120.0, CloudTime * 0.03)));
    float air = 0.65 + 0.7 * puffNoise(vec3(uv * wide * 3.0 + 150.0, CloudTime * 0.08));   // o ar nao e' igual em todo lugar
    float rays = Strength * gap * (0.30 + 0.70 * streaks) * air * exp(-far * reach) * (1.0 - smoothstep(0.30, 1.0, far))
               * smoothstep(0.0, 0.10, far) * (1.0 - 0.75 * textureLod(Clouds, uv, 0.0).a) * 0.42;
    vec3 tone = SunDir.y >= 0.0 ? mix(vec3(1.0, 0.95, 0.78), vec3(1.0, 0.70, 0.42), sunLow()) : vec3(0.50, 0.70, 1.0);
    fragColor = vec4(tone * rays, 0.0);
}
