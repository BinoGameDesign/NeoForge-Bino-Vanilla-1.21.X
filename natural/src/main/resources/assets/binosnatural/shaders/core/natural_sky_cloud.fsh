#version 150
#moj_import <binosnatural:anime_sky.glsl>
// Natural+ (26/12): uma nuvem solta do alto, desenhada de pe e virada para a camera.
uniform sampler2D CloudTex;   // cinza = luz, alfa = nuvem
uniform vec2 ScreenSize;
in vec2 uv;
in vec3 toCloud;
in float amount;
out vec4 fragColor;
void main() {
    vec4 k = texture(CloudTex, uv);
    float a = k.a * amount;
    if (a < 0.004) discard;
    vec3 dir = normalize(toCloud);
    a *= skyMask(gl_FragCoord.xy / ScreenSize, dir);
    fragColor = vec4(mix(cloudColor(k.r, dir), Haze, 0.35 * smoothstep(0.55, 0.20, dir.y)) * a, a);
}
