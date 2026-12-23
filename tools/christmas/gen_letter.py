# Christmas+ (23/12): textura da Carta do Papai Noel aberta (client/scene/LetterScene), 256x256, rascunho para o Bino.
#   python3 tools/christmas/gen_letter.py     NAO rodar de novo depois de editar o PNG.
# Regioes: frente (0,0) 128x160 | verso (128,0) 128x160 | fita em volta do rolo (0,160) 12x64 | laco (16,160) 28x20
import os, random
from PIL import Image
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)),
                   "../../christmas/src/main/resources/assets/binoschristmas/textures/entity/santa_letter.png")
r = random.Random(24)
W, H = 128, 160
hexa = lambda s: tuple(int(s[i:i + 2], 16) for i in (0, 2, 4)) + (255,)
# paleta do icone do Bino (pergaminho com fita)
LIGHT, PAPER, SHADE, DARK, EDGE, EDGE2 = map(hexa, ("eee6d0", "eee2c4", "dfd3b4", "d6c4a0", "baa884", "a99c81"))
RED, RED2, RED3, GREEN, GREEN2 = map(hexa, ("a81c22", "96191f", "851a1f", "116531", "0c4a24"))
im = Image.new("RGBA", (256, 256), (0, 0, 0, 0))
p = im.load()

# borda gasta: quanto o papel entra em cada lado
def ragged(n):
    out, v = [], 1
    for _ in range(n):
        if r.random() < 0.22: v = max(0, min(2, v + r.choice((-1, 1))))
        out.append(v)
    return out
left, right, top, bottom = ragged(H), ragged(H), ragged(W), ragged(W)
inside = lambda x, y: left[y] <= x < W - right[y] and top[x] <= y < H - bottom[x]

def sheet(ox, back):
    blots = [(r.randrange(W), r.randrange(H), r.randint(7, 20), r.randint(3, 8)) for _ in range(16)]
    for y in range(H):
        for x in range(W):
            if not inside(x, y): continue
            c = SHADE if back else PAPER
            for bx, by, bw, bh in blots:
                if ((x - bx) / bw) ** 2 + ((y - by) / bh) ** 2 < 1: c = (PAPER if by % 2 else DARK) if back else (LIGHT if by % 3 else SHADE)
            d = min(x - left[y], W - 1 - right[y] - x, y - top[x], H - 1 - bottom[x] - y)
            if d == 0: c = EDGE2 if (x + y) % 5 == 0 else EDGE
            elif d == 1: c = DARK
            elif d == 2 and (x * 3 + y) % 4: c = SHADE if not back else DARK
            p[ox + x, y] = c
sheet(0, False)
sheet(128, True)

def art(ox, oy, rows, pal):
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            if ch != ".": p[ox + x, oy + y] = pal[ch]
PAL = {"g": GREEN, "d": GREEN2, "r": RED, "s": RED2, "k": RED3, "h": hexa("d0444a"), "c": LIGHT}
HOLLY = ["....g.........g....",
         "..gggg..rr..gggg..",
         ".gggdgg.hrs.ggdggg.".ljust(19, "."),
         "gggdggg.rrs.gggdggg",
         ".gdggghr.k.hrgggdg.",
         "..gggg.rs...rsggg..",
         "...g...kk...kk.g..."]

# moldura listrada (bengala doce), com o azevinho no alto e o lacre embaixo
X0, Y0, X1, Y1 = 8, 11, W - 9, 141
for x in range(X0, X1 + 1):
    for y in (Y0, Y1): p[x, y] = RED if (x // 3) % 2 else DARK
for y in range(Y0, Y1 + 1):
    for x in (X0, X1): p[x, y] = RED if (y // 3) % 2 else DARK
for x, y in ((X0, Y0), (X1, Y0), (X0, Y1), (X1, Y1)):
    for a in range(-1, 2):
        for b in range(-1, 2): p[x + a, y + b] = RED if abs(a) + abs(b) < 2 else RED3
for x in range(52, 76): p[x, Y0] = PAPER
art(54, 7, HOLLY, PAL)
SEAL = ["...rrrrr....",
        ".rrhhhrrrr..",
        ".rhrrrrrrrs.",
        "rhrrrcrrrrss",
        "rhrrrcrrrrss",
        "rrrcccccrrss",
        "rrrrcccrrrsk",
        "rrrrcrcrrssk",
        ".rrcrrrcrsk.",
        ".rrrrrrrssk.",
        "..srrsssskk.",
        "....skkkk..."]
for x in range(55, 73): p[x, Y1] = PAPER
art(58, 134, SEAL, PAL)
# verso: o raminho verde que aparece na ponta do rolo no icone
art(128 + 98, 26, HOLLY, PAL)

# fita em volta do rolo (dobra clara no meio, bordas escuras)
for y in range(64):
    for x in range(12): p[x, 160 + y] = RED3 if x in (0, 11) else RED2 if x in (1, 10) or (y % 16) == 0 else RED
BOW = ["..rrrr................rrrr..",
       ".rrhhrrr............rrrhhrr.",
       "rrhrrrrrrr........rrrrrrhrrr".ljust(28, "."),
       "rrhrsssrrrrr....rrrrrsssrhrr",
       "rrrsskkssrrrrrrrrrrssskkssrr",
       "rrrskkkkssrrhhrrrssskkkksrrr".ljust(28, "."),
       "rrrsskkssrrhrrrrrrssskkssrrr",
       "rrrrsssrrrrhrrrrsrrrrsssrrrr",
       ".rrrrrrrrssrrrrsssrrrrrrrrr.",
       "..rrrrrss.srrrrss.ssrrrrrr..",
       "...ssss...rrssrr....ssss....",
       ".........rrrs.rrr...........",
       "........rrrs...rrr..........",
       ".......rrrs.....rrr.........",
       "......rrrs.......rrr........",
       "......rrs.........rrs.......",
       ".....rrrs.........rrrs......",
       ".....rrs...........rrs......",
       ".....r.s...........r.s......"]
art(16, 160, [row[:28] for row in BOW], PAL)
im.save(OUT)
