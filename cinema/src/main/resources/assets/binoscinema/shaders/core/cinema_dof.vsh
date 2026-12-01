#version 150

// tela inteira (o quadrado vem em coordenadas -1..1)
in vec3 Position;
out vec2 uv;

void main() {
    gl_Position = vec4(Position.xy, 0.0, 1.0);
    uv = Position.xy * 0.5 + 0.5;
}
