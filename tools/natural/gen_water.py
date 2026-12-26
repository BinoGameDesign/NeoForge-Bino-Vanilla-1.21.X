# Natural+: gera as particulas da agua (respingo, espuma, bolha, folhas, galhos). Nao apaga as ja pintadas.
#   python3 tools/natural/gen_water.py [--force]
import os, random, sys
from PIL import Image

OUT = os.path.abspath(os.path.join(os.path.dirname(__file__), "../../natural/src/main/resources/assets/binosnatural/textures/particle"))


def save(name, size, dots):
    path = os.path.join(OUT, name + ".png")
    if os.path.exists(path) and "--force" not in sys.argv:
        return
    im = Image.new("RGBA", (size, size))
    for (x, y), c in dots.items():
        if 0 <= x < size and 0 <= y < size:
            im.putpixel((x, y), c)
    im.save(path)


def rows(text, colors):
    return {(x, y): colors[ch] for y, line in enumerate(text.split()) for x, ch in enumerate(line) if ch in colors}


# respingo: um punhado de gotas que se espalha e vira nevoa
r = random.Random(7)
drops = [(r.gauss(0, 1), r.gauss(0, 1), r.random()) for _ in range(26)]
for f in range(6):
    dots = {}
    for dx, dy, k in drops:
        if k < f * 0.1:
            continue
        s = 1.2 + f * 0.75
        x, y, a = int(8 + dx * s), int(8 + dy * s), 235 - f * 26
        dots[x, y] = (255, 255, 255, a)
        if k > 0.6 and f < 4:
            dots[x + 1, y] = (226, 240, 250, a - 40)
    save(f"water_spray_{f}", 16, dots)

# espuma: renda clara com furos
for v in range(2):
    r = random.Random(20 + v)
    holes = [(r.uniform(2, 14), r.uniform(2, 14), r.uniform(1.1, 2.6)) for _ in range(9)]
    dots = {}
    for y in range(16):
        for x in range(16):
            d = ((x - 7.5) ** 2 + (y - 7.5) ** 2) ** 0.5 + r.uniform(-1.3, 1.3)
            if d < 7 and all((x - hx) ** 2 + (y - hy) ** 2 > hr * hr for hx, hy, hr in holes):
                dots[x, y] = (255, 255, 255, int(230 - d * 18))
    save(f"water_foam_{v}", 16, dots)

save("water_bubble_0", 8, rows("..aaaa.. .a....a. a.w....a a......a a......a a......a .a....a. ..aaaa..",
                               {"a": (225, 242, 252, 190), "w": (255, 255, 255, 255)}))

# folhas em cinza claro: o jogo pinta com a cor das folhas do bioma
G = {"a": (235, 235, 235, 255), "b": (195, 195, 195, 255), "c": (150, 150, 150, 255)}
for i, t in enumerate(("........ ...aa... ..aaba.. .aabba.. .abbaa.. ..baa... ..c..... .c......",
                       "........ .aa..... .abaa... ..abaa.. ...abaa. ....aba. ......c. ........",
                       "....a... ..a.a.a. ..aabaa. .aabbaa. ..abba.. ...cc... ...c.... ........")):
    save(f"water_leaf_{i}", 8, rows(t, G))

T = {"a": (134, 98, 62, 255), "b": (100, 71, 44, 255)}
for i, t in enumerate(("................ ................ ................ ................ ..........a..... .........a...... "
                       "aab....aa....... ..aabbaaabaa.... ......bb..aabbaa .......bb....... .........b...... ................",
                       "................ ................ ................ ................ ................ ....b........... "
                       ".....b.......... aaaabbaaab...... .......aaabbaaaa ..........b..... ...........b.... ................")):
    save(f"water_twig_{i}", 16, rows(t, T))
