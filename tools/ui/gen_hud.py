# HUD novo do Bino (30/11). Le os desenhos dele (tools/ui/hud_icones_bino.png: coracao cheio/metade/vazio, gota
# cheia/metade/vazia, coxa cheia/metade/vazia e o termometro) e gera as folhas que o jogo usa em
# assets/binosvanillaplus/textures/gui/hud/:
#   hearts.png   29x24 por celula: colunas cheio, metade, vazio; linhas normal, veneno, wither, congelado, absorcao
#                (as cores diferentes sao o coracao vermelho repintado, como o Bino pediu)
#   carrots.png  29x24: cenoura cheia, metade e perdida (mais escura) - vida da montaria
#   food.png     29x30: 11 quadros (0 = vazio ... 10 = cheio); a parte comida vai escurecendo de cima/direita
#   thirst.png   29x27: 11 quadros; a agua desce de cima para baixo
#   thermo.png   17x29: termometro do Bino (contorno) e, ao lado, so o liquido (o jogo pinta pela temperatura)
#   disk.png / ring.png / arrow.png: circulos lisos (sem degrau de pixel) e a setinha, em alta resolucao
from PIL import Image, ImageDraw
import math, os
SRC = 'tools/ui/hud_icones_bino.png'
OUT = 'src/main/resources/assets/binosvanillaplus/textures/gui/hud/'
os.makedirs(OUT, exist_ok=True)
src = Image.open(SRC).convert('RGBA')
def crop(x, y, w, h): return src.crop((x, y, x + w, y + h))

# ---------------------------------------------------------------- coracoes
RED, DARK = (255, 0, 31), (108, 26, 36)
heart = [crop(2, 4, 29, 24), crop(35, 4, 29, 24), crop(68, 4, 29, 24)]
def recolor(im, full, empty=None):
    o = im.copy(); px = o.load()
    for y in range(o.height):
        for x in range(o.width):
            r, g, b, a = px[x, y]
            if a == 0: continue
            if (r, g, b)[:3] == RED or (r > 200 and g < 60): px[x, y] = full + (a,)
            elif empty is not None and (r, g, b) == DARK: px[x, y] = empty + (a,)
    return o
KINDS = [((255, 0, 31), DARK),            # normal
         ((120, 190, 40), DARK),          # veneno
         ((70, 70, 74), (35, 30, 32)),    # wither
         ((120, 210, 255), DARK),         # congelado
         ((255, 204, 20), DARK),          # absorcao (amarelo)
         ((255, 140, 20), DARK)]          # (01/12) montaria (laranja, no lugar das cenouras)
hs = Image.new('RGBA', (29 * 3, 24 * len(KINDS)), (0, 0, 0, 0))
for j, (f, e) in enumerate(KINDS):
    for i in range(3): hs.alpha_composite(recolor(heart[i], f, e), (29 * i, 24 * j))
hs.save(OUT + 'hearts.png')

# ---------------------------------------------------------------- cenouras (vida da montaria): desenho novo no mesmo tamanho
def carrot(body, shade, leaf, leaf2):
    im = Image.new('RGBA', (29, 24), (0, 0, 0, 0)); d = ImageDraw.Draw(im)
    # corpo na diagonal: ponta embaixo a esquerda, folhas em cima a direita
    d.polygon([(2, 22), (17, 6), (23, 12)], fill=body)
    d.polygon([(2, 22), (17, 6), (19, 8), (4, 21)], fill=shade)
    for (a, b) in [(8, 16), (12, 12), (15, 15), (11, 19)]:   # risquinhos da casca
        d.point((a, b), fill=shade)
    d.polygon([(18, 6), (20, 0), (22, 5)], fill=leaf)
    d.polygon([(21, 7), (28, 3), (24, 10)], fill=leaf2)
    d.polygon([(20, 6), (25, 1), (23, 7)], fill=leaf)
    return im
c_full = carrot((255, 140, 20), (214, 100, 10), (60, 200, 60), (40, 160, 50))
c_lost = carrot((96, 60, 34), (78, 48, 28), (40, 72, 44), (32, 60, 38))
c_half = c_full.copy(); c_half.paste(c_lost.crop((15, 0, 29, 24)), (15, 0))
cs = Image.new('RGBA', (29 * 3, 24), (0, 0, 0, 0))
for i, c in enumerate([c_full, c_half, c_lost]): cs.alpha_composite(c, (29 * i, 0))
cs.save(OUT + 'carrots.png')

# ---------------------------------------------------------------- fome: 11 quadros
ORANGE, BROWN, WHITE, GRAY = (211, 119, 26), (88, 62, 37), (255, 255, 255), (99, 99, 99)
f_full, f_empty = crop(2, 68, 29, 30), crop(68, 68, 29, 30)
meat = [(x, y) for y in range(30) for x in range(29) if f_full.getpixel((x, y))[:3] == ORANGE]
# o que sobra e' o lado de baixo/esquerda (perto do osso): ordena pela diagonal
order = sorted(meat, key=lambda p: p[0] - p[1])
food = Image.new('RGBA', (29 * 11, 30), (0, 0, 0, 0))
for k in range(11):
    if k == 0: food.alpha_composite(f_empty, (0, 0)); continue
    im = f_full.copy(); keep = set(order[:round(len(order) * k / 10)])
    for p in meat:
        if p not in keep: im.putpixel(p, BROWN + (255,))
    food.alpha_composite(im, (29 * k, 0))
food.save(OUT + 'food.png')

# ---------------------------------------------------------------- sede: 11 quadros (nivel da agua)
BLUE, NAVY = (0, 128, 255), (44, 74, 104)
d_full = crop(2, 36, 29, 27)
rows = [y for y in range(27) if any(d_full.getpixel((x, y))[3] for x in range(29))]
top, bot = rows[0], rows[-1]
thirst = Image.new('RGBA', (29 * 11, 27), (0, 0, 0, 0))
for k in range(11):
    im = d_full.copy(); line = bot + 1 - (bot + 1 - top) * k / 10
    for y in range(27):
        for x in range(29):
            if im.getpixel((x, y))[3] and y < line: im.putpixel((x, y), NAVY + (255,))
    thirst.alpha_composite(im, (29 * k, 0))
thirst.save(OUT + 'thirst.png')

# ---------------------------------------------------------------- termometro (contorno do Bino + liquido separado)
t = crop(0, 99, 34, 33)
bb = t.getbbox(); t = t.crop(bb)
frame = Image.new('RGBA', t.size, (0, 0, 0, 0)); fill = Image.new('RGBA', t.size, (0, 0, 0, 0))
W, H = t.size
alpha = lambda x, y: 0 <= x < W and 0 <= y < H and t.getpixel((x, y))[3] > 0
# flood fill do lado de fora para achar o contorno: o contorno e' o componente que toca o fundo de fora
from collections import deque
seen = set(); comps = []
for y in range(H):
    for x in range(W):
        if alpha(x, y) and (x, y) not in seen:
            q = deque([(x, y)]); seen.add((x, y)); comp = []
            while q:
                a, b = q.popleft(); comp.append((a, b))
                for dx, dy in [(1, 0), (-1, 0), (0, 1), (0, -1), (1, 1), (1, -1), (-1, 1), (-1, -1)]:
                    n = (a + dx, b + dy)
                    if alpha(*n) and n not in seen: seen.add(n); q.append(n)
            comps.append(comp)
comps.sort(key=lambda c: min(p[1] for p in c))   # o contorno comeca mais em cima
outline = comps[0]
liquid = [p for c in comps[1:] for p in c]
for p in outline: frame.putpixel(p, (255, 255, 255, 255))
# o liquido vai ate o topo do tubo (o jogo corta pela temperatura): preenche a coluna do tubo por dentro
inner = set(liquid)
ys_top = min(p[1] for p in outline) + 2
col_min = min(p[0] for p in liquid if p[1] == min(q[1] for q in liquid)); col_max = max(p[0] for p in liquid if p[1] == min(q[1] for q in liquid))
for y in range(ys_top, min(q[1] for q in liquid)):
    for x in range(col_min, col_max + 1): inner.add((x, y))
for p in inner: fill.putpixel(p, (255, 255, 255, 255))
th = Image.new('RGBA', (W * 2, H), (0, 0, 0, 0)); th.alpha_composite(frame, (0, 0)); th.alpha_composite(fill, (W, 0))
th.save(OUT + 'thermo.png')
print('thermo', W, H, 'liquido de y', ys_top, 'a', max(p[1] for p in inner))

# ---------------------------------------------------------------- circulos lisos e seta (alta resolucao, cantos suaves)
def smooth(size, fn, ss=4):
    big = Image.new('L', (size * ss, size * ss), 0); px = big.load(); c = size * ss / 2
    for y in range(size * ss):
        for x in range(size * ss):
            if fn((x + 0.5 - c) / c, (y + 0.5 - c) / c): px[x, y] = 255
    a = big.resize((size, size), Image.LANCZOS)
    im = Image.new('RGBA', (size, size), (255, 255, 255, 0)); im.putalpha(a); return im
smooth(128, lambda x, y: x * x + y * y <= 1).save(OUT + 'disk.png')
smooth(256, lambda x, y: 0.55 ** 2 <= x * x + y * y <= 1, 2).save(OUT + 'ring.png')
def tri(x, y):   # seta para a direita
    return x >= -0.55 and abs(y) <= (0.75 - x) * 0.85 and x <= 0.75
smooth(32, tri).save(OUT + 'arrow.png')

# previa
prev = Image.new('RGBA', (360, 140), (70, 120, 50, 255))
prev.alpha_composite(hs, (2, 2)); prev.alpha_composite(cs, (95, 2)); prev.alpha_composite(food, (2, 125 - 30 - 25))
prev.alpha_composite(thirst, (2, 108)); prev.alpha_composite(th, (190, 2))
prev.resize((prev.width * 3, prev.height * 3), Image.NEAREST).save('/tmp/claude-0/hud_prev.png')

# ---------------------------------------------------------------- animacoes dos coracoes (30/11, Piskel do Bino)
# Folhas do Bino em tools/ui/coracao_*.png (quadros de 31x26, em grade, na ordem do Piskel). Gera hearts_anim.png:
# colunas = quadros; linhas = (tipo de coracao) x 6 animacoes: 0 perda (17), 1 ganhar (14), 2 pisca (5),
# 3 batimento (6), 4 regeneracao (9), 5 cheio brilhando (8). Tipos: normal, veneno, wither, congelado, absorcao
# (o vermelho/escuro repintado, como os estaticos; branco e as faiscas ficam iguais).
ANIMS = [('coracao_1_perda.png', 17), ('coracao_4_ganhar.png', 14), ('coracao_2_pisca.png', 5),
         ('coracao_3_batimento.png', 6), ('coracao_5_regeneracao.png', 9), ('coracao_6_cheio.png', 8)]
FW, FH = 31, 26
def frames(path, n):
    im = Image.open('tools/ui/' + path).convert('RGBA'); cols = im.width // FW
    return [im.crop(((i % cols) * FW, (i // cols) * FH, (i % cols) * FW + FW, (i // cols) * FH + FH)) for i in range(n)]
def recolor_exact(im, full, empty):
    o = im.copy(); px = o.load()
    for y in range(o.height):
        for x in range(o.width):
            r, g, b, a = px[x, y]
            if a == 0: continue
            if (r, g, b) == RED: px[x, y] = full + (a,)
            elif (r, g, b) == DARK: px[x, y] = empty + (a,)
    return o
sheet = Image.new('RGBA', (FW * 17, FH * 6 * len(KINDS)), (0, 0, 0, 0))
for k, (f, e) in enumerate(KINDS):
    for a, (path, n) in enumerate(ANIMS):
        for i, fr in enumerate(frames(path, n)):
            sheet.alpha_composite(recolor_exact(fr, f, e), (i * FW, (k * 6 + a) * FH))
sheet.save(OUT + 'hearts_anim.png')
print('hearts_anim', sheet.size)

# ---------------------------------------------------------------- sede animada (30/11, Piskel do Bino)
# tools/ui/sede_anim.png: 11 quadros 31x29 em grade de 3 colunas - 0 = cheia ... 10 = vazia (ao beber, ao contrario).
# tools/ui/sede_pisca.png: 2 quadros (um em cima do outro) - a ultima gotinha piscando quando a sede esta no fim.
# tools/ui/sede_nausea_cores.png: as cores da agua com nausea (agua suja): azul -> verde, azul claro -> verde-limao.
# Gera thirst_anim.png: 13 colunas (11 nivel + 2 pisca) x 2 linhas (normal, nausea).
TW, TH = 31, 29
sa = Image.open('tools/ui/sede_anim.png').convert('RGBA')
sp = Image.open('tools/ui/sede_pisca.png').convert('RGBA')
tframes = [sa.crop(((i % 3) * TW, (i // 3) * TH, (i % 3) * TW + TW, (i // 3) * TH + TH)) for i in range(11)]
tframes += [sp.crop((0, i * TH, TW, i * TH + TH)) for i in range(2)]
NAUSEA = {(0, 128, 255): (114, 163, 55), (0, 188, 255): (208, 246, 51)}
def nausea(im):
    o = im.copy(); px = o.load()
    for y in range(o.height):
        for x in range(o.width):
            r, g, b, a = px[x, y]
            if a and (r, g, b) in NAUSEA: px[x, y] = NAUSEA[(r, g, b)] + (a,)
    return o
ts = Image.new('RGBA', (TW * 13, TH * 2), (0, 0, 0, 0))
for i, fr in enumerate(tframes):
    ts.alpha_composite(fr, (i * TW, 0)); ts.alpha_composite(nausea(fr), (i * TW, TH))
ts.save(OUT + 'thirst_anim.png')
print('thirst_anim', ts.size)

# ---------------------------------------------------------------- fome animada (01/12, Piskel do Bino)
# tools/ui/fome_anim.png: 11 quadros 32x32 em grade de 3 colunas - 0 = cheia (mordidas) ... 10 = so o osso.
# tools/ui/fome_pisca.png: 2 quadros (osso com a sombra / so o osso) - fome no fim.
# tools/ui/fome_farelos.png: 3 quadros (grade 2x2) da 1a mordida com farelos caindo: so os farelos (o que fica fora
#   do desenho) viram uma camada que o jogo poe por cima de qualquer quadro quando a fome desce.
# tools/ui/fome_podre_cores.png: cores da carne podre (efeito Fome): laranja -> verde, brilho -> verde claro.
# Gera food_anim.png: 13 colunas (11 nivel + 2 pisca) x 4 linhas (normal, podre, farelos, farelos podres).
C = 32
fa = Image.open('tools/ui/fome_anim.png').convert('RGBA')
fframes = [fa.crop(((i % 3) * C, (i // 3) * C, (i % 3) * C + C, (i // 3) * C + C)) for i in range(11)]
fp = Image.open('tools/ui/fome_pisca.png').convert('RGBA')
fframes += [fp.crop((0, i * C, C, i * C + C)) for i in range(2)]
fc = Image.open('tools/ui/fome_farelos.png').convert('RGBA')
crumbs = []
for i in range(3):
    fr = fc.crop(((i % 2) * C, (i // 2) * C, (i % 2) * C + C, (i // 2) * C + C))
    o = Image.new('RGBA', (C, C), (0, 0, 0, 0))
    for y in range(C):
        for x in range(C):
            if fr.getpixel((x, y))[3] and not fframes[1].getpixel((x, y))[3]: o.putpixel((x, y), fr.getpixel((x, y)))
    crumbs.append(o)
ROT = {(211, 119, 26): (112, 142, 69), (227, 171, 82): (188, 199, 98)}
def rotten(im):
    o = im.copy(); px = o.load()
    for y in range(o.height):
        for x in range(o.width):
            r, g, b, a = px[x, y]
            if a and (r, g, b) in ROT: px[x, y] = ROT[(r, g, b)] + (a,)
    return o
fs = Image.new('RGBA', (C * 13, C * 4), (0, 0, 0, 0))
for i, fr in enumerate(fframes):
    fs.alpha_composite(fr, (i * C, 0)); fs.alpha_composite(rotten(fr), (i * C, C))
for i, cr in enumerate(crumbs):
    fs.alpha_composite(cr, (i * C, 2 * C)); fs.alpha_composite(rotten(cr), (i * C, 3 * C))
fs.save(OUT + 'food_anim.png')
print('food_anim', fs.size)
