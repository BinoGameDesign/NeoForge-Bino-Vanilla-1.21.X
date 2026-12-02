# Natural+ (02/12): gera a textura de detalhe do mar (agua "picada"), repetivel, por FFT (espectro de Phillips,
# o metodo do Tessendorf que o Sea of Thieves usa) - so que calculada uma vez aqui, e nao a cada quadro no jogo.
#   R,G = inclinacao da agua (0,5 = plano)   B = altura   A = ruido da espuma
# Rodar:  python3 tools/natural/gen_ocean_detail.py
import numpy as np
from PIL import Image

N = 256
rng = np.random.default_rng(20261202)
k = np.fft.fftfreq(N) * 2 * np.pi * N / 24.0   # a textura cobre 24 "metros"
kx, kz = np.meshgrid(k, k)
kk = np.sqrt(kx ** 2 + kz ** 2) + 1e-9
wind = np.array([0.8, 0.6]); V = 6.0; L = V * V / 9.81
ph = np.exp(-1.0 / (kk * L) ** 2) / kk ** 4 * (np.abs((kx * wind[0] + kz * wind[1]) / kk) ** 2)
ph *= np.exp(-(kk * 0.05) ** 2)          # corta o miudo demais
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
a = np.clip(foam * 0.7 + noise * 0.5 - 0.1, 0, 1)
img = np.stack([r, g, b, a], -1)
Image.fromarray((img * 255).round().astype(np.uint8), 'RGBA').save(
    'natural/src/main/resources/assets/binosnatural/textures/environment/ocean_detail.png')
print('ok')
