# Natural+ (24/12): rascunhos da folhagem 3D (tufos, folhagens, flores, juncos, coberturas do chao) e das particulas dela.
# Cinza = o jogo pinta com a cor do bioma; as coloridas (flores, cogumelos, agulhas...) aparecem como estao.
# So cria o que ainda nao existe: pode rodar de novo sem apagar a pintura do Bino.
#   python3 tools/natural/gen_foliage.py
import json, math, os, random
from PIL import Image, ImageDraw

A = os.path.abspath(os.path.join(os.path.dirname(__file__), "../../natural/src/main/resources/assets/binosnatural"))
BLOCK, PART = os.path.join(A, "textures/block/foliage"), os.path.join(A, "textures/particle")
for d in (BLOCK, PART, os.path.join(A, "particles")): os.makedirs(d, exist_ok=True)

def new(w=16, h=16): return Image.new("RGBA", (w, h), (0, 0, 0, 0))
def save(im, folder, name):
    p = os.path.join(folder, name + ".png")
    if not os.path.exists(p): im.save(p)

# (24/12, v2) Desenho fino: as formas sao feitas 8x maiores e reduzidas para 32 px, com borda dura (sem pixel meio
# transparente) e poucos tons, para continuar com cara de pixel art.
S = 8
class Art:
    def __init__(self, w=32, h=32):
        self.w, self.h, self.im = w, h, Image.new("RGBA", (w * S, h * S), (0, 0, 0, 0))
        self.d = ImageDraw.Draw(self.im)
    def poly(self, pts, c): self.d.polygon([(x * S, y * S) for x, y in pts], fill=tone(c))
    def line(self, pts, w, c): self.d.line([(x * S, y * S) for x, y in pts], fill=tone(c), width=max(1, round(w * S)), joint="curve")
    def dot(self, x, y, r, c): self.d.ellipse([(x - r) * S, (y - r) * S, (x + r) * S, (y + r) * S], fill=tone(c))
    def done(self, cut=0.42, step=9):
        out = new(self.w, self.h); src = self.im.load()
        for y in range(self.h):
            for x in range(self.w):
                px = [src[x * S + i, y * S + j] for i in range(S) for j in range(S)]
                on = [q for q in px if q[3]]
                if len(on) >= cut * S * S:
                    out.putpixel((x, y), tuple(min(255, round(sum(q[k] for q in on) / len(on) / step) * step) for k in range(3)) + (255,))
        return out

def tone(c):
    if not isinstance(c, tuple): c = (c, c, c)
    return tuple(max(0, min(255, int(round(v)))) for v in c[:3]) + (255,)
def k(c, f): return tuple(v * f for v in c) if isinstance(c, tuple) else c * f

G = 150                                   # cinza medio: o jogo multiplica pela cor do bioma (o chao do jogo e' 147)
STEM = (98, 138, 62)

# lamina fina: sai de x0 na base, curva `bend` ate a ponta, afina no caminho e clareia para cima
def blade(a, x0, h, bend, c=G, w=1.35, t0=0.72, t1=1.22):
    n, mid = 9, []
    for i in range(n + 1):
        t = i / n; mid.append((x0 + bend * t ** 1.8, a.h - h * (t - 0.10 * abs(bend) / h * t * t), w * (1 - 0.62 * t) / 2, t))
    for (x, y, r, t), (x2, y2, r2, _) in zip(mid, mid[1:]):
        a.poly([(x - r, y + 0.1), (x + r, y + 0.1), (x2 + r2, y2), (x2 - r2, y2)], k(c, t0 + (t1 - t0) * t))
    return mid[-1][:2]

def tuft(a, seed, n, lo, hi, spread=5, c=G, w=1.35):
    r = random.Random(seed); xs = [a.w * (0.10 + 0.80 * (i + r.random()) / n) for i in range(n)]; r.shuffle(xs)
    for x in xs:
        side = (x - a.w / 2) / (a.w / 2)
        blade(a, x, max(4, (lo + (hi - lo) * r.random()) * (1 - 0.35 * abs(side))), side * spread + r.uniform(-3.2, 3.2), k(c, r.uniform(0.84, 1.10)), w * r.uniform(0.85, 1.1))
    return a

# folha vista de cima: nasce em (x, y), aponta para `ang`; borda escura separa uma folha da outra; teeth = recortes
def leaf(a, x, y, ang, ln, wd, c=G, teeth=0, fat=0.8, veins=True):
    ca, sa = math.cos(ang), math.sin(ang)
    P = lambda u, v: (x + ca * u - sa * v, y + sa * u + ca * v)
    def outline(f):
        up, n = [], 26
        for i in range(n + 1):
            t = i / n; r = wd / 2 * math.sin(math.pi * t ** fat) ** 0.75 * f
            if teeth: r *= 1 - 0.20 * abs(math.sin(t * math.pi * teeth))
            up.append((ln * (0.5 + (t - 0.5) * f), r))
        return up
    for f, m in ((1, 0.66), (0.80, 1.0)):
        o = outline(f)
        a.poly([P(u, -v) for u, v in o] + [P(u, v) for u, v in reversed(o)], k(c, m))
    o = outline(0.80); a.poly([P(u, 0) for u, _ in o] + [P(u, v) for u, v in reversed(o)], k(c, 0.90))   # metade na sombra
    if veins:
        a.line([P(ln * 0.06, 0), P(ln * 0.86, 0)], 0.5, k(c, 1.24))
        for t in (0.28, 0.46, 0.64):
            for s in (-1, 1): a.line([P(ln * t, 0), P(ln * (t + 0.15), s * wd * 0.28)], 0.34, k(c, 1.12))

# ------------------------------------------------------------------ gramas (cinza)
for i, (n, lo, hi) in enumerate(((17, 12, 27), (19, 9, 24), (15, 14, 30), (22, 8, 20), (20, 7, 18), (14, 16, 31))):
    save(tuft(Art(), 100 + i, n, lo, hi).done(), BLOCK, f"grass_{i}")
for i in range(2):                                    # capim fino com espigas
    r = random.Random(200 + i); a = tuft(Art(), 210 + i, 12, 8, 19)
    for x0 in ((7, 14, 20, 25) if i == 0 else (10, 17, 23)):
        x, y = blade(a, x0, r.uniform(25, 29), r.uniform(-4, 4), 158, 0.95)
        for j in range(5): leaf(a, x + (0.4 if j % 2 else -0.4), y + j * 1.5 + 1, -math.pi / 2 + (0.5 if j % 2 else -0.5), 2.6, 1.5, 196 - j * 6, veins=False)
    save(a.done(), BLOCK, f"seed_{i}")
for i in range(3): save(tuft(Art(), 300 + i, 11 + i, 11, 28, spread=9, w=1.0).done(0.36), BLOCK, f"dry_{i}")
save(tuft(Art(), 600, 12, 17, 31, spread=7, w=1.9).done(), BLOCK, "sedge")
save(tuft(Art(), 620, 26, 4, 12, spread=3).done(), BLOCK, "sprout")

# ------------------------------------------------------------------ folhagens (cinza)
for i in range(4):                                    # raminho rasteiro: folhas recortadas em roda
    r = random.Random(500 + i); a = Art(); n = (6, 7, 5, 8)[i]; turn = r.random() * 6.28
    for ring, m in ((1.0, 0.86), (0.66, 1.06)):
        for j in range(n if ring == 1 else n - 2):
            an = turn + ring * 2 + j * 2 * math.pi / (n if ring == 1 else n - 2) + r.uniform(-0.2, 0.2)
            ln = r.uniform(12.5, 15) * ring
            leaf(a, 16 + math.cos(an) * 0.8, 16 + math.sin(an) * 0.8, an, ln, ln * r.uniform(0.58, 0.70), G * m * r.uniform(0.92, 1.08), teeth=4)
    save(a.done(), BLOCK, f"leafy_{i}")
a = Art(); r = random.Random(540)                     # trevos (3 folhinhas, vistos de cima)
for x, y in ((8, 8), (22, 7), (15, 16), (7, 23), (24, 22), (16, 27)):
    t = r.random() * 6.28; m = r.uniform(0.9, 1.12)
    for j in range(3): leaf(a, x, y, t + j * 2.094, 5.4, 5.2, G * m, fat=1.25, veins=False); a.dot(x + math.cos(t + j * 2.094) * 2.4, y + math.sin(t + j * 2.094) * 2.4, 0.8, G * m * 1.22)
save(a.done(), BLOCK, "clovers")
for i in range(2):                                    # folha redonda (centela), com nervuras em leque
    r = random.Random(550 + i); a = Art(); pts = lambda q: [(16 + math.cos(t) * q * (1 - 0.05 * abs(math.sin(t * 6))), 16 + math.sin(t) * q * (1 - 0.05 * abs(math.sin(t * 6))))
                                                           for t in [math.pi / 2 + 0.16 + j * (2 * math.pi - 0.32) / 60 for j in range(61)]] + [(16, 17.5)]
    a.poly(pts(15.4), G * 0.70); a.poly(pts(13.8), G * (1.0 + 0.05 * i)); a.poly([(16 + (x - 16) * 0.62, 16 + (y - 16) * 0.62) for x, y in pts(13.8)], G * 1.08)
    for j in range(9):
        t = math.pi / 2 + 0.55 + j * (2 * math.pi - 1.1) / 8; a.line([(16, 17), (16 + math.cos(t) * 12.4, 16 + math.sin(t) * 12.4)], 0.6, G * 1.28)
    save(a.done(), BLOCK, f"round_{i}")
for i in range(2):                                    # fronde de samambaia (16x32): o arco e' feito no modelo 3D
    a = Art(16, 32); c = G * (1 - 0.06 * i)
    for j in range(15):
        y = 30 - j * 1.95; ln = 7.8 * math.sin(math.pi * min(1, 0.22 + 0.80 * j / 14)) ** 0.8 + 0.8
        for s in (-1, 1): leaf(a, 8, y, -math.pi / 2 + s * (1.12 - 0.02 * j), ln, 2.5, c * (1.06 if (j + i) % 2 else 0.92), veins=False)
    a.line([(8, 32), (8, 2)], 1.2, c * 1.2); save(a.done(0.38), BLOCK, f"frond_{i}")
for i in range(2):                                    # folha larga da selva: inteira e recortada
    a = Art(); leaf(a, 16, 32, -math.pi / 2, 31.5, 25, G, fat=0.62)
    for t in (0.2, 0.34, 0.48, 0.62):
        for s in (-1, 1): a.line([(16, 32 - 31 * t), (16 + s * 11 * math.sin(math.pi * t ** 0.62), 32 - 31 * (t + 0.17))], 0.7, G * 1.18)
    im = a.done()
    if i == 1:
        for y0 in (9, 15, 21):                        # recortes da borda para dentro, como costela-de-adao
            for s in (-1, 1):
                for q in range(6, 16):
                    for w in range(2):
                        x, y = 16 + s * q - (s < 0), y0 - q // 3 + w + 2
                        if 0 <= x < 32: im.putpixel((x, y), (0, 0, 0, 0))
    save(im, BLOCK, f"broad_{i}")
im = new(); [im.putpixel((x, y), tone(G * (1.05 - 0.02 * y) * (0.92 if x % 4 == 0 else 1))) for x in range(16) for y in range(16)]
save(im, BLOCK, "stem")

# ------------------------------------------------------------------ coloridas
def flower(seed, petal, core, spots, shape):
    r = random.Random(seed); a = tuft(Art(), seed, 9, 4, 11, c=STEM, w=1.2)
    for x0, h, b in spots:
        x, y = blade(a, x0, h, b, STEM, 0.95)
        c = k(petal, r.uniform(0.92, 1.05))
        if shape == "daisy":
            for j in range(8): leaf(a, x, y, j * math.pi / 4 + 0.2, 3.5, 1.9, c, veins=False)
            a.dot(x, y, 1.15, core)
        elif shape == "bell":
            for j in (-0.9, 0, 0.9): leaf(a, x, y - 1, math.pi / 2 + j, 4.2, 2.5, c, veins=False)
            a.dot(x, y - 0.6, 0.9, core)
        else:
            for j in range(7):
                for s in (-1, 1): leaf(a, x, y + j * 1.5, -math.pi / 2 + s * 1.0, 1.4 + j * 0.28, 1.5, k(c, 1.12 - 0.05 * j), veins=False)
    return a.done()
SP = [((9, 18, -2), (18, 25, 2), (25, 15, 2)), ((6, 15, 0), (15, 23, -2), (25, 19, 2)), ((10, 21, -2), (21, 17, 2)), ((8, 25, 0), (16, 19, 0), (25, 23, 2)), ((7, 17, -2), (17, 23, 0), (26, 16, 0))]
for name, seed, petal, core, sp, sh in (("flower_white", 700, (240, 240, 232), (236, 190, 60), SP[0], "daisy"), ("flower_yellow", 701, (244, 208, 62), (206, 142, 34), SP[1], "daisy"),
                                        ("flower_blue", 702, (104, 132, 222), (190, 204, 250), SP[2], "bell"), ("flower_violet", 703, (152, 104, 200), (198, 158, 232), SP[3], "spike"),
                                        ("flower_pink", 704, (236, 160, 192), (250, 226, 170), SP[4], "daisy")):
    save(flower(seed, petal, core, sp, sh), BLOCK, name)
for name, c, dots in (("cap_red", (198, 44, 36), True), ("cap_brown", (156, 114, 80), False), ("stalk", (222, 210, 188), False)):   # cogumelos 3D: texturas cheias
    r = random.Random(name); im = new()
    for y in range(16):
        for x in range(16): im.putpixel((x, y), tone(k(c, r.choice((0.94, 1, 1.05)))))
    if dots:
        for x, y in ((2, 3), (9, 2), (13, 7), (5, 8), (10, 12), (2, 13)):
            for dx, dy in ((0, 0), (1, 0), (0, 1), (1, 1)): im.putpixel((x + dx, y + dy), (244, 236, 224, 255))
    save(im, BLOCK, name)
a = Art(); r = random.Random(820)                     # graveto seco do deserto
for x0, h, b in ((15, 25, -9), (16, 28, 6), (15, 19, 13), (16, 17, -14), (15, 13, 2), (16, 22, 1)):
    x, y = blade(a, x0, h, b, (150, 112, 68), 1.2)
    for s in (-1, 1): a.line([((x0 + x) / 2 + b * 0.05, (32 + y) / 2), ((x0 + x) / 2 + s * 4, (32 + y) / 2 - 5)], 0.75, (170, 130, 82))
save(a.done(0.36), BLOCK, "shrub")
a = Art()                                             # suculenta
for an in (-1.45, 1.45, -1.0, 1.0, -0.5, 0.5, 0): leaf(a, 16, 32, -math.pi / 2 + an, 21, 6, (112, 152, 102), veins=False); a.dot(16 + math.sin(an) * 19, 32 - math.cos(an) * 19, 0.9, (186, 118, 112))
save(a.done(), BLOCK, "succulent")
for i in range(2):                                    # juncos (32x64) com taboas marrons
    r = random.Random(840 + i); a = Art(32, 64)
    for _ in range(13): blade(a, r.uniform(4, 28), r.uniform(34, 58), r.uniform(-8, 8), k((118, 150, 72), r.uniform(0.82, 1.08)), 1.8)
    for x0, h in (((9, 55), (20, 60)) if i == 0 else ((15, 59), (24, 50))):
        x, y = blade(a, x0, h, r.uniform(-2, 2), (128, 144, 78), 1.0)
        a.line([(x, y + 4), (x, y + 13)], 2.6, (110, 72, 42)); a.line([(x - 0.5, y + 4.5), (x - 0.5, y + 12.5)], 0.8, (140, 96, 58))
    save(a.done(), BLOCK, f"reed_{i}")

# ------------------------------------------------------------------ coberturas (deitadas no chao, vistas de cima)
a = Art(); r = random.Random(910)                     # musgo e graminha (cinza)
for _ in range(120): x, y = r.gauss(16, 7), r.gauss(16, 7); a.line([(x, y), (x + r.uniform(-2, 2), y + r.uniform(-2, 2))], 1.1, G * r.uniform(0.80, 1.12))
save(a.done(), BLOCK, "cover_moss")
a = Art(); r = random.Random(920)                     # agulhas de pinheiro
for _ in range(60):
    x, y, t = r.uniform(0, 32), r.uniform(0, 32), r.uniform(0, math.pi)
    a.line([(x, y), (x + math.cos(t) * 5.5, y + math.sin(t) * 5.5)], 0.95, r.choice(((126, 84, 46), (104, 68, 38), (146, 104, 58))))
save(a.done(), BLOCK, "cover_needles")
a = Art(); r = random.Random(930)                     # folhas secas
for _ in range(15): leaf(a, r.uniform(4, 28), r.uniform(4, 28), r.random() * 6.28, r.uniform(5, 7.5), 3.8, r.choice(((134, 92, 48), (112, 74, 40), (156, 112, 56), (96, 98, 46))))
save(a.done(), BLOCK, "cover_litter")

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

# confere: textura de tufo tem que encostar no chao (senao flutua) e nada pode sair vazio
SOLID, TOP = ("stem", "stalk", "cap_"), ("cover_", "leafy_", "clovers", "round_")
for f in sorted(os.listdir(BLOCK)):
    im = Image.open(os.path.join(BLOCK, f)).convert("RGBA"); a = im.getchannel("A")
    filled = sum(1 for v in a.tobytes() if v) / (im.width * im.height)
    assert f.startswith(SOLID) or 0.08 < filled < 0.85, f"{f}: {filled:.2f} cheio"
    assert f.startswith(TOP) or any(a.getpixel((x, im.height - 1)) for x in range(im.width)), f"{f}: nao encosta no chao"
    print(f"{f} {im.width}x{im.height} {filled:.2f}")
