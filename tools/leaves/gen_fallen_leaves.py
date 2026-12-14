# Christmas+ (14/12): rascunhos das folhas caidas (bloco) e das folhinhas caindo (particula). Cinza: o jogo pinta
# com a cor da arvore. So cria o que ainda nao existe (pode rodar de novo sem apagar a pintura do Bino).
#   python3 tools/leaves/gen_fallen_leaves.py
import json, math, os, random
from PIL import Image
A = os.path.abspath(os.path.join(os.path.dirname(__file__), "../../christmas/src/main/resources/assets/binoschristmas"))
for d in ("textures/block", "textures/particle", "models/block", "blockstates", "particles"): os.makedirs(os.path.join(A, d), exist_ok=True)

def leaf(im, cx, cy, ang, ln, rnd):
    # folhinha: losango alongado de 3 a 5 px, com um tom por folha
    g = rnd.choice((120, 140, 160, 180, 200))
    ca, sa = math.cos(ang), math.sin(ang)
    for t in range(-ln, ln + 1):
        wdt = 1 if abs(t) < ln - 1 else 0
        for s_ in range(-wdt, wdt + 1):
            x = int(round(cx + ca * t * 0.5 - sa * s_ * 0.5)); y = int(round(cy + sa * t * 0.5 + ca * s_ * 0.5))
            if 0 <= x < im.width and 0 <= y < im.height:
                k = g - (25 if abs(t) == ln else 0)
                im.putpixel((x, y), (k, k, k, 255))

def save(im, path):
    p = os.path.join(A, path)
    if not os.path.exists(p): im.save(p)

# bloco: 4 texturas, cada uma com mais folhas (a de 4 camadas quase cobre o chao)
rnd = random.Random(5)
spots = [(rnd.uniform(1, 15), rnd.uniform(1, 15), rnd.uniform(0, 6.28), rnd.choice((3, 4, 5))) for _ in range(70)]
for n, count in enumerate((12, 26, 44, 70), 1):
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for (x, y, a, l) in spots[:count]: leaf(im, x, y, a, l, random.Random(int(x * 100 + y)))
    save(im, f"textures/block/fallen_leaves_{n}.png")
    p = os.path.join(A, f"models/block/fallen_leaves_{n}.json")
    json.dump({"render_type": "minecraft:cutout_mipped", "ambientocclusion": False,
               "textures": {"leaves": f"binoschristmas:block/fallen_leaves_{n}", "particle": f"binoschristmas:block/fallen_leaves_{n}"},
               "elements": [{"from": [0, 0.25, 0], "to": [16, 0.25, 16], "shade": True,
                             "faces": {"up": {"uv": [0, 0, 16, 16], "texture": "#leaves", "tintindex": 0},
                                       "down": {"uv": [0, 16, 16, 0], "texture": "#leaves", "tintindex": 0}}}]},
              open(p, "w"), indent=2)
rot = {"north": 0, "east": 90, "south": 180, "west": 270}
json.dump({"variants": {f"amount={n},facing={f}": ({"model": f"binoschristmas:block/fallen_leaves_{n}", "y": r} if r else
                                                  {"model": f"binoschristmas:block/fallen_leaves_{n}"})
                        for n in range(1, 5) for f, r in rot.items()}},
          open(os.path.join(A, "blockstates/fallen_leaves.json"), "w"), indent=2)

# particula: 4 folhinhas 8x8 (elipse girada, nervura escura no meio, cabinho)
def big_leaf(ang, a, b, seed):
    rr = random.Random(seed); im = Image.new("RGBA", (8, 8), (0, 0, 0, 0))
    ca, sa = math.cos(ang), math.sin(ang)
    for y in range(8):
        for x in range(8):
            dx, dy = x - 3.5, y - 3.5
            u = dx * ca + dy * sa; v = -dx * sa + dy * ca
            if (u / a) ** 2 + (v / b) ** 2 <= 1:
                g = rr.choice((175, 190, 205)) - (40 if abs(v) < 0.5 else 0) - (25 if (u / a) ** 2 + (v / b) ** 2 > 0.6 else 0)
                im.putpixel((x, y), (g, g, g, 255))
    tx, ty = int(round(3.5 - ca * (a + 0.6))), int(round(3.5 - sa * (a + 0.6)))
    if 0 <= tx < 8 and 0 <= ty < 8: im.putpixel((tx, ty), (110, 110, 110, 255))
    return im
for i in range(4):
    im = big_leaf([0.6, 2.2, 1.3, 2.8][i], [3.3, 3.6, 3.0, 3.5][i], [1.9, 1.6, 2.1, 1.7][i], i)
    save(im, f"textures/particle/falling_leaf_{i}.png")
json.dump({"textures": [f"binoschristmas:falling_leaf_{i}" for i in range(4)]}, open(os.path.join(A, "particles/falling_leaf.json"), "w"), indent=2)
print("ok")
