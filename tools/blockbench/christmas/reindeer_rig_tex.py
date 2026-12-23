# Christmas+ (08/12): adapta a BLOCAGEM NOVA DO BINO da rena para o jogo.
#   1) ossos com os nomes que o codigo usa: antler_l2 -> antler_l; joelho + canela + casco num osso so (shin_*)
#      com o pivo no joelho; pivo do leg_bl no lado certo (+X);
#   2) box UV refeito (inteiro, sem sobrepor; esquerda/direita espelhadas dividem o mesmo pedaco) e textura pintada
#      nas 3 pelagens + Rudolph + brilho do nariz do Rudolph;
#   3) animacoes: as 18 da rena ajustadas para a perna mais comprida (deitar desce mais); as 6 do treno ficam as do reindeer.bbmodel.
# Uso:  python3 tools/blockbench/christmas/reindeer_rig_tex.py <blocagem.bbmodel> [arquivo com as 18 animacoes]
# Depois:  python3 tools/blockbench/bbmodel_to_java.py tools/blockbench/christmas/reindeer.bbmodel com.bino.binoschristmas.client.reindeer Reindeer christmas/src/main/java/com/bino/binoschristmas/client/reindeer
import base64, io, json, math, random, sys, uuid
from PIL import Image

SRC = sys.argv[1]
OUT = "tools/blockbench/christmas/"
TEX = "christmas/src/main/resources/assets/binoschristmas/textures/entity/reindeer/"
d = json.load(open(SRC))
def U(): return str(uuid.uuid4())

G = {g["uuid"]: g for g in d["groups"]}
E = {e["uuid"]: e for e in d["elements"]}
NODE = {}
def index(n, parent):
    if isinstance(n, str): return
    NODE[G[n["uuid"]]["name"]] = (n, parent)
    for c in n["children"]: index(c, n)
for n in d["outliner"]: index(n, None)

def elems_under(n):
    out = []
    for c in n["children"]:
        out += [c] if isinstance(c, str) else elems_under(c)
    return out

# ---------------------------------------------------------------- 1) ossos
G[NODE["antler_l2"][0]["uuid"]]["name"] = "antler_l"
NODE["antler_l"] = NODE.pop("antler_l2")

def rebuild_leg(leg, shin, extra, origin, rot=(0, 0, 0), rename=None):
    """leg: cubos soltos ficam na coxa; shin vira o osso do joelho para baixo com os cubos de 'extra' + os dele."""
    ln, _ = NODE[leg]
    sn, _ = NODE[shin]
    moved = elems_under(sn)
    for x in extra: moved += elems_under(NODE[x][0])
    keep = []
    for c in ln["children"]:
        if isinstance(c, str): keep.append(c)
        elif G[c["uuid"]]["name"] in extra + [shin]: continue
        else: keep.append(c)
    sn["children"] = moved
    G[sn["uuid"]]["origin"] = list(origin); G[sn["uuid"]]["rotation"] = list(rot)
    ln["children"] = keep + [sn]
    for x in extra:
        g = G[NODE[x][0]["uuid"]]; d["groups"].remove(g)
    if rename:
        for u in elems_under(ln): E[u]["name"] = E[u]["name"][:-2] + rename
rebuild_leg("leg_fl", "shin_fl", ["knee_fr3", "shin_fr3"], (2.93, 8.33, -5.66), rename="fl")
rebuild_leg("leg_fr", "shin_fr", ["knee_fr"], (-2.93, 8.33, -5.66))
G[NODE["leg_bl"][0]["uuid"]]["origin"] = [3.4, 15.7, 6.5]
rebuild_leg("leg_bl", "shin_bl", ["knee_bl"], (3.8, 9.8, 10.4), rename="bl")
rebuild_leg("leg_br", "shin_br", ["knee_br"], (-3.8, 9.8, 10.4), rot=(0, 0, -5))
NODE.clear()
for n in d["outliner"]: index(n, None)

# ---------------------------------------------------------------- 2) material de cada cubo
def mat_of(e, bone):
    n = e["name"]
    if bone == "harness": return "bell" if n.startswith("bell") else ("collar" if n == "collar" else "strap")
    if bone.startswith("antler"): return "antler"
    if n.startswith("hoof"): return "hoof"
    if n.startswith("lower"): return "lower"
    if n.startswith(("knee", "upper")): return "leg_fur"
    for k in ("torso", "belly", "hump", "mane", "tail", "neck", "head", "snout", "nose", "ear"):
        if n.startswith(k): return k
    return "fur"

cubes = []
def walk(n, bone):
    for c in n["children"]:
        if isinstance(c, str): cubes.append((E[c], bone))
        else: walk(c, G[c["uuid"]]["name"])
for n in d["outliner"]: walk(n, G[n["uuid"]]["name"])

def csize(e): return [int(math.ceil(b - a - 1e-6)) for a, b in zip(e["from"], e["to"])]

keys = {}
for e, bone in cubes:
    m = mat_of(e, bone)
    sp = "snout_low" if (m == "snout" and e["to"][1] - e["from"][1] < 1.5) else ""
    keys.setdefault((m, sp) + tuple(csize(e)), []).append(e)

def pack(W, H):
    order = sorted(keys, key=lambda k: (-(k[3] + k[4]), -(2 * k[2] + 2 * k[4])))
    x = y = shelf = 0; place = {}
    for k in order:
        w, h, dd = k[2:]
        fw, fh = max(1, 2 * w + 2 * dd), max(1, h + dd)
        if x + fw > W: x, y, shelf = 0, y + shelf, 0
        place[k] = (x, y); x += fw; shelf = max(shelf, fh)
    return place if y + shelf <= H else None
W, H = 128, 64
place = pack(W, H)
if place is None: H = 128; place = pack(W, H)
assert place

def faces_uv(u, v, w, h, dd):
    return {"north": [u + dd, v + dd, u + dd + w, v + dd + h], "east": [u, v + dd, u + dd, v + dd + h],
            "south": [u + 2 * dd + w, v + dd, u + 2 * dd + 2 * w, v + dd + h], "west": [u + dd + w, v + dd, u + 2 * dd + w, v + dd + h],
            "up": [u + dd + w, v + dd, u + dd, v], "down": [u + dd + 2 * w, v, u + dd + w, v + dd]}
for k, els in keys.items():
    u, v = place[k]
    for e in els:
        e["uv_offset"] = [u, v]; e["box_uv"] = True
        fu = faces_uv(u, v, *k[2:])
        e["faces"] = {f: {"uv": fu[f], "texture": 0} for f in fu}

# ---------------------------------------------------------------- pintura
COATS = {
    "brown": dict(fur=(118, 84, 58), dark=(84, 58, 40), light=(214, 200, 178), leg=(70, 52, 40)),
    "grey":  dict(fur=(128, 124, 120), dark=(92, 88, 86), light=(222, 218, 210), leg=(78, 72, 68)),
    "pale":  dict(fur=(196, 184, 164), dark=(160, 146, 124), light=(238, 234, 224), leg=(120, 104, 86)),
}
ANTLER, ANTLER_T = (176, 146, 104), (226, 208, 172)
HOOF, EYE, NOSE_N, NOSE_R = (40, 32, 28), (18, 14, 12), (46, 38, 36), (232, 34, 34)
HARN, TRIM, BELL = (172, 26, 34), (232, 186, 64), (236, 194, 62)

def paint(coat, rudolph, glow_only=False):
    random.seed(11)
    C = COATS[coat]
    im = Image.new("RGBA", (W, H), (0, 0, 0, 0)); px = im.load()
    def mix(a, b, t): return tuple(a[i] + (b[i] - a[i]) * t for i in range(3))
    def nz(c, a): return tuple(max(0, min(255, int(v + random.randint(-a, a)))) for v in c)
    for k, els in keys.items():
        m, sp, w, h, dd = k
        for face, r in els[0]["faces"].items():
            u0, v0, u1, v1 = r["uv"]
            x0, y0, x1, y1 = int(min(u0, u1)), int(min(v0, v1)), int(max(u0, u1)), int(max(v0, v1))
            FW, FH = x1 - x0, y1 - y0
            side = face in ("north", "south", "east", "west")
            for j in range(FH):
                for i in range(FW):
                    t = j / max(1, FH - 1)
                    c = None; a = 255
                    if m in ("torso", "hump"):
                        if face == "up": c = mix(C["dark"], C["fur"], 0.3)
                        elif face == "down": c = C["light"]
                        else: c = mix(C["fur"], C["light"], max(0, t - 0.55) * 2.0) if t > 0.55 else mix(C["dark"], C["fur"], min(1, t * 3))
                        c = nz(c, 6)
                    elif m == "belly":
                        c = nz(C["light"] if face == "down" else mix(C["fur"], C["light"], t), 6)
                    elif m == "mane":
                        c = nz(mix(C["light"], (250, 248, 240), 0.4), 8)
                        if side and (i + j * 2) % 5 == 0: c = mix(c, C["light"], 0.5)
                    elif m == "tail":
                        c = nz(C["fur"] if face == "up" else C["light"], 6)
                    elif m == "neck":
                        c = nz(C["light"] if face == "north" else mix(C["fur"], C["light"], 0.15), 6)
                    elif m == "head":
                        c = nz(C["fur"] if face != "up" else C["dark"], 5)
                        if face == "north": c = nz(mix(C["fur"], C["dark"], 0.3), 5)
                        if face in ("east", "west"):    # olho
                            ex = 1 if face == "west" else FW - 3
                            if j in (FH // 2 - 1, FH // 2) and i in (ex, ex + 1): c = EYE
                            if j == FH // 2 - 1 and i == ex + (1 if face == "west" else 0): c = (230, 230, 226)
                            if j == FH // 2 - 2 and i in (ex, ex + 1): c = C["dark"]
                    elif m == "snout":
                        c = nz(mix(C["fur"], C["light"], 0.55 if sp else 0.25) if face != "up" else C["fur"], 5)
                        if sp and face == "north": c = nz(C["dark"], 4)
                    elif m == "nose":
                        base = NOSE_R if rudolph else NOSE_N
                        c = nz(base, 4)
                        if rudolph and face == "north" and i == 0 and j == 0: c = (255, 150, 140)
                    elif m == "ear":
                        c = nz(C["fur"], 5)
                        if face == "north" and 0 < i < FW - 1: c = nz(mix(C["light"], (230, 170, 160), 0.3), 4)
                    elif m == "antler":
                        c = nz(mix(ANTLER, ANTLER_T, 1 - t) if side else ANTLER_T, 6)
                    elif m == "leg_fur":
                        c = nz(mix(C["fur"], C["leg"], t), 5)
                    elif m == "lower":
                        c = nz(C["leg"], 5)
                        if side and j >= FH - 2: c = nz(C["light"], 4)      # meia clara em cima do casco
                    elif m == "hoof":
                        c = nz(HOOF, 4)
                        if face == "north" and i == FW // 2: c = (20, 16, 14)
                    elif m == "collar":
                        c = nz(HARN, 5)
                        if side and j in (0, FH - 1): c = TRIM
                    elif m == "strap":
                        c = nz(HARN, 5)
                        if side and (i in (0, FW - 1) or j in (0, FH - 1)): c = mix(HARN, (0, 0, 0), 0.25)
                    elif m == "bell":
                        c = nz(mix(BELL, (150, 100, 20), t), 4)
                        if face == "down": c = (60, 40, 16)
                    else:
                        c = nz(C["fur"], 6)
                    if glow_only:
                        if m != "nose": a = 0; c = (0, 0, 0)
                        else: c = (255, 90, 80)
                    px[x0 + i, y0 + j] = tuple(int(v) for v in c) + (a,)
    return im

def png64(i):
    b = io.BytesIO(); i.save(b, "PNG"); return "data:image/png;base64," + base64.b64encode(b.getvalue()).decode()
brown = paint("brown", False)
for coat in COATS: paint(coat, False).save(TEX + f"reindeer_{coat}.png")
paint("brown", True).save(TEX + "rudolph.png")
paint("brown", True, glow_only=True).save(TEX + "rudolph_glow.png")
brown.save(OUT + "reindeer.png")
d["resolution"] = {"width": W, "height": H}
d["textures"] = [{"name": "reindeer_brown", "path": "", "folder": "entity/reindeer", "namespace": "binoschristmas", "id": "0",
                  "width": W, "height": H, "uv_width": W, "uv_height": H, "particle": True, "render_mode": "default",
                  "render_sides": "auto", "visible": True, "internal": True, "saved": True, "uuid": U(), "source": png64(brown)}]

# ---------------------------------------------------------------- 3) animacoes
LEG_K = (17.7 - 0) / 16.0          # perna nova / perna antiga (deitar e levantar descem mais)
UUID_OF = {G[n["uuid"]]["name"]: n["uuid"] for n in [NODE[k][0] for k in NODE]}
def retarget(anims):
    for a in anims:
        new = {}
        for uid, an in a["animators"].items():
            nm = "antler_l" if an["name"] == "antler_l2" else an["name"]
            if nm not in UUID_OF: continue
            an["name"] = nm
            for k in an.get("keyframes", []):
                if k["channel"] == "position" and nm in ("root", "body"):
                    for p in k["data_points"]: p["y"] = str(round(float(p["y"]) * LEG_K, 3))
            new[UUID_OF[nm]] = an
        a["animators"] = new
    return anims
# as animacoes vem do arquivo antigo completo (na blocagem algumas trilhas das pernas da esquerda se perderam)
ANIM_SRC = sys.argv[2] if len(sys.argv) > 2 else OUT + "reindeer_anims_antigas.bbmodel"
d["animations"] = retarget(json.load(open(ANIM_SRC))["animations"])
# pernas de tras da blocagem nova tem o jarrete dobrado: para deitar, dobram para baixo da barriga (antes ficavam esticadas)
def set_rot(anim, bone, pts):
    a = next(x for x in d["animations"] if x["name"].endswith("." + anim))
    an = a["animators"].get(UUID_OF[bone])
    if an is None:
        an = a["animators"][UUID_OF[bone]] = {"name": bone, "type": "bone", "rotation_global": False, "quaternion_interpolation": False, "keyframes": []}
    an["keyframes"] = [k for k in an["keyframes"] if k["channel"] != "rotation"] + [
        {"channel": "rotation", "data_points": [{"x": str(v), "y": "0", "z": "0"}], "uuid": U(), "time": t, "color": -1, "interpolation": "linear"}
        for t, v in pts]
for side in ("bl", "br"):
    set_rot("lie_down", "leg_" + side, [(0, 0), (0.6, -30), (1.2, -60)])
    set_rot("lie_down", "shin_" + side, [(0, 0), (0.6, 70), (1.2, 150)])
    set_rot("stand_up", "leg_" + side, [(0, -60), (0.35, -20), (0.9, 0)])
    set_rot("stand_up", "shin_" + side, [(0, 150), (0.35, 40), (0.9, 0)])
# as 6 do treno ja estao no reindeer.bbmodel, no rig novo: ficam as que o ANIM_SRC nao tem (sem escalar de novo)
have = {a["name"] for a in d["animations"]}
for a in json.load(open(OUT + "reindeer.bbmodel"))["animations"]:
    if a["name"] in have: continue
    a["animators"] = {UUID_OF[an["name"]]: an for an in a["animators"].values() if an["name"] in UUID_OF}
    d["animations"].append(a)
json.dump(d, open(OUT + "reindeer.bbmodel", "w"))
print("ok: textura", W, "x", H, "|", len(cubes), "cubos,", len(keys), "pedacos de UV |", len(d["animations"]), "animacoes")
