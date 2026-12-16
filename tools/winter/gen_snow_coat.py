# Neve grudada no jogador (16/12): snow_coat_1..4.png, 64x32 no formato da armadura do jogo.
# Cada estagio contem o anterior (o pixel entra quando o "sorteio" dele fica abaixo do limite do estagio).
# Cabeca, tronco e bracos: neve de cima (topo cheio, laterais de cima para baixo com borda irregular, pontinhos).
# Pernas: neve de baixo (sola cheia, laterais de baixo para cima, pontinhos acima).
import random
from PIL import Image
OUT = 'christmas/src/main/resources/assets/binoschristmas/textures/entity/snow_coat_%d.png'
random.seed(1612)
W, H = 64, 32
# caixas: (u, v, largura, altura, fundura, de_cima)
BOXES = [(0, 0, 8, 8, 8, True), (16, 16, 8, 12, 4, True), (40, 16, 4, 12, 4, True), (0, 16, 4, 12, 4, False)]
NOISE = [[random.random() for _ in range(W)] for _ in range(H)]
COL = [[random.random() for _ in range(W)] for _ in range(H)]
JAG = [random.random() for _ in range(W)]

def faces(u, v, w, h, d):
    yield 'top', u + d, v, w, d
    yield 'bottom', u + d + w, v, w, d
    yield 'side', u, v + d, d, h
    yield 'side', u + d, v + d, w, h
    yield 'side', u + d + w, v + d, d, h
    yield 'side', u + 2 * d + w, v + d, w, h

def color(x, y, edge):
    c = COL[y][x]
    r, g, b = (250, 252, 255) if c > 0.7 else (214, 226, 242) if c < 0.18 else (236, 242, 250)
    return (r, g, b, 175 if edge else 238)

for st in range(1, 5):
    img = Image.new('RGBA', (W, H), (0, 0, 0, 0))
    px = img.load()
    for (u, v, w, h, d, top) in BOXES:
        for kind, fx, fy, fw, fh in faces(u, v, w, h, d):
            for y in range(fy, fy + fh):
                for x in range(fx, fx + fw):
                    n = NOISE[y][x]
                    if kind == ('top' if top else 'bottom'):
                        on = n < 0.25 + st * 0.2          # 45% ... 100%
                        edge = False
                    elif kind in ('top', 'bottom'):
                        on = False; edge = False
                    else:
                        # fileiras a partir de cima (de_cima) ou de baixo (pernas)
                        row = (y - fy) if top else (fy + fh - 1 - y)
                        reach = (st * (1.2 if top else 1.6)) + JAG[x] * 1.6   # ate onde a neve desce/sobe
                        if v == 0: reach = min(2.6, 0.9 + st * 0.45 + JAG[x] * 0.8)   # cabeca: so a testa, nunca os olhos (linha 4)
                        if row < reach - 1: on = n < 0.55 + st * 0.11; edge = False
                        elif row < reach: on = n < 0.5; edge = True
                        else: on = n < 0.012 * st; edge = True                 # pontinhos soltos
                    if on: px[x, y] = color(x, y, edge)
    img.save(OUT % st)
    big = img.resize((W * 8, H * 8), Image.NEAREST)
    bg = Image.new('RGBA', big.size, (60, 70, 90, 255)); bg.alpha_composite(big)
    bg.save('/tmp/snow_coat_preview_%d.png' % st)
print('ok')

# (16/12) snow_dust.png: neve que vai por cima da armadura, repetida pelo mundo (16x16 = 1 bloco).
# Quase toda coberta, com falhas e tons; a forca (alfa) vem do codigo conforme o estagio e o lado da face.
random.seed(77)
d = Image.new('RGBA', (16, 16), (0, 0, 0, 0)); dp = d.load()
for y in range(16):
    for x in range(16):
        n = random.random()
        if n < 0.12: continue
        c = random.random()
        r, g, b = (250, 252, 255) if c > 0.7 else (214, 226, 242) if c < 0.18 else (236, 242, 250)
        dp[x, y] = (r, g, b, 255 if n > 0.3 else 170)
d.save('christmas/src/main/resources/assets/binoschristmas/textures/entity/snow_dust.png')

