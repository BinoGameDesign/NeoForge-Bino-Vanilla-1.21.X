# DESLIGADO (10/12): o Bino achou que a casca deixou as copas quadradas; ele vai modelar a folha (tools/leaves/leaves.bbmodel).
# Folhagem "redonda"/fofa (10/12, pedido do Bino): todas as folhas do jogo ganham uma casca maior em volta do cubo,
# com a mesma textura vazada, que quebra o contorno quadrado das arvores. Cada bloco gira sorteado (4 posicoes),
# para a copa nao ficar repetida.
# Vai IGUAL no Christmas+ e no Natural+ (mesmos arquivos em assets/minecraft): com os dois instalados nao ha conflito,
# um so substitui o outro com o mesmo conteudo. O item no inventario continua o do jogo.
# Uso: python3 tools/leaves/gen_bushy_leaves.py
import json, os

MODS = ["christmas/src/main/resources/assets", "natural/src/main/resources/assets"]
SHELL = 2.5   # quanto a casca sai do bloco (px)

def template():
    cube = {"from": [0, 0, 0], "to": [16, 16, 16],
            "faces": {f: {"texture": "#all", "cullface": f, "tintindex": 0} for f in ("north", "south", "east", "west", "up", "down")}}
    s0, s1 = -SHELL, 16 + SHELL
    shell = {"from": [s0, s0, s0], "to": [s1, s1, s1], "shade": True,
             "faces": {f: {"uv": [0, 0, 16, 16], "texture": "#all", "tintindex": 0} for f in ("north", "south", "east", "west", "up", "down")}}
    return {"credit": "Bino's Christmas+/Natural+ - folhagem fofa", "parent": "minecraft:block/block", "render_type": "minecraft:cutout_mipped",
            "ambientocclusion": True, "textures": {"particle": "#all"}, "elements": [cube, shell]}

LEAVES = {  # bloco -> textura
    "oak_leaves": "oak_leaves", "spruce_leaves": "spruce_leaves", "birch_leaves": "birch_leaves",
    "jungle_leaves": "jungle_leaves", "acacia_leaves": "acacia_leaves", "dark_oak_leaves": "dark_oak_leaves",
    "mangrove_leaves": "mangrove_leaves", "cherry_leaves": "cherry_leaves", "azalea_leaves": "azalea_leaves",
    "flowering_azalea_leaves": "flowering_azalea_leaves",
}
for root in MODS:
    if not os.path.isdir(root): continue
    mdir = f"{root}/minecraft/models/block/bushy"
    bdir = f"{root}/minecraft/blockstates"
    os.makedirs(mdir, exist_ok=True); os.makedirs(bdir, exist_ok=True)
    json.dump(template(), open(f"{mdir}/leaves.json", "w"), indent=1)
    for block, tex in LEAVES.items():
        json.dump({"parent": "minecraft:block/bushy/leaves", "textures": {"all": f"minecraft:block/{tex}"}}, open(f"{mdir}/{block}.json", "w"), indent=1)
        model = f"minecraft:block/bushy/{block}"
        json.dump({"variants": {"": [{"model": model}, {"model": model, "y": 90}, {"model": model, "y": 180}, {"model": model, "y": 270}]}},
                  open(f"{bdir}/{block}.json", "w"), indent=1)
    print("ok", root, len(LEAVES), "folhas")
