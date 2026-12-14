# Christmas+ / Natural+ (14/12): folhas "fofas" (pedido do Bino): cubo normal + 3 planos cruzados que saem do bloco.
#   python3 tools/leaves/gen_leaves_bushy.py
# Escreve ARQUIVOS IGUAIS em christmas/ e natural/ (assets/minecraft/...): com os dois mods ligados, o jogo usa um so
# (mesmo caminho, mesmo conteudo), sem conflito.
# Texturas *_bushy.png: rascunho cinza MEU (nao e textura do Minecraft). Pinte por cima; NAO rode de novo depois.
import json, os, random
from PIL import Image

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "../.."))
MODS = ["christmas", "natural"]
LEAVES = ["oak", "birch"]

def plane(name, frm, to, axis, angle, faces):
    return {"__comment": name, "from": frm, "to": to, "shade": False,
            "rotation": {"origin": [8, 8, 8], "axis": axis, "angle": angle, "rescale": False},
            "faces": {f: {"uv": [0, 0, 16, 16], "texture": "#bushy", "tintindex": 0} for f in faces}}

cube = {"from": [0, 0, 0], "to": [16, 16, 16],
        "faces": {f: {"uv": [0, 0, 16, 16], "texture": "#all", "tintindex": 0, "cullface": f}
                  for f in ("down", "up", "north", "south", "west", "east")}}
base = {
    "parent": "minecraft:block/block",
    "textures": {"particle": "#all"},
    "elements": [
        cube,
        # plano em pe ao longo de X, girado 22,5 graus: sai 4 px pelos lados leste/oeste e 2 px em cima/embaixo
        plane("cruzado_1", [-4, -2, 8], [20, 18, 8], "y", 22.5, ("north", "south")),
        # plano em pe ao longo de Z, girado -22,5 graus: sai pelos lados norte/sul
        plane("cruzado_2", [8, -2, -4], [8, 18, 20], "y", -22.5, ("east", "west")),
        # plano deitado, inclinado 45 graus: sai em cima e embaixo, perto das bordas
        plane("deitado", [-4, 8, -4], [20, 8, 20], "x", 45, ("up", "down")),
    ],
}

def placeholder(seed):
    # mancha de folhas com borda irregular e fundo transparente (cinza: o jogo pinta com a cor do bioma)
    random.seed(seed)
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y in range(16):
        for x in range(16):
            d = ((x - 7.5) ** 2 + (y - 7.5) ** 2) ** 0.5
            if d > 7.8 - random.random() * 2.6 or random.random() < 0.18: continue
            g = random.choice((88, 110, 132, 150, 168))
            im.putpixel((x, y), (g, g, g, 255))
    return im

for mod in MODS:
    A = os.path.join(ROOT, mod, "src/main/resources/assets/minecraft")
    for sub in ("models/block", "blockstates", "textures/block"): os.makedirs(os.path.join(A, sub), exist_ok=True)
    json.dump(base, open(os.path.join(A, "models/block/leaves_bushy.json"), "w"), indent=2)
    for i, l in enumerate(LEAVES):
        json.dump({"parent": "minecraft:block/leaves_bushy",
                   "textures": {"all": f"minecraft:block/{l}_leaves", "bushy": f"minecraft:block/{l}_leaves_bushy"}},
                  open(os.path.join(A, f"models/block/{l}_leaves_bushy.json"), "w"), indent=2)
        # 4 giros sorteados por posicao: os planos nao ficam todos iguais lado a lado
        json.dump({"variants": {"": [{"model": f"minecraft:block/{l}_leaves_bushy", "y": r} if r else
                                     {"model": f"minecraft:block/{l}_leaves_bushy"} for r in (0, 90, 180, 270)]}},
                  open(os.path.join(A, f"blockstates/{l}_leaves.json"), "w"), indent=2)
        placeholder(11 + i).save(os.path.join(A, f"textures/block/{l}_leaves_bushy.png"))
print("ok")
