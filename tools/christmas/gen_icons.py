# Christmas+ (24/12): icones 32x32 do inventario (lareira, folhas decoradas e cranio do Rudolph), rascunho para o Bino.
#   python3 tools/christmas/gen_icons.py     NAO rodar de novo depois de editar os PNGs.
import os, random, sys
from PIL import Image
OUT = sys.argv[1] if len(sys.argv) > 1 else os.path.join(os.path.dirname(os.path.abspath(__file__)),
                   "../../christmas/src/main/resources/assets/binoschristmas/textures/item")
c = lambda s: tuple(int(s[i:i + 2], 16) for i in (0, 2, 4)) + (255,)
new = lambda: Image.new("RGBA", (32, 32))

def rect(im, x0, y0, x1, y1, col):
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1): im.putpixel((x, y), c(col))
def grid(im, rows, pal, ox=0, oy=0):
    for y, row in enumerate(rows):
        for x, k in enumerate(row):
            if k in pal: im.putpixel((ox + x, oy + y), c(pal[k]))

# ---------- lareira ----------
def fireplace():
    im = new()
    # corpo: contorno, argamassa e tijolos
    rect(im, 2, 9, 29, 27, "3a1512"); rect(im, 3, 9, 28, 27, "a08a80")
    B = [("b5503f", "963a2e", "74281f"), ("a64436", "873228", "68221b"), ("c0604a", "a04434", "7c2e23")]
    r = random.Random(3)
    for i, y in enumerate(range(9, 27, 3)):
        x = 3 if i % 2 else 0
        while x <= 28:
            l, m, d = B[r.randrange(3)]
            for px in range(max(3, x), min(28, x + 4) + 1):
                im.putpixel((px, y), c(l)); im.putpixel((px, y + 1), c(d if px == min(28, x + 4) else m))
            x += 6
    for y in range(9, 27):                              # lado direito na sombra
        for x in (27, 28):
            p = im.getpixel((x, y)); im.putpixel((x, y), tuple(int(v * .8) for v in p[:3]) + (255,))
    # sombra da prateleira
    for x in range(3, 29):
        p = im.getpixel((x, 9)); im.putpixel((x, 9), tuple(int(v * .6) for v in p[:3]) + (255,))
    # boca em arco
    for y, a in ((13, 11), (14, 9), (15, 8)): rect(im, a, y, 31 - a, y, "2a1010")
    rect(im, 8, 16, 23, 27, "2a1010")
    for y, a in ((14, 11), (15, 10)): rect(im, a, y, 31 - a, y, "1a0d0d")
    rect(im, 9, 16, 22, 27, "1a0d0d"); rect(im, 10, 21, 21, 27, "3d1710"); rect(im, 11, 24, 20, 27, "5e2212")
    # pedra-chave
    rect(im, 14, 11, 17, 14, "4a4a4d"); rect(im, 14, 11, 16, 13, "8b8b8c"); rect(im, 14, 11, 16, 11, "a9a9a8")
    # fogo
    grid(im, [
        "......r.....",
        ".....rr.....",
        ".....ror....",
        "..r..roor...",
        "..rr.rooor..",
        ".ror.royor.r",
        ".roorooyoorr",
        "rroooyyyooor",
        "royoyywyyoor",
        "royyywwwyyor"], {"r": "d4340f", "o": "f57a14", "y": "ffc23a", "w": "fff1a8"}, 10, 15)
    # toras e cavaletes
    grid(im, [
        "k.LLlLLLlLLd.k",
        "kEeLlllLLldEek",
        "kEeddddddddEek"], {"k": "2b2b30", "L": "8a5a30", "l": "6b4222", "d": "442813", "E": "d9a566", "e": "a87441"}, 9, 25)
    # base de pedra
    rect(im, 0, 28, 31, 31, "2f2f33"); rect(im, 1, 28, 30, 28, "a9a9a8"); rect(im, 1, 29, 30, 29, "858587"); rect(im, 1, 30, 30, 30, "68686c")
    for x in (10, 21): rect(im, x, 28, x, 30, "4a4a4e")
    for x in (4, 14, 25): rect(im, x, 29, x + 2, 29, "949495")
    rect(im, 12, 28, 19, 28, "d6a070")                  # luz do fogo na pedra
    # prateleira de madeira, com apoios
    for x in (3, 25):
        rect(im, x, 9, x + 3, 12, "2c190b"); rect(im, x + 1, 9, x + 2, 11, "6d4420"); rect(im, x + 1, 9, x + 1, 10, "85562b")
    rect(im, 0, 3, 31, 8, "2c190b"); rect(im, 1, 3, 30, 3, "2c190b")
    rect(im, 1, 4, 30, 4, "b07a41"); rect(im, 1, 5, 30, 5, "95632f"); rect(im, 1, 6, 30, 6, "7d5026"); rect(im, 1, 7, 30, 7, "5d3a1a")
    for a, b, y, k in ((3, 8, 5, "a87039"), (13, 19, 5, "a87039"), (24, 28, 5, "a87039"), (6, 12, 6, "6b431f"), (18, 25, 6, "6b431f"), (1, 2, 4, "c99455"), (9, 13, 4, "c99455")): rect(im, a, y, b, y, k)
    return im

# ---------- folhas de pinheiro decoradas ----------
def leaves():
    im = new(); r = random.Random(11)
    G = ["0f2618", "17382a", "1f4d33", "2c6a40", "43894f", "68ac60"]
    TUFT = [                                            # um galho de pinheiro caindo, 9x7
        "...343...",
        "..34543..",
        ".3435343.",
        "324343423",
        "213232312",
        "1.21212.1",
        "..1.1.1.."]
    # fileiras de baixo para cima: a de cima cobre a de baixo
    rows = [(23, (4, 11, 18)), (20, (1, 8, 15, 21)), (16, (2, 9, 17, 21)), (12, (1, 7, 14, 21)), (8, (1, 10, 18, 21)), (4, (3, 9, 15, 20)), (1, (6, 12, 17))]
    for y in range(4, 28):
        for x in range(4, 28): im.putpixel((x, y), c(G[0]))
    for j, (y, xs) in enumerate(rows):
        for x in xs:
            shade = (x + 4 > 19) + (y > 16)              # luz de cima, da esquerda
            for dy, row in enumerate(TUFT):
                for dx, k in enumerate(row):
                    if k != "." and 0 <= x + dx < 31 and y + dy < 31:
                        im.putpixel((x + dx, y + dy), c(G[max(0, int(k) - shade)]))
    outline(im, "0a1c12")
    BALL = [".hll.", "hwlmm", "lllmd", "lmmmd", ".mdd."]
    P = {"r": dict(w="ffffff", h="ff8a80", l="ee3a3a", m="c81e28", d="8a0f1e"), "g": dict(w="ffffff", h="fff0a0", l="ffd23c", m="e6a51e", d="a8690f"),
         "p": dict(w="ffffff", h="f4f7ff", l="ccd2e2", m="98a0ba", d="636b84")}
    for x, y, k in ((6, 6, "r"), (18, 5, "g"), (12, 13, "p"), (23, 13, "r"), (4, 17, "g"), (19, 21, "g"), (11, 23, "r")):
        for dx in range(-1, 6):                          # contorno escuro em volta da bola
            for dy in range(-1, 6):
                near = any(0 <= dy + b < 5 and 0 <= dx + a < 5 and BALL[dy + b][dx + a] != "." for a, b in ((1, 0), (-1, 0), (0, 1), (0, -1)))
                if near: im.putpixel((x + dx, y + dy), c("0a1c12"))
        grid(im, BALL, P[k], x, y)
        im.putpixel((x + 2, y - 1), c("e8c060"))
    return im

def outline(im, col):
    src = im.copy()
    for y in range(32):
        for x in range(32):
            if src.getpixel((x, y))[3] == 0 and any(0 <= x + a < 32 and 0 <= y + b < 32 and src.getpixel((x + a, y + b))[3] for a, b in ((1, 0), (-1, 0), (0, 1), (0, -1))):
                im.putpixel((x, y), c(col))

# ---------- cranio do Rudolph ----------
def skull():
    im = new()
    half = [                                            # metade esquerda; a direita e espelhada
        "................",
        ".....aa.........",
        ".aa..ab.........",
        ".ab..ab...aa....",
        ".abb.abb..ab....",
        "..ab..ab..ab....",
        "..abb.ab.abb....",
        "...abbabbab.....",
        "...abbbbbbc.....",
        "....abbbbc......",
        ".....abbbc......",
        "......abbcc.....",
        ".......abbc.....",
        "........bbc..123",
        ".........bc12222",
        "......22..122222",
        ".....2332122222x",
        "......34122222x2",
        ".......111112222",
        ".......13kkk1222",
        ".......2kkkkk322",
        ".......2kkkkk322",
        ".......23kkkk322",
        "........23kk3222",
        "........43332222",
        ".........4433222",
        "..........4322rr",
        "..........432rRR",
        "..........433rRR",
        "...........43rRR",
        "............4.rr",
        "................"]
    LP = {"a": "d8c49a", "b": "a98c62", "c": "76583a", "1": "fffaea", "2": "f0e6cb", "3": "cdbb92", "4": "97825c", "k": "140f10", "x": "a8946c", "r": "8a1018", "R": "de2a2a"}
    RP = {**LP, "a": "b89f74", "b": "8c7049", "c": "5f452c", "1": "f0e6cb", "2": "dfd0a9", "3": "b39e74", "4": "7d6a49", "R": "b81a20", "x": "dfd0a9"}
    for y, row in enumerate(half):
        for x, k in enumerate(row):
            if k in LP: im.putpixel((x, y), c(LP[k])); im.putpixel((31 - x, y), c(RP[k]))
    grid(im, ["x..", ".x.", ".xx", "..x"], {"x": "97825c"}, 17, 14)   # rachadura na testa
    grid(im, ["hh.", "hw."], {"h": "ff7a6a", "w": "ffd8cc"}, 14, 27)
    outline(im, "2e2118")
    return im

if __name__ == "__main__":
    for n, f in (("fireplace", fireplace), ("christmas_leaves", leaves), ("rudolph_skull", skull)): f().save(os.path.join(OUT, n + ".png"))
