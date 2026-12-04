# Christmas+: copia os .bbmodel que o jogo le DIRETO para assets/binoschristmas/bbmodel/ e tira deles o que precisa:
#   - a textura de dentro do .bbmodel (a que o Bino pintou no Blockbench) -> textures/<pasta>/<nome>.png
#   - itens 3D (<nome>_3d): models/item/<nome>_3d.json com "parent: builtin/entity" e a posicao (aba Display do Blockbench;
#     no formato Modded Entity nao tem Display, entao usa a posicao padrao daqui de baixo)
# Rodar da raiz depois de salvar no Blockbench:  python3 tools/blockbench/christmas/sync_bbmodels.py
import base64, json, os, shutil
SRC = "tools/blockbench/christmas"
A = "christmas/src/main/resources/assets/binoschristmas"
MODELS = ["candy_cane_3d", "christmas_lights_3d", "lights_knot", "candy_ball"]
# posicao padrao para itens feitos como Modded Entity (centro do modelo = meio do bloco)
ENTITY_DISPLAY = {
    "thirdperson_righthand": {"rotation": [0, 90, 0], "translation": [0, 2, 1], "scale": [0.55, 0.55, 0.55]},
    "thirdperson_lefthand": {"rotation": [0, -90, 0], "translation": [0, 2, 1], "scale": [0.55, 0.55, 0.55]},
    "firstperson_righthand": {"rotation": [0, -90, 20], "translation": [1.5, 3, 1], "scale": [0.6, 0.6, 0.6]},
    "firstperson_lefthand": {"rotation": [0, 90, -20], "translation": [1.5, 3, 1], "scale": [0.6, 0.6, 0.6]},
    "ground": {"translation": [0, 2, 0], "scale": [0.45, 0.45, 0.45]},
    "head": {"translation": [0, 13, 7]},
    "fixed": {"scale": [0.7, 0.7, 0.7]},
}
os.makedirs(A + "/bbmodel", exist_ok=True)
for n in MODELS:
    p = f"{SRC}/{n}.bbmodel"
    if not os.path.exists(p): print("falta", p); continue
    shutil.copy(p, f"{A}/bbmodel/{n}.bbmodel")
    m = json.load(open(p))
    for t in m.get("textures", []):
        src = t.get("source", "")
        if not src.startswith("data:image/png;base64,"): continue
        ns = t.get("namespace") or "binoschristmas"
        if ns != "binoschristmas": continue
        name = t["name"][:-4] if t["name"].endswith(".png") else t["name"]
        out = f"{A}/textures/{t.get('folder') or 'entity'}/{name.lower()}.png"
        os.makedirs(os.path.dirname(out), exist_ok=True)
        open(out, "wb").write(base64.b64decode(src.split(",", 1)[1]))
        print("  textura", out)
    if n.endswith("_3d"):
        disp = m.get("display") or ENTITY_DISPLAY
        json.dump({"parent": "builtin/entity", "display": disp}, open(f"{A}/models/item/{n}.json", "w"), indent=1)
    print("ok", n)
