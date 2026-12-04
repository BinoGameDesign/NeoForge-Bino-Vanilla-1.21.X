# Inverno: rascunhos das texturas e arquivos de particulas/sons. Rodar da raiz:
#   python3 tools/winter/gen_winter_art.py christmas/src/main/resources/assets/binoschristmas binoschristmas
# (o sync_winter.py roda de novo para o Natural+). ATENCAO: sobrescreve as texturas; depois que o Bino editar, nao rode.
import json, math, os, random, sys
from PIL import Image, ImageFilter

A, NS = sys.argv[1].rstrip("/") + "/", sys.argv[2]
rnd = random.Random(7)
for d in ("textures/particle", "textures/winter", "particles"): os.makedirs(A + d, exist_ok=True)

def save(im, p): im.save(A + p)

# flocos de neve (8x8): 4 desenhos
FLAKES = [
    [(3, 0), (3, 1), (3, 2), (3, 3), (3, 4), (3, 5), (3, 6), (0, 3), (1, 3), (2, 3), (4, 3), (5, 3), (6, 3), (1, 1), (5, 5), (1, 5), (5, 1)],
    [(3, 2), (4, 3), (3, 4), (2, 3), (3, 3)],
    [(2, 2), (3, 2), (2, 3), (3, 3), (1, 1), (4, 4), (1, 4), (4, 1)],
    [(3, 3), (4, 3), (3, 4), (4, 4)],
]
for i, pts in enumerate(FLAKES):
    im = Image.new("RGBA", (8, 8), (0, 0, 0, 0))
    for x, y in pts: im.putpixel((x, y), (255, 255, 255, 255 if (x, y) in [(3, 3), (4, 4), (3, 4), (4, 3)] else 220))
    save(im, f"textures/particle/snowflake_{i}.png")
json.dump({"textures": [f"{NS}:snowflake_{i}" for i in range(4)]}, open(A + "particles/snowflake.json", "w"), indent=2)

# gelo no vidro (04/12): 5 estados (frost_glass_0..4.png), cada um com 5 pedacos de 16x16 lado a lado (80x16), no
# jeito "CTM compacto": 0 = bordas e cantos de fora, 1 = meio, 2 = bordas de cima/baixo, 3 = bordas dos lados,
# 4 = cantos de dentro. O jogo monta a janela inteira com quartos (8x8) desses pedacos.
THICK = [1.3, 2.2, 3.3, 4.6, 6.2]     # grossura da borda por estado
CORNER = [4.0, 6.0, 8.5, 11.0, 14.0]  # tamanho do gelo nos cantos
def frost_px(x, y, tile, k):
    edges = {0: "tblr", 1: "", 2: "tb", 3: "lr", 4: ""}[tile]
    d = 99.0
    if "t" in edges: d = min(d, y)
    if "b" in edges: d = min(d, 15 - y)
    if "l" in edges: d = min(d, x)
    if "r" in edges: d = min(d, 15 - x)
    v = max(0.0, 1 - d / THICK[k]) if d < 99 else 0.0
    corners = [(0, 0), (15, 0), (0, 15), (15, 15)] if tile in (0, 4) else []
    for cx, cy in corners:
        dc = math.hypot(x - cx, y - cy)
        v = max(v, max(0.0, 1 - dc / CORNER[k]) ** 1.2)
    v += (math.sin((x + y) * 1.7 + k) * math.sin((x - y) * 1.3) * 0.18) * min(1, v * 2)   # galhinhos de gelo
    if tile == 1 and k >= 3: v = max(v, 0.25 if rnd.random() < 0.04 * (k - 2) else 0)   # pontinhos no meio nos ultimos estados
    v += (rnd.random() - 0.5) * 0.2 * min(1, v * 3)
    return v
for k in range(5):
    im = Image.new("RGBA", (80, 16), (0, 0, 0, 0))
    for tile in range(5):
        for y in range(16):
            for x in range(16):
                v = frost_px(x, y, tile, k)
                if v > 0.22: im.putpixel((tile * 16 + x, y), (232, 244, 255, int(min(1, v) * 235)))
    save(im, f"textures/winter/frost_glass_{k}.png")

# pegadas (16x16): bota (sola + salto) e casco (duas metades)
def print_img(shape):
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y in range(16):
        for x in range(16):
            if shape(x, y): im.putpixel((x, y), (120, 140, 165, 150 + rnd.randint(-20, 20)))
    return im
save(print_img(lambda x, y: ((x - 7.5) / 3.2) ** 2 + ((y - 5) / 4.5) ** 2 <= 1 or ((x - 7.5) / 2.6) ** 2 + ((y - 12) / 2.6) ** 2 <= 1), "textures/winter/footprint_boot.png")
save(print_img(lambda x, y: (((x - 5) / 2.4) ** 2 + ((y - 8) / 5.5) ** 2 <= 1 or ((x - 10.5) / 2.4) ** 2 + ((y - 8) / 5.5) ** 2 <= 1)), "textures/winter/footprint_hoof.png")

# gelo nas bordas da tela (256x256)
im = Image.new("RGBA", (256, 256), (0, 0, 0, 0))
for y in range(256):
    for x in range(256):
        de = min(x, y, 255 - x, 255 - y) / 128
        n = (math.sin(x * 0.21) * math.sin(y * 0.17) + math.sin((x + y) * 0.09)) * 0.12 + (rnd.random() - 0.5) * 0.1
        a = max(0, 1 - (de + n) / 0.32)
        if a > 0: im.putpixel((x, y), (225, 238, 255, int(min(1, a) ** 1.5 * 210)))
im = im.filter(ImageFilter.GaussianBlur(1.2))
save(im, "textures/winter/frost_overlay.png")

# icone do frio (11x11): floco de neve azul-claro
im = Image.new("RGBA", (11, 11), (0, 0, 0, 0))
C, D = (210, 236, 255, 255), (120, 180, 230, 255)
for i in range(11):
    im.putpixel((5, i), C); im.putpixel((i, 5), C)
for i in range(1, 10):
    im.putpixel((i, i), D); im.putpixel((i, 10 - i), D)
for p in [(4, 1), (6, 1), (4, 9), (6, 9), (1, 4), (1, 6), (9, 4), (9, 6)]: im.putpixel(p, C)
im.putpixel((5, 5), (255, 255, 255, 255))
save(im, "textures/winter/cold_icon.png")

# sons (por enquanto sons do proprio jogo: troque por .ogg seus em sounds/winter/)
p = A + "sounds.json"
d = json.load(open(p)) if os.path.exists(p) else {}
d["winter.wind"] = {"subtitle": f"subtitles.{NS}.winter.wind", "sounds": [{"name": "minecraft:item.elytra.flying", "type": "event", "pitch": 0.6, "volume": 0.8}]}
d["winter.teeth"] = {"subtitle": f"subtitles.{NS}.winter.teeth", "sounds": [{"name": "minecraft:block.wooden_button.click_on", "type": "event", "pitch": 2.0, "volume": 0.3}]}
json.dump(d, open(p, "w"), indent=2)
for f, wind, teeth in (("en_us", "Wind howls", "Teeth chatter"), ("pt_br", "Vento assobia", "Dentes batendo")):
    p = A + f"lang/{f}.json"
    j = json.load(open(p)) if os.path.exists(p) else {}
    j[f"subtitles.{NS}.winter.wind"] = wind; j[f"subtitles.{NS}.winter.teeth"] = teeth
    os.makedirs(A + "lang", exist_ok=True)
    json.dump(j, open(p, "w"), ensure_ascii=False, indent=2)
print("ok", NS)
