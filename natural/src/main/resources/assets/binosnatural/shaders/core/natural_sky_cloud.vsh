#version 150
in vec3 Position;   // direcao no mundo, a partir da camera
in vec2 UV0;
in vec4 Color;      // alfa = quanto aparece
uniform mat4 ViewProj;
out vec2 uv;
out vec3 toCloud;
out float amount;
void main() {
    uv = UV0;
    toCloud = Position;
    amount = Color.a;
    gl_Position = ViewProj * vec4(Position * 100.0, 1.0);
}
