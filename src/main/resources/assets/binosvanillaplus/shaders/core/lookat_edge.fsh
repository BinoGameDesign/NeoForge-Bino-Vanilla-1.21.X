#version 150
// Silhueta do bloco olhado (01/12): pinta de branco os pixels FORA da mascara que tem a mascara a ate Radius pixels.
uniform sampler2D Mask;
uniform vec2 Px;
uniform float Radius;
in vec2 uv;
out vec4 fragColor;
void main() {
    if (texture(Mask, uv).a > 0.5) discard;   // dentro do bloco: nada
    float best = 0.0;
    for (int i = 0; i < 16; i++) {
        float a = float(i) * 0.39269908;
        vec2 d = vec2(cos(a), sin(a));
        best = max(best, texture(Mask, uv + d * Px * Radius).a);
        best = max(best, texture(Mask, uv + d * Px * Radius * 0.5).a);
    }
    if (best <= 0.5) discard;
    fragColor = vec4(1.0, 1.0, 1.0, 0.95);
}
