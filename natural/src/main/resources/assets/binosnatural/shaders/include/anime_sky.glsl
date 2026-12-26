// Ceu de anime: o que o degrade (natural_sky) e as nuvens soltas do alto (natural_sky_cloud) usam igual.
uniform sampler2D SceneDepth;   // so com shaderpack
uniform float UseDepth;
uniform float Fade;
uniform vec3 SunDir;
uniform vec3 Haze;        // cor do horizonte = cor da neblina do jogo
uniform vec3 CloudDark;   // sombra, corpo e borda iluminada das nuvens
uniform vec3 CloudMid;
uniform vec3 CloudLight;
uniform float HazeRise;   // altura da nevoa no ceu, conforme o bioma
uniform float CloudTime;  // segundos: nuvens mudando de forma
uniform float SunCover;   // 1 = sol (de noite, a lua) atras de uma nuvem da frente
uniform float MoonFull;   // 1 = lua cheia, 0 = nova

float hash(ivec2 c, int salt) {
    uint n = uint(c.x) * 374761393u + uint(c.y) * 668265263u + uint(salt) * 2246822519u;
    n = (n ^ (n >> 13u)) * 1274126177u;
    n = (n ^ (n >> 16u)) * 2654435769u;
    return float(n >> 16u) / 65535.0;
}

float puffNoise(vec3 p) {
    vec3 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    ivec2 c = ivec2(i.xy);
    int z = int(i.z);
    vec4 near = vec4(hash(c, z), hash(c + ivec2(1, 0), z), hash(c + ivec2(0, 1), z), hash(c + 1, z));
    vec4 far = vec4(hash(c, z + 1), hash(c + ivec2(1, 0), z + 1), hash(c + ivec2(0, 1), z + 1), hash(c + 1, z + 1));
    vec4 m = mix(near, far, f.z);
    return mix(mix(m.x, m.y, f.x), mix(m.z, m.w, f.x), f.y);
}

// nevoa que sobe do horizonte: 1 no horizonte, na mesma cor em que o terreno termina
float skyHaze(float up) { return exp(-max(up, 0.0) / max(HazeRise, 0.01)); }

float sunLow() { return exp(-SunDir.y * SunDir.y * 14.0); }

vec3 sunHalo() { return mix(vec3(0.75, 0.85, 0.90), vec3(1.0, 0.56, 0.26), sunLow()) * smoothstep(-0.12, 0.0, SunDir.y); }

vec3 moonHalo() { return vec3(0.34, 0.54, 0.86) * MoonFull * smoothstep(0.02, 0.14, -SunDir.y); }

// g = cinza da textura
vec3 cloudColor(float g, vec3 dir) {
    vec3 c = mix(mix(CloudDark, CloudMid, smoothstep(0.05, 0.60, g)), CloudLight, smoothstep(0.55, 0.95, g));
    return c + sunHalo() * pow(max(dot(dir, SunDir), 0.0), 8.0) * 0.16 * (0.3 + 0.7 * g);
}

// quanto do ceu novo aparece neste pixel. Com shaderpack: so onde nao ha nada na frente, com a borda macia
float skyMask(vec2 screen) {
    if (UseDepth < 0.5) return Fade;
    vec2 px = 1.0 / vec2(textureSize(SceneDepth, 0));
    float open = 0.0;
    for (int i = -1; i <= 1; i++)
        for (int j = -1; j <= 1; j++)
            open += step(0.9999999, texture(SceneDepth, screen + vec2(i, j) * px).r) / 9.0;
    // pixel de ceu na beirada de um bloco: quase todo ceu novo, senao sobra um contorno com o ceu do shaderpack
    return Fade * (texture(SceneDepth, screen).r >= 0.9999999 ? smoothstep(0.05, 0.55, open) : smoothstep(0.45, 1.0, open));
}
