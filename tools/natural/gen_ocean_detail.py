# Natural+ (02/12): gera a textura de detalhe do mar (agua "picada"), repetivel, por FFT (espectro de Phillips,
# o metodo do Tessendorf que o Sea of Thieves usa) - so que calculada uma vez aqui, e nao a cada quadro no jogo.
#   R,G = inclinacao da agua (0,5 = plano)   B = altura   A = ruido da espuma
# Rodar:  python3 tools/natural/gen_ocean_detail.py
import numpy as np
from PIL import Image

N = 256
rng = np.random.default_rng(20261202)
k = np.fft.fftfreq(N) * 2 * np.pi * N / 16.0   # a textura cobre 16 "metros"
kx, kz = np.meshgrid(k, k)
kk = np.sqrt(kx ** 2 + kz ** 2) + 1e-9
wind = np.array([0.8, 0.6]); V = 4.0; L = V * V / 9.81
# (v3) quase sem direcao: agua "picada" por igual, como no SoT (com direcao forte saiam riscos compridos)
ph = np.exp(-1.0 / (kk * L) ** 2) / kk ** 4 * (0.55 + 0.45 * np.abs((kx * wind[0] + kz * wind[1]) / kk))
ph *= np.exp(-(kk * 0.03) ** 2)          # corta o miudo demais
ph[0, 0] = 0
h0 = (rng.normal(size=(N, N)) + 1j * rng.normal(size=(N, N))) * np.sqrt(ph / 2)
h = np.real(np.fft.ifft2(h0))
sx = np.real(np.fft.ifft2(1j * kx * h0)); sz = np.real(np.fft.ifft2(1j * kz * h0))
s = max(np.abs(sx).max(), np.abs(sz).max())
r = np.clip(sx / s * 0.5 + 0.5, 0, 1); g = np.clip(sz / s * 0.5 + 0.5, 0, 1)
b = (h - h.min()) / (h.max() - h.min())
# espuma: onde a agua "aperta" (laplaciano negativo) + um pouco de ruido
lap = np.real(np.fft.ifft2(-(kk ** 2) * h0))
foam = np.clip(-lap / np.abs(lap).max() * 2.5, 0, 1)
noise = np.real(np.fft.ifft2(np.fft.fft2(rng.random((N, N))) * np.exp(-(kk * 0.6) ** 2)))
noise = (noise - noise.min()) / (noise.max() - noise.min())
# (v3) espuma em renda: rede de celulas (bordas de Voronoi, que se repetem) em duas escalas, como espuma do mar
def cells(n, seed, width):
    r = np.random.default_rng(seed)
    pts = (np.stack(np.meshgrid(np.arange(n), np.arange(n)), -1) + r.random((n, n, 2))) * (N / n)
    pts = pts.reshape(-1, 2)
    yy, xx = np.mgrid[0:N, 0:N]
    f1 = np.full((N, N), 1e9); f2 = np.full((N, N), 1e9)
    for px, py in pts:
        dx = np.abs(xx - px); dx = np.minimum(dx, N - dx)
        dy = np.abs(yy - py); dy = np.minimum(dy, N - dy)
        d = np.sqrt(dx * dx + dy * dy)
        f2 = np.where(d < f1, f1, np.minimum(f2, d)); f1 = np.minimum(f1, d)
    e = f2 - f1
    return np.clip(1 - e / width, 0, 1)
lace = np.maximum(cells(7, 7, 7.0) ** 1.5, cells(16, 11, 3.5) ** 1.5 * 0.8)
a = np.clip(lace + foam * 0.15, 0, 1)
img = np.stack([r, g, b, a], -1)
Image.fromarray((img * 255).round().astype(np.uint8), 'RGBA').save(
    'natural/src/main/resources/assets/binosnatural/textures/environment/ocean_detail.png')
print('ok')
