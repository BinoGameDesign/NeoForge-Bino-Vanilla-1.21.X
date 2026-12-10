# Converte um .bbmodel no formato "Java Block/Item" (Blockbench) para o modelo .json de bloco do Minecraft,
# e salva as texturas embutidas em textures/<pasta da textura>/<nome>.png.
# Uso: python3 tools/blockbench/bbmodel_to_block_json.py <arquivo.bbmodel> <pasta assets/<mod>> <nome do modelo>
#   ex.: ... chimney_top.bbmodel christmas/src/main/resources/assets/binoschristmas chimney_top
#        -> models/block/chimney_top.json + textures/block/<texturas>.png
# Cubos com "export": false ficam de fora. Rotacao: um eixo so, multiplos de 22,5 (regra do jogo).
import base64, io, json, os, sys
from PIL import Image

src, assets, name = sys.argv[1:4]
d = json.load(open(src))
ns = os.path.basename(os.path.normpath(assets))
res = d.get("resolution", {"width": 16, "height": 16})
tex = {}
for i, t in enumerate(d["textures"]):
    tn = t["name"].removesuffix(".png")
    folder = t.get("folder") or "block"
    tex[str(i)] = f"{t.get('namespace') or ns}:{folder}/{tn}"
    if t.get("source", "").startswith("data:"):
        im = Image.open(io.BytesIO(base64.b64decode(t["source"].split(",")[1])))
        os.makedirs(f"{assets}/textures/{folder}", exist_ok=True)
        im.save(f"{assets}/textures/{folder}/{tn}.png")
        if t.get("frame_time", 1) > 1 or im.height > im.width:   # textura animada (quadros empilhados)
            json.dump({"animation": {"frametime": max(1, int(t.get("frame_time", 2)))}}, open(f"{assets}/textures/{folder}/{tn}.png.mcmeta", "w"))
elems = []
for e in d["elements"]:
    if e.get("export") is False or e.get("type", "cube") != "cube": continue
    out = {"name": e["name"], "from": e["from"], "to": e["to"]}
    rot = e.get("rotation") or [0, 0, 0]
    ax = [i for i in range(3) if abs(rot[i]) > 1e-6]
    if ax:
        a = ax[0]
        out["rotation"] = {"angle": rot[a], "axis": "xyz"[a], "origin": e.get("origin", [8, 8, 8])}
        if e.get("rescale"): out["rotation"]["rescale"] = True
    if e.get("shade") is False: out["shade"] = False
    if e.get("light_emission", 0) > 0:   # brilho (NeoForge): luzinhas da folha decorada
        out["neoforge_data"] = {"block_light": int(e["light_emission"]), "sky_light": int(e["light_emission"])}
    faces = {}
    for f, fd in e["faces"].items():
        if fd.get("texture") is None: continue
        sx, sy = 16 / res["width"], 16 / res["height"]
        u = fd["uv"]
        face = {"uv": [round(u[0] * sx, 4), round(u[1] * sy, 4), round(u[2] * sx, 4), round(u[3] * sy, 4)], "texture": f"#{fd['texture']}"}
        if fd.get("rotation"): face["rotation"] = fd["rotation"]
        if fd.get("cullface"): face["cullface"] = fd["cullface"]
        if fd.get("tint", -1) >= 0: face["tintindex"] = fd["tint"]
        faces[f] = face
    out["faces"] = faces
    elems.append(out)
model = {"credit": "Bino (Blockbench) - gerado por bbmodel_to_block_json.py", "render_type": "minecraft:cutout", "textures": dict(tex, particle=tex["0"]), "elements": elems}
if d.get("display"): model["display"] = d["display"]
if d.get("ambientocclusion") is False: model["ambientocclusion"] = False
os.makedirs(f"{assets}/models/block", exist_ok=True)
json.dump(model, open(f"{assets}/models/block/{name}.json", "w"), indent=1)
print("ok", f"{assets}/models/block/{name}.json", len(elems), "cubos")
