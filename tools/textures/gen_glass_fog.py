# Texturas proprias do vidro embacado (15/12): neblina (5 pedacos ligados, como o gelo), gotas escorrendo (8 quadros)
# e a mancha do bafo. Uso: python3 tools/textures/gen_glass_fog.py <pasta textures/winter>
import sys, random, math
from PIL import Image
out = sys.argv[1]
random.seed(42)
FOG = (226, 233, 240)

def fog_piece(kind):
    im = Image.new('RGBA', (16, 16))
    for y in range(16):
        for x in range(16):
            dl, dr, dt, db = x, 15 - x, y, 15 - y
            if kind == 0: d = min(dl, dr, dt, db)          # janela sozinha: borda em volta
            elif kind == 1: d = 99                          # meio
            elif kind == 2: d = min(dt, db)                 # borda em cima/embaixo
            elif kind == 3: d = min(dl, dr)                 # borda dos lados
            else: d = min(max(dl, dt) if False else 99, 99) # canto de dentro: so os pontinhos dos cantos
            if kind == 4: d = min(math.hypot(min(dl, dr), min(dt, db)), 99)
            a = 70 + random.randint(-12, 12)
            if d < 4: a += int((4 - d) * 22)
            if random.random() < 0.06: a += 25
            v = random.randint(-6, 4)
            im.putpixel((x, y), (FOG[0] + v, FOG[1] + v, min(255, FOG[2] + v), max(0, min(200, a))))
    return im

sheet = Image.new('RGBA', (80, 16))
for k in range(5): sheet.paste(fog_piece(k), (k * 16, 0))
sheet.save(f'{out}/glass_fog.png')

# gotas: 8 quadros de 16x16 um embaixo do outro; cada gota desce 2 px por quadro deixando um risco mais claro
FR = 8
drops = [(random.randint(1, 14), random.randint(0, 15), random.choice([1, 1, 2])) for _ in range(6)]
strip = Image.new('RGBA', (16, 16 * FR))
for f in range(FR):
    for (x, y0, speed) in drops:
        y = (y0 + f * 2 * speed) % 16
        for t in range(1, 6):   # risco acima da gota
            ty = y - t
            if ty < 0: continue
            strip.putpixel((x, f * 16 + ty), (200, 222, 240, max(0, 70 - t * 12)))
        strip.putpixel((x, f * 16 + y), (236, 246, 255, 220))
        if y + 1 < 16: strip.putpixel((x, f * 16 + y + 1), (150, 185, 215, 200))   # sombrinha embaixo
strip.save(f'{out}/glass_drops.png')

# bafo: mancha redonda e macia
im = Image.new('RGBA', (16, 16))
for y in range(16):
    for x in range(16):
        r = math.hypot(x - 7.5, y - 7.5) / 7.5 + random.uniform(-0.08, 0.08)
        a = int(max(0, 1 - r) ** 0.8 * 170)
        im.putpixel((x, y), (232, 238, 244, a))
im.save(f'{out}/breath_fog.png')
