# Christmas+/Natural+ (14/12): pegadas por tipo de bicho + rastro do treno. Mesmo estilo das antigas (azul acinzentado
# meio transparente). So cria o que nao existe (nao apaga a pintura do Bino).
#   python3 tools/winter/gen_footprints2.py
import math, os, random
from PIL import Image
ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "../.."))
DIRS = [os.path.join(ROOT, m, "src/main/resources/assets", ns, "textures/winter") for m, ns in (("christmas", "binoschristmas"), ("natural", "binosnatural"))]
C = (120, 140, 165)
def blobs(spec, size=16):
    # spec: lista de elipses (cx, cy, rx, ry)
    im = Image.new("RGBA", (size, size), (0, 0, 0, 0)); r = random.Random(len(spec))
    for y in range(size):
        for x in range(size):
            for (cx, cy, rx, ry) in spec:
                d = ((x + 0.5 - cx) / rx) ** 2 + ((y + 0.5 - cy) / ry) ** 2
                if d <= 1:
                    im.putpixel((x, y), C + (min(170, int(130 + (1 - d) * 40 + r.randint(-4, 4))),)); break
    return im
T = {
    # pata pequena (gato, raposa, coelho): almofada + 4 dedos
    "footprint_paw": blobs([(8, 10, 3, 2.6), (4.5, 5.8, 1.2, 1.5), (7, 4.3, 1.2, 1.5), (9.5, 4.3, 1.2, 1.5), (12, 5.8, 1.2, 1.5)]),
    # pata grande (lobo, urso): igual, mais cheia, com unhas
    "footprint_big_paw": blobs([(8, 10.5, 4, 3.2), (3.5, 5.2, 1.5, 1.9), (6.6, 3.4, 1.5, 1.9), (9.6, 3.4, 1.5, 1.9), (12.6, 5.2, 1.5, 1.9),
                                (3.4, 2.6, 0.6, 0.9), (6.6, 1.0, 0.6, 0.9), (9.6, 1.0, 0.6, 0.9), (12.7, 2.6, 0.6, 0.9)]),
    # passaro (galinha): 3 dedos para a frente e 1 para tras (tracos finos)
    "footprint_bird": None,
    # pezinhos (aranha, creeper): 4 bolinhas
    "footprint_dots": blobs([(4.5, 4.5, 1.6, 1.6), (11.5, 4.5, 1.6, 1.6), (4.5, 11.5, 1.6, 1.6), (11.5, 11.5, 1.6, 1.6)]),
    # casco redondo (cavalo, burro, lhama): ferradura
    "footprint_round_hoof": None,
    # mancha (slime, golem de ferro)
    "footprint_blob": blobs([(8, 8, 6.5, 6), (4, 5, 2.5, 2.5), (12, 11, 2.5, 2.5)]),
    # rastro do patim do treno: faixa com bordinha
    "footprint_runner": None,
}
b = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
for ang in (-35, 0, 35, 180):
    a = math.radians(ang - 90)
    for t in range(0, 13 if ang != 180 else 5):
        x = 8 + math.cos(a) * t * 0.55; y = 11 + math.sin(a) * t * 0.55
        for dx in (0, 1):
            xi, yi = int(x) + dx * 0, int(y)
            if 0 <= xi < 16 and 0 <= yi < 16: b.putpixel((xi, yi), C + (150,))
T["footprint_bird"] = b
h = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
for y in range(16):
    for x in range(16):
        d = ((x + 0.5 - 8) / 6) ** 2 + ((y + 0.5 - 8) / 6.5) ** 2
        if d <= 1 and not (y > 10 and abs(x + 0.5 - 8) < 2.5): h.putpixel((x, y), C + (int(130 + 30 * (d > 0.45)),))
T["footprint_round_hoof"] = h
rn = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
for y in range(16):
    for x in range(16):
        if 3 <= x <= 12: rn.putpixel((x, y), C + ((165 if x in (3, 12) else 120),))
T["footprint_runner"] = rn
for d in DIRS:
    os.makedirs(d, exist_ok=True)
    for name, im in T.items():
        p = os.path.join(d, name + ".png")
        if not os.path.exists(p): im.save(p)
print("ok")
