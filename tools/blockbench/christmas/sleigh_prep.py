# Christmas+ (08/12): prepara o TRENO NOVO do Bino para o jogo.
#   - tira cubos repetidos no mesmo lugar (copias exatas; fica a que esta na porta);
#   - portas: grupos door_r / door_l com a dobradica na frente (giram para fora);
#   - bau: tampa num grupo proprio (chest_lid) com a dobradica atras, fechadura junto da tampa;
#   - box UV de cada cubo unico e textura pintada (madeira vermelha laqueada, dourado, bancos de veludo, bau de madeira);
#   - animacoes: door_open, door_close, chest_open, chest_close.
# Uso: python3 tools/blockbench/christmas/sleigh_prep.py <sleigh do Bino> [saida]
import base64, io, json, math, random, subprocess, sys, uuid
from PIL import Image

src = sys.argv[1]
dst = sys.argv[2] if len(sys.argv) > 2 else "tools/blockbench/christmas/sleigh.bbmodel"
d = json.load(open(src))
G = {g["uuid"]: g for g in d["groups"]}
E = {e["uuid"]: e for e in d["elements"]}
def U(): return str(uuid.uuid4())

def nodes(n, parent=None, out=None):
    out = [] if out is None else out
    if isinstance(n, str): return out
    out.append((n, parent))
    for c in n["children"]: nodes(c, n, out)
    return out
ALL = [x for r in d["outliner"] for x in nodes(r)]
def gnode(name): return next(n for n, p in ALL if G[n["uuid"]]["name"] == name)

# 1) repetidos: chave = geometria; prefere quem esta num grupo de porta
def key(e): return json.dumps([e["from"], e["to"], e.get("rotation"), e.get("origin"), e.get("inflate")])
owner = {}
for n, p in ALL:
    for c in n["children"]:
        if isinstance(c, str): owner[c] = G[n["uuid"]]["name"]
best = {}
for e in d["elements"]:
    k = key(e)
    if k not in best or owner[e["uuid"]].startswith("porta"): best[k] = e["uuid"]
drop = {e["uuid"] for e in d["elements"] if best[key(e)] != e["uuid"]}
for n, p in ALL: n["children"] = [c for c in n["children"] if not (isinstance(c, str) and c in drop)]
d["elements"] = [e for e in d["elements"] if e["uuid"] not in drop]
print("repetidos tirados:", len(drop))

# 2) portas (dobradica na frente da porta, eixo vertical)
for old, new, x in (("porta", "door_r", -9.3), ("porta 2", "door_l", 9.3)):
    g = G[gnode(old)["uuid"]]; g["name"] = new; g["origin"] = [x, 10, -4]; g["rotation"] = [0, 0, 0]

# 3) tampa do bau
cn = gnode("chest")
lid_ids = [c for c in cn["children"] if isinstance(c, str) and (E[c]["from"][1] >= 11 - 1e-6 or (E[c]["name"] == "lock" and E[c]["from"][2] > 15))]
lid = {"name": "chest_lid", "uuid": U(), "export": True, "origin": [0, 11, 10.25], "rotation": [0, 0, 0], "color": 0, "isOpen": True, "visibility": True}
d["groups"].append(lid); G[lid["uuid"]] = lid
cn["children"] = [c for c in cn["children"] if c not in lid_ids] + [{"uuid": lid["uuid"], "isOpen": True, "children": lid_ids}]
for g in d["groups"]: g["name"] = g["name"].replace(" ", "_")

# 4) textura vazia -> layout unico pelo box_uv_fix -> pinta
blank = Image.new("RGBA", (256, 128), (0, 0, 0, 0)); b = io.BytesIO(); blank.save(b, "PNG")
d["textures"] = [{"name": "sleigh", "path": "", "folder": "entity", "namespace": "binoschristmas", "id": "0", "width": 256, "height": 128,
                  "uv_width": 256, "uv_height": 128, "particle": True, "render_mode": "default", "render_sides": "auto", "visible": True,
                  "internal": True, "saved": True, "uuid": U(), "source": "data:image/png;base64," + base64.b64encode(b.getvalue()).decode()}]
d["animations"] = []
json.dump(d, open(dst, "w"))
subprocess.run([sys.executable, "tools/blockbench/box_uv_fix.py", dst, dst, "256", "128"], check=True, stdout=subprocess.DEVNULL)
d = json.load(open(dst)); G = {g["uuid"]: g for g in d["groups"]}; E = {e["uuid"]: e for e in d["elements"]}

RED, RED_D, RED_L = (176, 28, 36), (120, 16, 24), (212, 58, 60)
GOLD, GOLD_D, GOLD_L = (222, 172, 52), (160, 112, 28), (255, 226, 120)
VEL, VEL_L = (126, 22, 38), (158, 40, 56)
WOOD, WOOD_D = (122, 80, 46), (88, 56, 32)
IRON = (54, 52, 58)
def mat(e):
    n = e["name"]
    if n.startswith(("runner", "curl", "tail", "rail", "dash_trim", "bell")): return "gold"
    if n.startswith("strut"): return "iron"
    if n.startswith(("pole", "yoke")): return "wood"
    if n.startswith("seat"): return "velvet"
    if n.startswith("chest"): return "chest"
    if n.startswith("lock"): return "gold"
    if n.startswith("floor"): return "floor"
    return "red"
tex = Image.new("RGBA", (256, 128), (0, 0, 0, 0)); px = tex.load(); random.seed(9)
def nz(c, a=5): return tuple(max(0, min(255, int(v + random.randint(-a, a)))) for v in c) + (255,)
for e in d["elements"]:
    m = mat(e)
    for f, fd in e["faces"].items():
        u0, v0, u1, v1 = fd["uv"]
        x0, x1, y0, y1 = int(min(u0, u1)), int(max(u0, u1)), int(min(v0, v1)), int(max(v0, v1))
        W, H = x1 - x0, y1 - y0
        for j in range(H):
            for i in range(W):
                edge = i in (0, W - 1) or j in (0, H - 1)
                if m == "gold":
                    c = GOLD_L if j == 0 or (f == "up") else (GOLD_D if j == H - 1 else GOLD)
                    if (i + j) % 7 == 0: c = GOLD_L
                elif m == "iron": c = IRON
                elif m == "wood":
                    c = WOOD_D if (j % 3 == 0 if W > H else i % 3 == 0) else WOOD
                elif m == "velvet":
                    c = VEL_L if f == "up" else VEL
                    if f == "up" and (i % 4 == 2 and j % 4 == 2): c = GOLD   # botoes do estofado
                elif m == "chest":
                    c = WOOD_D if j % 3 == 0 else WOOD
                    if edge: c = IRON
                elif m == "floor":
                    c = WOOD_D if (i % 4 == 0) else WOOD
                else:   # vermelho laqueado com friso dourado na borda e um arabesco
                    c = RED if j > 0 else RED_L
                    if edge and W > 3 and H > 3: c = GOLD
                    elif W > 6 and H > 4 and f in ("east", "west", "north", "south"):
                        cx, cy = (W - 1) / 2, (H - 1) / 2
                        r = math.hypot((i - cx) / max(1, cx), (j - cy) / max(1, cy))
                        if 0.55 < r < 0.7: c = GOLD_D
                    if j == H - 1: c = RED_D
                px[x0 + i, y0 + j] = nz(c, 4)
b = io.BytesIO(); tex.save(b, "PNG")
d["textures"][0]["source"] = "data:image/png;base64," + base64.b64encode(b.getvalue()).decode()
tex.save(dst.replace(".bbmodel", ".png"))

# 5) animacoes (convencao do Blockbench). porta direita gira -100 em Y (para fora), esquerda +100; tampa -95 em X
BY = {g["name"]: g["uuid"] for g in d["groups"]}
def kf(t, v): return {"channel": "rotation", "data_points": [{"x": str(v[0]), "y": str(v[1]), "z": str(v[2])}], "uuid": U(), "time": t, "color": -1, "interpolation": "catmullrom"}
def anim(name, length, tracks):
    return {"uuid": U(), "name": "animation.sleigh." + name, "loop": "hold", "override": False, "length": length, "snapping": 20,
            "selected": False, "anim_time_update": "", "blend_weight": "", "start_delay": "", "loop_delay": "",
            "animators": {BY[b]: {"name": b, "type": "bone", "keyframes": [kf(t, v) for t, v in pts]} for b, pts in tracks.items()}}
DR, DL, LID = (0, -100, 0), (0, 100, 0), (-95, 0, 0)
Z = (0, 0, 0)
d["animations"] = [
    anim("door_open", 0.5, {"door_r": [(0, Z), (0.35, (0, -106, 0)), (0.5, DR)], "door_l": [(0, Z), (0.35, (0, 106, 0)), (0.5, DL)]}),
    anim("door_close", 0.4, {"door_r": [(0, DR), (0.3, (0, 4, 0)), (0.4, Z)], "door_l": [(0, DL), (0.3, (0, -4, 0)), (0.4, Z)]}),
    anim("chest_open", 0.5, {"chest_lid": [(0, Z), (0.35, (-102, 0, 0)), (0.5, LID)]}),
    anim("chest_close", 0.35, {"chest_lid": [(0, LID), (0.3, (4, 0, 0)), (0.35, Z)]}),
]
json.dump(d, open(dst, "w"))
print("ok", dst, len(d["elements"]), "cubos")
