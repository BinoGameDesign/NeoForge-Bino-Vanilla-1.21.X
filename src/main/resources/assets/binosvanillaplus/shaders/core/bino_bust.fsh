#version 150

// Luz do busto (30/11, mais marcada): "shader" proprio do HUD, ja que o Iris nao alcanca o visor.
//  - luz principal forte de cima/esquerda com brilho quente nas faces que pegam luz;
//  - sombra profunda e fria do outro lado (as sombras puxam para o azul, as luzes para o tom da hora);
//  - contorno de luz (fresnel) nas bordas que viram para o lado, na cor do ceu (BustRim), mais forte na sombra;
//  - cores um pouco mais saturadas e tudo tingido pela hora do dia (BustTint) e pela luz do lugar (lightmap);
//  - vermelho do dano (overlay) como no jogo.
uniform sampler2D Sampler0;
uniform vec4 ColorModulator;
uniform vec3 BustTint;
uniform vec3 BustRim;

in vec4 vertexColor;
in vec4 overlayColor;
in vec4 lightMapColor;
in vec2 texCoord0;
in vec3 normal;

out vec4 fragColor;

void main() {
    vec4 tex = texture(Sampler0, texCoord0) * vertexColor;
    if (tex.a < 0.1) discard;
    tex.rgb = mix(overlayColor.rgb, tex.rgb, overlayColor.a);
    vec3 n = normalize(normal);
    vec2 keyDir = normalize(vec2(-0.6, -0.8));          // na tela: esquerda e cima (y da tela cresce para baixo)
    float front = abs(n.z);
    float key = max(0.0, dot(n.xy, keyDir));
    float shade = max(0.0, dot(n.xy, -keyDir));
    float side = 1.0 - front;

    // luz: frente media, lado da luz bem claro, lado da sombra escuro (sem ficar preto)
    float light = 0.34 + front * 0.46 + key * 0.62;
    vec3 col = tex.rgb * light;
    // cores mais vivas
    float gray = dot(col, vec3(0.299, 0.587, 0.114));
    col = mix(vec3(gray), col, 1.28);
    // luz da hora nas partes claras, frio nas sombras
    col *= mix(vec3(1.0), BustTint, 0.85 + key * 0.3);
    col = mix(col, col * vec3(0.72, 0.82, 1.12), shade * 0.65);
    // brilho quente no topo/esquerda
    col += BustTint * vec3(1.0, 0.92, 0.75) * pow(key, 4.0) * 0.28;
    // contorno de luz na cor do ceu
    col += BustRim * pow(side, 2.0) * (0.18 + shade * 0.55);
    // luz do lugar (caverna/noite escurece; tocha esquenta)
    col *= mix(vec3(1.0), lightMapColor.rgb, 0.9);
    fragColor = vec4(clamp(col, 0.0, 1.0), tex.a) * ColorModulator;
}
