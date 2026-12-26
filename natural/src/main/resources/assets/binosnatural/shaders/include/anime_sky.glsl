// Ceu de anime: o que o degrade (natural_sky) e as nuvens soltas do alto (natural_sky_cloud) usam igual.
uniform sampler2D SceneDepth;   // so com shaderpack
uniform float UseDepth;
uniform float Fade;
uniform vec3 SunDir;
uniform vec3 Haze;        // cor do horizonte = cor da neblina do jogo
uniform vec3 CloudDark;   // sombra, corpo e borda iluminada das nuvens
uniform vec3 CloudMid;
uniform vec3 CloudLight;

float sunLow() { return exp(-SunDir.y * SunDir.y * 14.0); }

vec3 sunHalo() { return mix(vec3(0.75, 0.85, 0.90), vec3(1.0, 0.56, 0.26), sunLow()) * smoothstep(-0.12, 0.0, SunDir.y); }

// g = cinza da textura
vec3 cloudColor(float g, vec3 dir) {
    vec3 c = mix(mix(CloudDark, CloudMid, smoothstep(0.05, 0.60, g)), CloudLight, smoothstep(0.55, 0.95, g));
    return c + sunHalo() * pow(max(dot(dir, SunDir), 0.0), 8.0) * 0.16 * (0.3 + 0.7 * g);
}

// quanto do ceu novo aparece neste pixel. Com shaderpack: so onde nao ha nada na frente, com a borda macia, e entrando
// aos poucos acima do horizonte (a neblina do terreno tem a cor do shaderpack)
float skyMask(vec2 screen, vec3 dir) {
    if (UseDepth < 0.5) return Fade;
    vec2 px = 1.0 / vec2(textureSize(SceneDepth, 0));
    float open = 0.0;
    for (int i = -1; i <= 1; i++)
        for (int j = -1; j <= 1; j++)
            open += step(0.9999999, texture(SceneDepth, screen + vec2(i, j) * px).r);
    return Fade * smoothstep(0.45, 1.0, open / 9.0) * smoothstep(-0.01, 0.06, dir.y);
}
