#version 150
// Natural+ (03/12): luz do sol no fundo do mar vista de dentro da agua. Desenha a tela inteira; o fundo vem da
// profundidade do mundo. (gerado por tools/natural/gen_ocean_shader.py)
in vec3 Position;
out vec2 uv;
void main() {
    uv = Position.xy * 0.5 + 0.5;
    gl_Position = vec4(Position.xy, 0.0, 1.0);
}
