# Variantes das bordas de neve no estilo das do Bino (16/12): 3 bordas e 3 cantos novos, para nao ficar tudo igual.
# Borda: 2 linhas cheias encostadas no bloco de neve, 3a linha com falhas, 4a com montinhos embaixo dos trechos cheios.
# Canto: miolo 2x2 (ou 3x2) + 0 a 2 pontinhos soltos. Cores das do Bino. Nao sobrescreve arquivo ja existente.
import os, random, sys
from PIL import Image
D = sys.argv[1] if len(sys.argv) > 1 else 'christmas/src/main/resources/assets/binoschristmas/textures/snow/'
W, A, B = (255, 255, 255, 255), (238, 249, 255, 255), (227, 245, 255, 255)

def edge(seed):
    r = random.Random(seed)
    im = Image.new('RGBA', (16, 16))
    for x in range(16):
        im.putpixel((x, 0), W); im.putpixel((x, 1), r.choice([W, W, A, B]))
    row2 = [True] * 16
    for _ in range(r.randint(2, 3)):   # falhas na 3a linha
        g, s = r.randint(1, 3), r.randint(0, 15)
        for x in range(s, min(16, s + g)): row2[x] = False
    for x in range(16):
        if row2[x]: im.putpixel((x, 2), r.choice([W, A, A]))
    for _ in range(r.randint(1, 3)):   # montinhos na 4a linha, so embaixo de trecho cheio
        w, s = r.randint(2, 4), r.randint(0, 14)
        for x in range(s, min(16, s + w)):
            if row2[x]: im.putpixel((x, 3), r.choice([A, B]))
    if r.random() < 0.5:   # pontinho solto mais longe
        x = r.randint(1, 14)
        if im.getpixel((x, 3))[3]: im.putpixel((x, 4), B)
    return im

def corner(seed):
    r = random.Random(seed)
    im = Image.new('RGBA', (16, 16))
    w, h = r.choice([(2, 2), (3, 2), (2, 3)])
    for y in range(h):
        for x in range(w): im.putpixel((x, y), W if x + y == 0 else r.choice([A, B]))
    for _ in range(r.randint(0, 2)):
        x, y = r.randint(w, 4), r.randint(h, 4)
        im.putpixel((x, y), B)
    return im

for k, seed in ((1, 11), (2, 23), (3, 47)):
    for name, f in (('edge', edge), ('corner', corner)):
        p = os.path.join(D, f'{name}_mask_{k}.png')
        if not os.path.exists(p): f(seed * (1 if name == 'edge' else 7)).save(p)
