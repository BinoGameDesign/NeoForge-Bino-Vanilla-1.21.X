# Christmas+ / Natural+ (14/12): folhas "fofas" (pedido do Bino): cubo normal + 3 planos cruzados que saem do bloco.
#   python3 tools/leaves/gen_leaves_bushy.py
# Escreve ARQUIVOS IGUAIS em christmas/ e natural/ (assets/minecraft/...): com os dois mods ligados, o jogo usa um so
# (mesmo caminho, mesmo conteudo), sem conflito.
# Texturas *_bushy.png: rascunho MEU (nao e textura do Minecraft), so criado se ainda nao existir: pode rodar de novo.
import json, os, random
from PIL import Image

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "../.."))
MODS = ["christmas", "natural"]
# (nome, tem tint de bioma?, cor do rascunho para as sem tint)
LEAVES = [("oak", True, None), ("spruce", True, None), ("birch", True, None), ("jungle", True, None),
          ("acacia", True, None), ("dark_oak", True, None), ("mangrove", True, None),
          ("cherry", False, [(222, 140, 170), (240, 170, 196), (250, 196, 214), (200, 112, 146)]),
          ("azalea", False, [(86, 112, 40), (102, 132, 48), (120, 150, 58), (70, 94, 34)]),
          ("flowering_azalea", False, [(86, 112, 40), (102, 132, 48), (120, 150, 58), (196, 110, 190)])]
N = 2   # tamanho do "chanfro" das quinas do cubo (px)

def plane(name, frm, to, axis, angle, faces):
    return {"__comment": name, "from": frm, "to": to, "shade": False,
            "rotation": {"origin": [8, 8, 8], "axis": axis, "angle": angle, "rescale": False},
            "faces": {f: {"uv": [0, 0, 16, 16], "texture": "#bushy", "tintindex": 0} for f in faces}}

def boxes(tint):
    # (14/12) cubo com as 12 arestas rebaixadas N px: 3 caixas cruzadas (uma "fina" em cada eixo). As faces de fora
    # (na borda do bloco) somem encostadas em bloco solido (cullface); as rebaixadas ficam sempre. UV automatico
    # (sai da posicao), entao a textura continua igual a do cubo normal.
    t = {"tintindex": 0} if tint else {}
    out = []
    for axis in "xyz":
        frm = [N, N, N]; to = [16 - N, 16 - N, 16 - N]
        i = "xyz".index(axis); frm[i] = 0; to[i] = 16
        faces = {}
        for f, ax in (("west", "x"), ("east", "x"), ("down", "y"), ("up", "y"), ("north", "z"), ("south", "z")):
            faces[f] = dict(texture="#all", **t, **({"cullface": f} if ax == axis else {}))
        out.append({"from": frm, "to": to, "faces": faces})
    return out

def base(tint):
    t = {"tintindex": 0} if tint else {}
    def plane(frm, to, axis, angle, faces):
        return {"from": frm, "to": to, "shade": False,
                "rotation": {"origin": [8, 8, 8], "axis": axis, "angle": angle, "rescale": False},
                "faces": {f: dict(uv=[0, 0, 16, 16], texture="#bushy", **t) for f in faces}}
    return {"parent": "minecraft:block/block", "textures": {"particle": "#all"},
            "elements": boxes(tint) + [
                # plano em pe ao longo de X, girado 22,5 graus: sai 4 px pelos lados leste/oeste e 2 px em cima/embaixo
                plane([-4, -2, 8], [20, 18, 8], "y", 22.5, ("north", "south")),
                # plano em pe ao longo de Z, girado -22,5 graus: sai pelos lados norte/sul
                plane([8, -2, -4], [8, 18, 20], "y", -22.5, ("east", "west")),
                # plano deitado, inclinado 45 graus: sai em cima e embaixo, perto das bordas
                plane([-4, 8, -4], [20, 8, 20], "x", 45, ("up", "down"))]}

def placeholder(seed, pal=None):
    # mancha de folhas com borda irregular e fundo transparente (cinza: o jogo pinta com a cor do bioma)
    random.seed(seed)
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y in range(16):
        for x in range(16):
            d = ((x - 7.5) ** 2 + (y - 7.5) ** 2) ** 0.5
            if d > 7.8 - random.random() * 2.6 or random.random() < 0.18: continue
            if pal: im.putpixel((x, y), random.choice(pal) + (255,))
            else:
                g = random.choice((88, 110, 132, 150, 168))
                im.putpixel((x, y), (g, g, g, 255))
    return im

for mod in MODS:
    A = os.path.join(ROOT, mod, "src/main/resources/assets/minecraft")
    for sub in ("models/block", "blockstates", "textures/block"): os.makedirs(os.path.join(A, sub), exist_ok=True)
    json.dump(base(True), open(os.path.join(A, "models/block/leaves_bushy.json"), "w"), indent=2)
    json.dump(base(False), open(os.path.join(A, "models/block/leaves_bushy_untinted.json"), "w"), indent=2)   # cerejeira, azaleias
    for i, (l, tint, pal) in enumerate(LEAVES):
        json.dump({"parent": "minecraft:block/leaves_bushy" + ("" if tint else "_untinted"),
                   "textures": {"all": f"minecraft:block/{l}_leaves", "bushy": f"minecraft:block/{l}_leaves_bushy"}},
                  open(os.path.join(A, f"models/block/{l}_leaves_bushy.json"), "w"), indent=2)
        # 4 giros sorteados por posicao: os planos nao ficam todos iguais lado a lado
        json.dump({"variants": {"": [{"model": f"minecraft:block/{l}_leaves_bushy", "y": r} if r else
                                     {"model": f"minecraft:block/{l}_leaves_bushy"} for r in (0, 90, 180, 270)]}},
                  open(os.path.join(A, f"blockstates/{l}_leaves.json"), "w"), indent=2)
        tex = os.path.join(A, f"textures/block/{l}_leaves_bushy.png")
        if not os.path.exists(tex): placeholder(11 + i, pal).save(tex)   # nao apaga a pintura do Bino
print("ok")
