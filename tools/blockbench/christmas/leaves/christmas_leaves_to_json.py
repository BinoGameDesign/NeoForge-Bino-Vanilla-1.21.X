# Christmas+ (14/12): folha decorada da arvore de Natal (modelo do Bino) -> models/block/christmas_leaves.json
#   python3 tools/blockbench/christmas/leaves/christmas_leaves_to_json.py [christmas_leaves_bino.bbmodel]
# - cubo (#all = folha de pinheiro do jogo, cor fixa de pinheiro) + planos fofos (#bushy = spruce_leaves_bushy);
#   no jogo o RoundedLeavesModel arredonda as quinas livres e o FrostModel poe gelo;
# - bolinhas (#ball = textures/block/christmas_ornaments.png, a textura do Bino). Pecas giradas 90/-90 graus em Y
#   (o Minecraft nao aceita) viram caixas retas ja giradas. So entram elementos com "exportar" ligado.
import base64, io, json, os, sys
from PIL import Image
D = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.abspath(os.path.join(D, "../../../.."))
A = os.path.join(ROOT, "christmas/src/main/resources/assets/binoschristmas")
src = sys.argv[1] if len(sys.argv) > 1 else os.path.join(D, "christmas_leaves_bino.bbmodel")
m = json.load(open(src))
RES = m["resolution"]["width"]
K = 16.0 / RES
TEX = {}
for t in m["textures"]:
    TEX[int(t["id"])] = t
names = {0: "all", 1: "bushy"}
ball_id = next(int(t["id"]) for t in m["textures"] if t["name"].startswith("ball"))
names[ball_id] = "ball"
img = Image.open(io.BytesIO(base64.b64decode(TEX[ball_id]["source"].split(",")[1])))
img.save(os.path.join(A, "textures/block/christmas_ornaments.png"))

def r(v): return round(v, 4)
def rot90(e, ang):
    # gira a caixa em volta da origem no eixo Y por +-90 (sem rotacao no JSON); troca as faces de lugar
    ox, oz = e["origin"][0], e["origin"][2]
    def p(x, z):
        dx, dz = x - ox, z - oz
        return (ox - dz, oz + dx) if ang < 0 else (ox + dz, oz - dx)
    a = p(e["from"][0], e["from"][2]); b = p(e["to"][0], e["to"][2])
    frm = [min(a[0], b[0]), e["from"][1], min(a[1], b[1])]
    to = [max(a[0], b[0]), e["to"][1], max(a[1], b[1])]
    remap = ({"west": "north", "north": "east", "east": "south", "south": "west"} if ang < 0 else
             {"west": "south", "south": "east", "east": "north", "north": "west"})
    faces = {remap.get(k, k): v for k, v in e["faces"].items()}
    return frm, to, faces

out = []
for e in m["elements"]:
    if not e.get("export", True): continue
    rot = e.get("rotation", [0, 0, 0])
    frm, to, faces = e["from"], e["to"], e["faces"]
    rotation = None
    if abs(abs(rot[1]) - 90) < 1e-6 and rot[0] == 0 and rot[2] == 0:
        frm, to, faces = rot90(e, rot[1])
    elif any(rot):
        axis = "xyz"[[i for i in range(3) if rot[i]][0]]
        rotation = {"origin": e["origin"], "axis": axis, "angle": rot["xyz".index(axis)], "rescale": False}
    inf = e.get("inflate", 0)
    frm = [r(v - inf) for v in frm]; to = [r(v + inf) for v in to]
    el = {"from": frm, "to": to}
    if e.get("shade") is False: el["shade"] = False
    if rotation: el["rotation"] = rotation
    fo = {}
    for k, f in faces.items():
        if f.get("texture") is None: continue
        d = {"uv": [r(u * K) for u in f["uv"]], "texture": "#" + names[f["texture"]]}
        if "tint" in f and f["tint"] is not None and f["tint"] >= 0: d["tintindex"] = f["tint"]
        if e["name"] == "cubo": d["cullface"] = k
        fo[k] = d
    el["faces"] = fo
    out.append(el)
model = {"parent": "minecraft:block/block", "render_type": "minecraft:cutout_mipped",
         "textures": {"particle": "minecraft:block/spruce_leaves", "all": "minecraft:block/spruce_leaves",
                      "bushy": "minecraft:block/spruce_leaves_bushy", "ball": "binoschristmas:block/christmas_ornaments"},
         "elements": out}
json.dump(model, open(os.path.join(A, "models/block/christmas_leaves.json"), "w"), indent=1)
print(len(out), "elementos")
