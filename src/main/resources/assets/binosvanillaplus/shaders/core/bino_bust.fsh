#version 150

// Luz do busto (mesma ideia do personagem do inventario):
//  - frente bem iluminada, luz principal de cima/esquerda, sombra marcada no lado direito/baixo
//  - recorte de luz na borda da sombra, na cor do ceu (BustRim)
//  - tudo tingido pela luz do momento (BustTint: por do sol alaranjado, noite azulada) e pela luz do lugar (lightmap)
//  - vermelho do dano (overlay) como no jogo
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
    float light = 0.50 + front * 0.48 + key * 0.40;
    vec3 col = tex.rgb * light * BustTint;
    col += BustTint * pow(key, 3.0) * 0.10;                         // brilho no topo/esquerda
    col += BustRim * shade * (1.0 - front) * 0.22;                   // recorte na borda da sombra
    col *= mix(vec3(1.0), lightMapColor.rgb, 0.85);                  // luz do lugar (caverna/noite escurece)
    fragColor = vec4(clamp(col, 0.0, 1.0), tex.a) * ColorModulator;
}
