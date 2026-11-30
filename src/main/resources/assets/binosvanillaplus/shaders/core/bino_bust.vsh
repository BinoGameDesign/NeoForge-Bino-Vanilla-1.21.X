#version 150

// Busto do HUD (30/11): o personagem desenhado pelo renderizador do jogo, mas com a luz "estilo shader" do inventario.
// Passa a normal, a cor do dano (overlay) e a luz do mundo (lightmap) para o fragment.
in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV1;
in ivec2 UV2;
in vec3 Normal;

uniform sampler2D Sampler1;
uniform sampler2D Sampler2;
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;

out vec4 vertexColor;
out vec4 overlayColor;
out vec4 lightMapColor;
out vec2 texCoord0;
out vec3 normal;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    vertexColor = Color;
    overlayColor = texelFetch(Sampler1, UV1, 0);
    lightMapColor = texelFetch(Sampler2, UV2 / 16, 0);
    texCoord0 = UV0;
    normal = Normal;
}
