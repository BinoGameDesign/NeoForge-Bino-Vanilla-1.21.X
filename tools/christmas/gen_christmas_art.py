# Christmas+: rascunhos das texturas (pixel art) para o Bino refinar. Rodar da raiz do repo:
#   python3 tools/christmas/gen_christmas_art.py
# ATENCAO: sobrescreve as texturas. Depois que o Bino editar alguma, nao rode de novo (ou apague a linha dela aqui).
import math, os
from PIL import Image

A = "christmas/src/main/resources/assets/binoschristmas/textures/"
for d in ("item", "entity", "misc", "mob_effect"): os.makedirs(A + d, exist_ok=True)
T = (0, 0, 0, 0)

def save(img, path): img.save(A + path); print("ok", path)

# ------------------------------------------------------------------ bengala doce (16x16, segurada como espada)
RED, RED_D, WHITE, WHITE_D, OUT = (214, 32, 44, 255), (150, 18, 30, 255), (250, 246, 240, 255), (214, 206, 200, 255), (70, 12, 18, 255)
cane = Image.new("RGBA", (16, 16), T)
# cabo: diagonal do canto de baixo-esquerdo ate perto do canto de cima-direito; gancho virando para a esquerda
path = [(1, 14), (2, 13), (3, 12), (4, 11), (5, 10), (6, 9), (7, 8), (8, 7), (9, 6), (10, 5), (11, 4)]
hook = [(11, 3), (11, 2), (10, 1), (9, 1), (8, 1), (7, 2), (7, 3), (7, 4)]
pts = path + hook
for i, (x, y) in enumerate(pts):
    stripe = (i // 2) % 2 == 0
    col, dark = (RED, RED_D) if stripe else (WHITE, WHITE_D)
    for dx, dy, c in ((0, 0, col), (1, 0, col), (0, 1, dark), (1, 1, dark)):
        px, py = x + dx, y + dy
        if 0 <= px < 16 and 0 <= py < 16: cane.putpixel((px, py), c)
# contorno escuro
src = cane.copy()
for y in range(16):
    for x in range(16):
        if src.getpixel((x, y))[3]: continue
        if any(0 <= x + a < 16 and 0 <= y + b < 16 and src.getpixel((x + a, y + b))[3] for a, b in ((1, 0), (-1, 0), (0, 1), (0, -1))):
            cane.putpixel((x, y), OUT)
cane.putpixel((9, 2), (255, 255, 255, 255))   # brilho no gancho
save(cane, "item/candy_cane.png")

# ------------------------------------------------------------------ pisca-pisca (item, 16x16): fio enrolado com lampadas
WIRE, WIRE_D = (40, 92, 46, 255), (22, 56, 28, 255)
BULBS = [(255, 46, 46), (46, 226, 80), (60, 128, 255), (255, 206, 44), (255, 132, 28)]
li = Image.new("RGBA", (16, 16), T)
for i in range(64):   # duas voltas de fio (elipse)
    a = i / 64 * math.pi * 4
    r = 5.6 - i / 64 * 1.2
    x, y = 8 + math.cos(a) * r, 8 + math.sin(a) * r * 0.62 + (i / 64 - 0.5) * 3
    li.putpixel((int(round(x)), int(round(y))), WIRE if i % 3 else WIRE_D)
for k in range(7):
    a = k / 7 * math.pi * 4 + 0.4
    r = 5.6 - k / 7 * 1.2
    x, y = int(round(8 + math.cos(a) * r)), int(round(8 + math.sin(a) * r * 0.62 + (k / 7 - 0.5) * 3)) + 1
    c = BULBS[k % 5]
    for dx, dy, kk in ((0, 0, 1.0), (0, 1, 0.75)):
        if 0 <= x + dx < 16 and 0 <= y + dy < 16: li.putpixel((x + dx, y + dy), tuple(int(v * kk) for v in c) + (255,))
    if 0 <= y - 1: li.putpixel((x, y - 1), (255, 255, 255, 255) if k % 2 == 0 else tuple(min(255, v + 80) for v in c) + (255,))
save(li, "item/christmas_lights.png")

# ------------------------------------------------------------------ textura do cabo/no/lampada (16x16) usada no mundo
#   (0-3, 0-3) fio  (4-7, 0-3) no  (8-15, 0-7) lampada branca (a cor vem do codigo)
lt = Image.new("RGBA", (16, 16), T)
for y in range(4):
    for x in range(4):
        lt.putpixel((x, y), WIRE if (x + y) % 3 else WIRE_D)
        lt.putpixel((4 + x, y), (34, 74, 38, 255) if (x + y) % 2 else (52, 110, 58, 255))
for y in range(8):
    for x in range(8):
        k = 1.0 - 0.25 * abs(x - 3.5) / 3.5 - 0.1 * y / 7
        v = int(255 * k)
        lt.putpixel((8 + x, y), (v, v, v, 255))
lt.putpixel((10, 1), (255, 255, 255, 255)); lt.putpixel((11, 1), (255, 255, 255, 255))
save(lt, "entity/lights.png")

# brilho em volta da lampada (32x32, branco com borda suave)
gl = Image.new("RGBA", (32, 32), T)
for y in range(32):
    for x in range(32):
        d = math.hypot(x - 15.5, y - 15.5) / 15.5
        a = max(0.0, 1 - d) ** 2.2
        gl.putpixel((x, y), (255, 255, 255, int(255 * a)))
save(gl, "entity/bulb_glow.png")

# anel da mira (16x16): u = de dentro para fora do anel, mais forte no meio
ring = Image.new("RGBA", (16, 16), T)
for x in range(16):
    t = (x + 0.5) / 16
    a = max(0.0, 1 - abs(t - 0.5) * 2) ** 0.8
    for y in range(16): ring.putpixel((x, y), (255, 255, 255, int(255 * a)))
save(ring, "misc/aim_ring.png")

# icone do efeito (18x18): carinha de biscoito
COOK, COOK_D, ICING = (184, 105, 46, 255), (130, 70, 30, 255), (255, 250, 240, 255)
ic = Image.new("RGBA", (18, 18), T)
for y in range(18):
    for x in range(18):
        d = math.hypot(x - 8.5, y - 8.5)
        if d < 7.6: ic.putpixel((x, y), COOK if d < 6.6 else COOK_D)
for x, y in ((6, 6), (11, 6)): ic.putpixel((x, y), (40, 20, 10, 255)); ic.putpixel((x, y + 1), (40, 20, 10, 255))
for x in range(6, 12): ic.putpixel((x, 11 + (1 if 7 <= x <= 10 else 0)), ICING)
for a in range(0, 360, 30):
    x, y = 8.5 + math.cos(math.radians(a)) * 6.9, 8.5 + math.sin(math.radians(a)) * 6.9
    ic.putpixel((int(x), int(y)), ICING)
save(ic, "mob_effect/gingerbread.png")
