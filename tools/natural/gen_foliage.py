# Natural+ (24/12): rascunhos da folhagem 3D (tufos, flores, juncos, coberturas do chao) e das particulas dela.
# Cinza = o jogo pinta com a cor do bioma; as coloridas (flores, cogumelos, agulhas...) aparecem como estao.
# So cria o que ainda nao existe: pode rodar de novo sem apagar a pintura do Bino.
#   python3 tools/natural/gen_foliage.py
import json, math, os, random
from PIL import Image

A = os.path.abspath(os.path.join(os.path.dirname(__file__), "../../natural/src/main/resources/assets/binosnatural"))
BLOCK, PART = os.path.join(A, "textures/block/foliage"), os.path.join(A, "textures/particle")
for d in (BLOCK, PART, os.path.join(A, "particles")): os.makedirs(d, exist_ok=True)

def new(w=16, h=16): return Image.new("RGBA", (w, h), (0, 0, 0, 0))
def clamp(v): return max(0, min(255, int(round(v))))
def gray(v): return (clamp(v),) * 3 + (255,)
def mul(c, k): return tuple(clamp(x * k) for x in c) + (255,)
def put(im, x, y, c):
    if 0 <= x < im.width and 0 <= y < im.height: im.putpixel((x, y), c)
def save(im, folder, name):
    p = os.path.join(folder, name + ".png")
    if not os.path.exists(p): im.save(p)
    return p

# uma lamina: nasce em (x0, embaixo), sobe h pixels e curva `bend` pixels ate a ponta. Escura embaixo, clara na ponta;
# as largas (w=2) tem um lado sombreado e afinam no fim
def blade(im, x0, h, bend, tone=1.0, w=1, color=None):
    out = []
    for i in range(h):
        t = i / max(1, h - 1)
        x, y = int(round(x0 + bend * t * t)), im.height - 1 - i
        k = tone * (0.80 + 0.45 * t)
        for s in range(w if t < 0.72 else 1):
            kk = k * (0.86 if s else 1)
            put(im, x + s, y, mul(color, kk) if color else gray(147 * kk))
        out.append((x, y))
    return out

def tuft(seed, n, hmin, hmax, spread=2.6, wide=0.35):
    r = random.Random(seed); im = new()
    xs = [2 + (11.0 * i / (n - 1)) + r.uniform(-0.6, 0.6) for i in range(n)]
    order = list(range(n)); r.shuffle(order)
    for i in order:
        c = (xs[i] - 7.5) / 7.5                      # laminas do meio mais altas; as de fora abrem para fora
        h = int(round(hmin + (hmax - hmin) * (1 - 0.55 * abs(c)) * r.uniform(0.75, 1)))
        blade(im, xs[i], max(3, h), c * spread + r.uniform(-1.2, 1.2), r.uniform(0.88, 1.10), 2 if r.random() < wide else 1)
    return im

def blob(im, cx, cy, rx, ry, col, r):
    for y in range(im.height):
        for x in range(im.width):
            d = ((x - cx) / rx) ** 2 + ((y - cy) / ry) ** 2
            if d <= 1: put(im, x, y, mul(col, 1.08 - 0.25 * d + r.uniform(-0.05, 0.05)))

STEM = (92, 134, 58)
G = (147, 147, 147)

# ------------------------------------------------------------------ gramas (cinza)
for i, (n, a, b) in enumerate([(8, 5, 12), (9, 5, 11), (7, 6, 13), (10, 4, 9), (8, 4, 10), (6, 7, 14)]):
    save(tuft(100 + i, n, a, b), BLOCK, f"grass_{i}")
for i in range(2):                                    # capim alto com espigas
    r = random.Random(200 + i); im = tuft(210 + i, 6, 5, 11)
    for x0 in ((4, 8, 11) if i == 0 else (5, 10)):
        for (x, y) in blade(im, x0, 15, r.uniform(-2.5, 2.5), 1.02)[-6:]:
            put(im, x, y, gray(196)); put(im, x + (1 if y % 2 else -1), y, gray(172))
    save(im, BLOCK, f"seed_{i}")
for i in range(3):                                    # palha seca: fina, rala e aberta
    save(tuft(300 + i, 6 + i, 5, 13, spread=4.2, wide=0.0), BLOCK, f"dry_{i}")
for i in range(2):                                    # samambaia: talos com folhinhas dos dois lados
    r = random.Random(400 + i); im = new()
    for x0, h, b in ((7, 13, 0.5), (6, 11, -4.5), (9, 11, 4.5), (7, 8, -6), (8, 8, 6)):
        pts = blade(im, x0, h, b, 0.9)
        for j, (x, y) in enumerate(pts[2:-1]):
            ln = 2 if j < len(pts) * 0.55 else 1
            for s in (-1, 1):
                for q in range(1, ln + 1):
                    if (j + (s > 0)) % 2 == 0: put(im, x + s * q, y - (q - 1), gray(158 - 12 * q + r.uniform(-8, 8)))
    save(im, BLOCK, f"fern_{i}")
for i in range(2):                                    # folha larga (selva)
    r = random.Random(500 + i); im = new()
    for cx, cy, rx, ry in (((4, 7, 3.2, 4.4), (11, 6, 3.4, 4.6), (7.5, 10, 3.0, 3.6)) if i == 0 else ((7.5, 5, 3.6, 5.0), (3.5, 10, 2.8, 3.2), (12, 10, 2.8, 3.4))):
        for y in range(int(cy), 16): put(im, int(round(cx + (7.5 - cx) * (y - cy) / (16 - cy))), y, gray(118))
        blob(im, cx, cy, rx, ry, G, r)
        for y in range(int(cy - ry) + 1, int(cy + ry)): put(im, int(cx), y, gray(182))
    save(im, BLOCK, f"broad_{i}")
im = tuft(600, 7, 8, 15, spread=3.6, wide=0.8); save(im, BLOCK, "sedge")
im = new(); r = random.Random(610)                    # trevos
for x0, h in ((3, 5), (7, 7), (11, 6), (14, 4), (5, 3), (9, 4)):
    y = 15 - h
    for yy in range(y + 1, 16): put(im, x0, yy, gray(122))
    for dx, dy in ((0, -1), (-1, 0), (1, 0), (-1, -1), (1, -1), (0, 0)): put(im, x0 + dx, y + dy, gray(r.choice((160, 172, 182))))
save(im, BLOCK, "clover")
im = new(); r = random.Random(620)                    # brotinhos de musgo
for x in range(1, 15):
    if r.random() < 0.8: blade(im, x, r.randint(2, 6), r.uniform(-1, 1), r.uniform(0.9, 1.1))
save(im, BLOCK, "sprout")

# ------------------------------------------------------------------ coloridas
def flower(seed, petal, core, spots, shape):
    r = random.Random(seed); im = tuft(seed, 4, 2, 5)
    im = Image.merge("RGBA", [im.getchannel(c).point(lambda v, k=k: int(v * k / 147)) for c, k in zip("RGB", STEM)] + [im.getchannel("A")])
    for x0, h, b in spots:
        x, y = blade(im, x0, h, b, 0.95, color=STEM)[-1]
        pts = {"daisy": ((-1, 0), (1, 0), (0, -1), (0, 1)), "bell": ((-1, 0), (1, 0), (-1, 1), (1, 1), (0, 1)),
               "spike": ((0, 1), (-1, 2), (1, 2), (0, 3), (-1, 4), (1, 4))}[shape]
        for dx, dy in pts: put(im, x + dx, y + dy, mul(petal, r.uniform(0.86, 1.06)))
        put(im, x, y, mul(core, 1))
    return im
SP = [((4, 9, -1), (9, 12, 1), (12, 7, 1)), ((3, 7, 0), (7, 11, -1), (12, 9, 1)), ((5, 10, -1), (11, 8, 1)), ((4, 12, 0), (8, 9, 0), (12, 11, 1)), ((3, 8, -1), (8, 11, 0), (13, 8, 0))]
for name, seed, petal, core, sp, sh in (("flower_white", 700, (240, 240, 232), (236, 190, 60), SP[0], "daisy"), ("flower_yellow", 701, (244, 208, 62), (206, 142, 34), SP[1], "daisy"),
                                        ("flower_blue", 702, (104, 132, 222), (170, 188, 246), SP[2], "bell"), ("flower_violet", 703, (152, 104, 200), (198, 158, 232), SP[3], "spike"),
                                        ("flower_pink", 704, (236, 160, 192), (250, 226, 170), SP[4], "daisy")):
    save(flower(seed, petal, core, sp, sh), BLOCK, name)
def mushrooms(seed, cap, dots):
    r = random.Random(seed); im = new()
    for cx, h, rr in ((4, 5, 2), (9, 7, 3), (13, 4, 1)):
        for y in range(16 - h, 16): put(im, cx, y, (214, 202, 180, 255))
        for y in range(rr):
            for x in range(-rr + (y == rr - 1), rr + 1 - (y == rr - 1)): put(im, cx + x, 15 - h - y, mul(cap, 1.1 if y else 0.85))
        if dots: put(im, cx - 1, 15 - h - rr + 1, (240, 232, 220, 255)); put(im, cx + 1, 15 - h, (240, 232, 220, 255))
    return im
save(mushrooms(800, (150, 112, 82), False), BLOCK, "mushroom_brown"); save(mushrooms(801, (192, 48, 40), True), BLOCK, "mushroom_red")
r = random.Random(820); im = new()                    # graveto seco do deserto
for x0, h, b in ((7, 12, -4), (8, 13, 3), (7, 9, 6), (8, 8, -7), (7, 6, 1)):
    pts = blade(im, x0, h, b, 0.95, color=(142, 104, 62))
    for (x, y) in pts[4::3]: put(im, x + r.choice((-1, 1)), y - 1, (164, 126, 78, 255))
save(im, BLOCK, "shrub")
im = new(); r = random.Random(830)                    # suculenta
for a in range(-4, 5):
    for t in range(0, 9):
        x, y = 7.5 + math.sin(a * 0.36) * t, 15 - math.cos(a * 0.36) * t
        put(im, int(x), int(y), mul((106, 146, 96) if t < 7 else (178, 122, 112), 0.8 + 0.05 * t + r.uniform(-0.04, 0.04)))
save(im, BLOCK, "succulent")
for i in range(2):                                    # juncos (16x32): folhas compridas e taboas marrons
    r = random.Random(840 + i); im = new(16, 32)
    for x0, h in ((2, 20), (4, 26), (6, 23), (9, 28), (11, 22), (13, 25)):
        blade(im, x0, h - r.randint(0, 4), (x0 - 7.5) * 0.5 + r.uniform(-1, 1), r.uniform(0.85, 1.05), 2 if r.random() < 0.5 else 1, color=(112, 146, 66))
    for x0, h in (((5, 28), (10, 31)) if i == 0 else ((8, 30),)):
        for (x, y) in blade(im, x0, h, r.uniform(-1, 1), 0.95, color=(124, 140, 74))[-9:-2]:
            put(im, x, y, (112, 74, 42, 255)); put(im, x + 1, y, (88, 56, 32, 255))
    save(im, BLOCK, f"reed_{i}")

# ------------------------------------------------------------------ coberturas (deitadas no chao, vistas de cima)
im = new(); r = random.Random(900)                    # tapete de trevos (cinza)
for _ in range(17):
    x, y = r.randint(1, 14), r.randint(1, 14)
    for dx, dy in ((0, -1), (-1, 1), (1, 1), (0, 0)): put(im, x + dx, y + dy, gray(r.choice((150, 164, 178))))
save(im, BLOCK, "cover_clover")
im = new(); r = random.Random(910)                    # musgo e graminha (cinza)
for _ in range(95):
    x, y = r.gauss(7.5, 3.6), r.gauss(7.5, 3.6); put(im, int(x), int(y), gray(r.uniform(122, 170)))
save(im, BLOCK, "cover_moss")
im = new(); r = random.Random(920)                    # agulhas de pinheiro
for _ in range(24):
    x, y, a = r.uniform(0, 16), r.uniform(0, 16), r.uniform(0, math.pi); c = r.choice(((126, 84, 46), (104, 68, 38), (146, 104, 58)))
    for t in range(4): put(im, int(x + math.cos(a) * t), int(y + math.sin(a) * t), c + (255,))
save(im, BLOCK, "cover_needles")
im = new(); r = random.Random(930)                    # folhas secas
for _ in range(9):
    x, y = r.randint(1, 13), r.randint(1, 13); c = r.choice(((134, 92, 48), (112, 74, 40), (156, 112, 56), (96, 98, 46)))
    for dx, dy, k in ((0, 0, 1), (1, 0, 0.9), (0, 1, 0.9), (1, 1, 1.1), (2, 1, 0.8)): put(im, x + dx, y + dy, mul(c, k))
save(im, BLOCK, "cover_litter")

# ------------------------------------------------------------------ particulas
def particle(name, frames):
    for i, f in enumerate(frames): save(f, PART, f"{name}_{i}")
    with open(os.path.join(A, "particles", name + ".json"), "w") as out:
        json.dump({"textures": [f"binosnatural:{name}_{i}" for i in range(len(frames))]}, out, indent=2)
def art(rows, pal):
    im = new(len(rows[0]), len(rows))
    for y, row in enumerate(rows):
        for x, c in enumerate(row):
            if c in pal: im.putpixel((x, y), pal[c])
    return im
W = {"#": (255, 255, 255, 255), "o": (205, 205, 205, 255), ".": (255, 255, 255, 120), "x": (40, 34, 34, 255)}
particle("grass_bit", [art(["        ", "      # ", "     #  ", "    #o  ", "   #o   ", "  #o    ", " o      ", "        "], W),
                       art(["        ", "        ", "  ###   ", " o  ##  ", "      # ", "        ", "        ", "        "], W)])
particle("pollen", [art(["        ", "        ", "   ..   ", "  .##.  ", "  .##.  ", "   ..   ", "        ", "        "], W)])
particle("fluff", [art(["  # #   ", " # # #  ", "  ###   ", "   o    ", "   o    ", "   o    ", "   x    ", "        "], W),
                   art([" #  #   ", "# ## #  ", " ####   ", "  oo    ", "   o    ", "    o   ", "    x   ", "        "], W)])
particle("firefly", [art(["        ", "  ....  ", " ..##.. ", " .####. ", " .####. ", " ..##.. ", "  ....  ", "        "], W)])
particle("butterfly", [art(["##    ##", "###  ###", "#o#xx#o#", "#o#xx#o#", " ##xx## ", " #oxxo# ", " ## x## ", "        "], W),
                       art(["  #  #  ", "  ## ## ", "  #xx#  ", "  #xx#  ", "  oxxo  ", "  #xx#  ", "   xx   ", "        "], W)])

# confere: toda textura de tufo encosta no chao (senao fica flutuando) e tem fundo transparente
for f in sorted(os.listdir(BLOCK)):
    im = Image.open(os.path.join(BLOCK, f)).convert("RGBA"); a = im.getchannel("A")
    filled = sum(1 for v in a.tobytes() if v)
    assert 0.05 < filled / (im.width * im.height) < 0.85, f"{f}: {filled} pixels"
    assert f.startswith("cover_") or any(a.getpixel((x, im.height - 1)) for x in range(im.width)), f"{f}: nao encosta no chao"
print(len(os.listdir(BLOCK)), "texturas em", BLOCK)
