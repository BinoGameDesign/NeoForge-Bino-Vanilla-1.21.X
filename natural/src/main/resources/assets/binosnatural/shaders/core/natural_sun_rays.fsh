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
    float jitter = hash(ivec2(gl_FragCoord.xy), 5), sum = 0.0;
    for (int i = 0; i < 32; i++) {
        vec2 s = uv + way * ((float(i) + jitter) / 32.0);
        if (any(lessThan(s, vec2(0.0))) || any(greaterThan(s, vec2(1.0)))) continue;
        vec2 o = (s - SunPos) * wide;
        sum += exp(-dot(o, o) * 20.0) * (1.0 - textureLod(Clouds, s, 0.0).a) * step(0.9999999, textureLod(SceneDepth, s, 0.0).r);
    }
    float rays = Strength * sum / 32.0 * 2.2 * exp(-length(way * wide) * 0.8);
    vec3 tone = SunDir.y >= 0.0 ? mix(vec3(1.0, 0.96, 0.84), vec3(1.0, 0.70, 0.42), sunLow()) : vec3(0.50, 0.70, 1.0);
    fragColor = vec4(tone * min(rays, 0.75), 0.0);
}
