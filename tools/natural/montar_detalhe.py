# Natural+: junta as artes editaveis do Bino (natural/art/) na textura que o jogo usa (ocean_detail.png) e copia os
# respingos. Rodar na raiz:  python3 tools/natural/montar_detalhe.py
#   natural/art/ondinhas_relevo.png  (cinza, 256x256, repete nas bordas): claro = alto, escuro = baixo -> a agua "picada"
#   natural/art/espuma_renda.png     (cinza, 256x256, repete nas bordas): branco = linhas da espuma
#   natural/art/respingo_0..3.png    (8x8 ou 16x16, quadros do respingo; 0 = comeco)
# O jogo usa: RG = inclinacao (calculada do relevo), B = relevo, A = espuma.
import numpy as np, shutil
from PIL import Image

ART = 'natural/art/'
OUT = 'natural/src/main/resources/assets/binosnatural/textures/'
h = np.array(Image.open(ART + 'ondinhas_relevo.png').convert('L'), dtype=np.float64) / 255.0
foam = np.array(Image.open(ART + 'espuma_renda.png').convert('L').resize((h.shape[1], h.shape[0])), dtype=np.float64) / 255.0
# suaviza um pouco (o cinza tem so 256 tons; sem isso a inclinacao sai em degraus), repetindo nas bordas
fy, fx = np.meshgrid(np.fft.fftfreq(h.shape[0]), np.fft.fftfreq(h.shape[1]), indexing='ij')
h = np.real(np.fft.ifft2(np.fft.fft2(h) * np.exp(-(fx ** 2 + fy ** 2) * (2 * np.pi * 1.2) ** 2 / 2)))
sx = (np.roll(h, -1, 1) - np.roll(h, 1, 1)) / 2   # repete nas bordas
sz = (np.roll(h, -1, 0) - np.roll(h, 1, 0)) / 2
m = max(np.abs(sx).max(), np.abs(sz).max(), 1e-6)
img = np.stack([sx / m * 0.5 + 0.5, sz / m * 0.5 + 0.5, (h - h.min()) / max(h.max() - h.min(), 1e-6), foam], -1)
Image.fromarray((np.clip(img, 0, 1) * 255).round().astype(np.uint8), 'RGBA').save(OUT + 'environment/ocean_detail.png')
for i in range(6):   # (03/12) 6 quadros
    shutil.copy(ART + f'respingo_{i}.png', OUT + f'particle/sea_spray_{i}.png')
print('ok: ocean_detail.png e sea_spray_0..5.png atualizados')
