#version 150
in vec3 Position;   // direcao no mundo, a partir da camera
in vec2 UV0;
in vec4 Color;      // vermelho = numero da nuvem, alfa = quanto aparece
uniform mat4 ViewProj;
out vec2 uv;
out vec3 toCloud;
out float amount;
out float seed;
void main() {
    uv = UV0;
    toCloud = Position;
    amount = Color.a;
    seed = Color.r;
    gl_Position = ViewProj * vec4(Position * 100.0, 1.0);
}
