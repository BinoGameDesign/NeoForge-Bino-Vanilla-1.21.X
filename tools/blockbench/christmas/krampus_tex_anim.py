# Christmas+ (08/12): textura e animacoes base para a BLOCAGEM DO BINO do Krampus (Krampus (1).bbmodel).
#   Nao mexe em cubos nem na hierarquia; so:
#     - organiza o box UV de cada cubo numa textura 128x128 (cubos iguais do mesmo material dividem o mesmo pedaco),
#     - pinta a textura (neve, galho, osso, chifre, cartola, sinos, botoes de carvao, bengala listrada),
#     - pivo dos bracos no ombro (era no cotovelo) para eles balancarem inteiros,
#     - animacoes: idle, walk (se arrasta com os bracos), attack (pancada com os bracos), roar, death.
# Uso:  python3 tools/blockbench/christmas/krampus_tex_anim.py <entrada.bbmodel> [saida.bbmodel]
import base64, io, json, math, random, sys, uuid
from PIL import Image

SRC = sys.argv[1]
DST = sys.argv[2] if len(sys.argv) > 2 else "tools/blockbench/christmas/krampus.bbmodel"
d = json.load(open(SRC))
random.seed(7)
def U(): return str(uuid.uuid4())

G = {g["uuid"]: g for g in d["groups"]}
E = {e["uuid"]: e for e in d["elements"]}
BONE = {}                       # nome -> grupo
for g in d["groups"]: BONE[g["name"]] = g

# ---------------------------------------------------------------- material de cada cubo (pelo osso em que esta)
def material(path):
    names = [p.lower() for p in path]
    if "arma" in names: return "bengala"
    if any(n.startswith("sino") for n in names): return "sino"
    if "botões" in names or "botoes" in names: return "carvao"
    if "hat" in names: return "cartola"
    if any(n.startswith("chifre") for n in names): return "chifre"
    if "head" in names: return "osso"
    if any(n.startswith(("arm", "hand", "finger")) for n in names): return "galho"
    return "neve"

cubes = []   # (elemento, material)
def walk(n, path):
    if isinstance(n, str):
        cubes.append((E[n], material(path))); return
    g = G[n["uuid"]]
    for c in n["children"]: walk(c, path + [g["name"]])
for n in d["outliner"]: walk(n, [])

# detalhes especiais por cubo (identificados pela posicao do Bino)
def special(e):
    o = e.get("uv_offset") or [0, 0]
    if e["name"] == "head" and o in ([12, 97], [100, 4]): return "orbita"     # cubos de cima dos lados da caveira
    if e["name"] == "head" and o == [72, 95]: return "narina"                 # ponta do focinho
    if e["name"] == "head" and o == [88, 95]: return "dentes"                 # parte de baixo do focinho
    if o == [24, 80] and round(e["to"][1] - e["from"][1]) == 5: return "fita" # copa da cartola de baixo
    return ""

def size(e): return [int(math.floor(b - a + 1e-6)) for a, b in zip(e["from"], e["to"])]

# ---------------------------------------------------------------- box UV: empacota (prateleiras) em 128x128
RES = 128
keys = {}
for e, m in cubes:
    w, h, dd = size(e)
    k = (m, special(e), w, h, dd)
    keys.setdefault(k, []).append(e)
order = sorted(keys, key=lambda k: -(k[3] + k[4]) * 1000 - (2 * k[2] + 2 * k[4]))
x = y = shelf = 0
place = {}
for k in order:
    _, _, w, h, dd = k
    fw, fh = max(1, 2 * w + 2 * dd), max(1, h + dd)
    if x + fw > RES: x, y, shelf = 0, y + shelf, 0
    place[k] = (x, y); x += fw; shelf = max(shelf, fh)
assert y + shelf <= RES, "nao coube em 128x128"

def faces_uv(u, v, w, h, dd):
    return {"north": [u + dd, v + dd, u + dd + w, v + dd + h], "east": [u, v + dd, u + dd, v + dd + h],
            "south": [u + 2 * dd + w, v + dd, u + 2 * dd + 2 * w, v + dd + h], "west": [u + dd + w, v + dd, u + 2 * dd + w, v + dd + h],
            "up": [u + dd + w, v + dd, u + dd, v], "down": [u + dd + 2 * w, v, u + dd + w, v + dd]}

for k, els in keys.items():
    u, v = place[k]
    for e in els:
        e["uv_offset"] = [u, v]; e["box_uv"] = True
        fu = faces_uv(u, v, *k[2:])
        for f in e["faces"]: e["faces"][f] = {"uv": fu[f], "texture": 0}

# ---------------------------------------------------------------- pintura
im = Image.new("RGBA", (RES, RES), (0, 0, 0, 0))
px = im.load()
def put(X, Y, c):
    if 0 <= X < RES and 0 <= Y < RES: px[X, Y] = tuple(max(0, min(255, int(a))) for a in c) + (255,)
def n(a): return random.randint(-a, a)

def paint_face(m, sp, face, r):
    x0, y0, x1, y1 = int(min(r[0], r[2])), int(min(r[1], r[3])), int(max(r[0], r[2])), int(max(r[1], r[3]))
    W, H = x1 - x0, y1 - y0
    for j in range(H):
        for i in range(W):
            t = j / max(1, H - 1)          # 0 em cima, 1 embaixo (faces laterais)
            side = face in ("north", "south", "east", "west")
            if m == "neve":
                b = 244 - (18 * t if side else (0 if face == "up" else 26))
                c = (b - 8 + n(4), b - 3 + n(4), b + 6 + n(3))
                if random.random() < 0.05: c = (c[0] - 14, c[1] - 10, c[2] - 4)     # pontinhos de gelo
            elif m == "galho":
                long_h = H > W
                g = (i if long_h else j) % 3 == 0
                c = (86 + n(8), 60 + n(6), 40 + n(5)) if not g else (64 + n(5), 44 + n(4), 28 + n(3))
                if random.random() < 0.04: c = (110, 84, 58)                         # no da madeira
            elif m == "osso":
                c = (226 - 30 * t + n(6), 214 - 32 * t + n(6), 186 - 36 * t + n(6))
                if random.random() < 0.05: c = (176, 160, 128)                       # rachadura
                if face == "down": c = (170 + n(5), 154 + n(5), 122 + n(5))
            elif m == "chifre":
                c = (140 + 40 * (1 - t) + n(8), 108 + 34 * (1 - t) + n(6), 72 + 24 * (1 - t) + n(5))
                if (i + j) % 6 == 0: c = (c[0] - 22, c[1] - 20, c[2] - 14)
            elif m == "cartola":
                c = (34 + n(3), 32 + n(3), 40 + n(3))
                if face == "up": c = (46 + n(3), 44 + n(3), 54 + n(3))
            elif m == "sino":
                c = (236 - 70 * t + n(6), 184 - 70 * t + n(6), 52 - 20 * t + n(4))
                if side and i == W // 2 - 1 and j < H - 1: c = (255, 236, 150)       # brilho
                if face == "down": c = (60, 40, 20)                                  # boca do sino
            elif m == "carvao":
                c = (36 + n(8), 34 + n(8), 34 + n(8))
            elif m == "bengala":
                stripe = ((x0 + i) + (y0 + j)) // 2 % 3 == 0
                c = (214 + n(4), 30 + n(4), 42 + n(4)) if stripe else (248 + n(3), 246 + n(3), 244 + n(3))
            else:
                c = (255, 0, 255)
            # detalhes
            if sp == "fita" and side and j >= H - 2: c = (176, 26, 36) if j == H - 1 else (204, 40, 46)
            if sp == "orbita" and face == "north":
                c = (22, 14, 14)
                if (i, j) in ((W // 2, H // 2), (W // 2 - 1, H // 2)) or (W < 3 and j == H // 2): c = (255, 64, 40)
            if sp == "narina" and face == "north" and j == H // 2 and i in (W // 2 - 1, W // 2): c = (30, 20, 18)
            if sp == "dentes" and side and face != "south" and j == H - 1: c = (250, 246, 232) if i % 2 == 0 else (60, 40, 30)
            put(x0 + i, y0 + j, c)

done = set()
for k, els in keys.items():
    e = els[0]
    for f, fd in e["faces"].items(): paint_face(k[0], k[1], f, fd["uv"])

def png64(i):
    b = io.BytesIO(); i.save(b, "PNG"); return "data:image/png;base64," + base64.b64encode(b.getvalue()).decode()
d["textures"] = [{"name": "krampus", "path": "", "folder": "entity", "namespace": "binoschristmas", "id": "0", "width": RES, "height": RES,
                  "uv_width": RES, "uv_height": RES, "particle": True, "render_mode": "default", "render_sides": "auto",
                  "visible": True, "internal": True, "saved": True, "uuid": U(), "source": png64(im)}]
d["resolution"] = {"width": RES, "height": RES}

# ---------------------------------------------------------------- pivo dos bracos no ombro
BONE["arm"]["origin"] = [6.0, 19.6, 1.3]
BONE["arm2"]["origin"] = [-6.0, 19.6, 1.3]

# ---------------------------------------------------------------- animacoes
# convencao do Blockbench (igual a zumbi: rotacao X negativa leva o braco para a FRENTE)
def anim(name, length, loop, tracks):
    animators = {}
    for bone, chans in tracks.items():
        g = BONE[bone]
        kfs = []
        for ch, pts in chans.items():
            for t, (vx, vy, vz) in pts:
                kfs.append({"channel": ch, "data_points": [{"x": str(vx), "y": str(vy), "z": str(vz)}], "uuid": U(),
                            "time": t, "color": -1, "interpolation": "catmullrom"})
        animators[g["uuid"]] = {"name": bone, "type": "bone", "rotation_global": False, "quaternion_interpolation": False, "keyframes": kfs}
    return {"uuid": U(), "name": "animation.krampus." + name, "loop": loop, "override": False, "length": length, "snapping": 20,
            "selected": False, "group_name": "", "scope": 0, "anim_time_update": "", "blend_weight": "", "start_delay": "",
            "loop_delay": "", "animators": animators}

def cyc(L, a, b, phase=0.0, steps=4):
    # ciclo suave a -> b -> a em L segundos (com fase)
    out = []
    for s in range(steps + 1):
        t = s * L / steps
        k = 0.5 - 0.5 * math.cos(2 * math.pi * (s / steps + phase))
        out.append((round(t, 3), tuple(round(a[i] + (b[i] - a[i]) * k, 2) for i in range(3))))
    return out

Z = (0, 0, 0)
A = []
# idle: respira, a cabeca olha em volta, sinos balancam, dedos mexem
L = 3.0
A.append(anim("idle", L, "loop", {
    "Upper": {"rotation": cyc(L, (0, 0, 0), (-3, 0, 0))},
    "head": {"rotation": cyc(L, (0, -6, 0), (2, 8, 0), steps=6)},
    "Hat": {"rotation": cyc(L, (0, 0, -2), (0, 0, 3), phase=0.15)},
    "arm": {"rotation": cyc(L, (0, 0, 0), (-4, 0, 3), phase=0.1)},
    "arm2": {"rotation": cyc(L, (0, 0, 0), (-4, 0, -3), phase=0.35)},
    "hand": {"rotation": cyc(L, Z, (0, 6, 0))},
    "hand4": {"rotation": cyc(L, Z, (0, -6, 0), phase=0.3)},
    "sino1": {"rotation": cyc(L, (-6, 0, 0), (6, 0, 0), steps=6)},
    "sino2": {"rotation": cyc(L, (0, 0, -8), (0, 0, 8), phase=0.2, steps=6)},
    "sino3": {"rotation": cyc(L, (0, 0, 8), (0, 0, -8), phase=0.4, steps=6)},
}))
# walk: se arrasta puxando o corpo com os bracos, alternando
L = 1.6
A.append(anim("walk", L, "loop", {
    "bone": {"rotation": cyc(L, (2, 0, -3), (-6, 0, 3), steps=8), "position": cyc(L, (0, 0, 0), (0, 1.2, 0), steps=8)},
    "Bottom": {"rotation": cyc(L, (0, 0, 3), (0, 0, -3), steps=8)},
    "head": {"rotation": cyc(L, (4, -6, 0), (-2, 6, 0), steps=8)},
    "Hat": {"rotation": cyc(L, (0, 0, -5), (0, 0, 5), phase=0.2, steps=8)},
    "arm": {"rotation": cyc(L, (-35, 0, 6), (20, 0, -4), steps=8)},
    "arm2": {"rotation": cyc(L, (20, 0, 4), (-35, 0, -6), steps=8)},
    "hand": {"rotation": cyc(L, (-15, 0, 0), (10, 0, 0), steps=8)},
    "hand4": {"rotation": cyc(L, (10, 0, 0), (-15, 0, 0), steps=8)},
    "sino1": {"rotation": cyc(L, (-14, 0, 0), (14, 0, 0), phase=0.25, steps=8)},
    "sino2": {"rotation": cyc(L, (0, 0, -16), (0, 0, 16), phase=0.3, steps=8)},
    "sino3": {"rotation": cyc(L, (0, 0, 16), (0, 0, -16), phase=0.1, steps=8)},
}))
# attack: levanta os dois bracos e da uma pancada no chao na frente
A.append(anim("attack", 1.2, "once", {
    "bone": {"rotation": [(0, Z), (0.35, (8, 0, 0)), (0.55, (-14, 0, 0)), (0.8, (-10, 0, 0)), (1.2, Z)]},
    "head": {"rotation": [(0, Z), (0.35, (-18, 0, 0)), (0.55, (12, 0, 0)), (1.2, Z)]},
    "arm": {"rotation": [(0, Z), (0.35, (-120, 0, 15)), (0.55, (-40, 0, 0)), (0.8, (-35, 0, 0)), (1.2, Z)]},
    "arm2": {"rotation": [(0, Z), (0.35, (-120, 0, -15)), (0.55, (-40, 0, 0)), (0.8, (-35, 0, 0)), (1.2, Z)]},
    "Hat": {"position": [(0, Z), (0.55, Z), (0.65, (0, 1.5, 0)), (0.8, Z)]},
    "sino1": {"rotation": [(0, Z), (0.55, (25, 0, 0)), (0.75, (-15, 0, 0)), (1.0, (6, 0, 0)), (1.2, Z)]},
    "sino2": {"rotation": [(0, Z), (0.55, (0, 0, -25)), (0.75, (0, 0, 15)), (1.2, Z)]},
    "sino3": {"rotation": [(0, Z), (0.55, (0, 0, 25)), (0.75, (0, 0, -15)), (1.2, Z)]},
}))
# roar: joga a cabeca para tras, abre os bracos, chacoalha
shake = [(0.5 + i * 0.1, (-30, (6 if i % 2 else -6), 0)) for i in range(10)]
A.append(anim("roar", 2.2, "once", {
    "Upper": {"rotation": [(0, Z), (0.4, (12, 0, 0)), (1.6, (12, 0, 0)), (2.2, Z)]},
    "head": {"rotation": [(0, Z), (0.4, (-30, 0, 0))] + shake + [(1.6, (-30, 0, 0)), (2.2, Z)]},
    "Hat": {"position": [(0, Z), (0.45, (0, 2.5, 0)), (0.7, Z)], "rotation": [(0, Z), (0.45, (-10, 0, 8)), (0.7, Z)]},
    "arm": {"rotation": [(0, Z), (0.4, (-30, 0, 45)), (1.6, (-30, 0, 45)), (2.2, Z)]},
    "arm2": {"rotation": [(0, Z), (0.4, (-30, 0, -45)), (1.6, (-30, 0, -45)), (2.2, Z)]},
    "sino1": {"rotation": [(0, Z)] + [(0.5 + i * 0.1, ((18 if i % 2 else -18), 0, 0)) for i in range(10)] + [(1.7, Z)]},
    "sino2": {"rotation": [(0, Z)] + [(0.5 + i * 0.1, (0, 0, (20 if i % 2 else -20))) for i in range(10)] + [(1.7, Z)]},
    "sino3": {"rotation": [(0, Z)] + [(0.5 + i * 0.1, (0, 0, (-20 if i % 2 else 20))) for i in range(10)] + [(1.7, Z)]},
}))
# death: cambaleia, cai de costas, a cartola sai voando e os bracos caem
A.append(anim("death", 2.0, "hold_on_last_frame", {
    "bone": {"rotation": [(0, Z), (0.5, (-10, 0, 6)), (1.3, (80, 0, 10)), (1.5, (74, 0, 10)), (2.0, (78, 0, 10))],
             "position": [(0, Z), (1.3, (0, -6, 6)), (2.0, (0, -6, 6))]},
    "head": {"rotation": [(0, Z), (0.5, (15, 12, 0)), (1.3, (-30, 20, 10)), (2.0, (-25, 20, 10))]},
    "Hat": {"position": [(0, Z), (0.9, (2, 6, -4)), (1.5, (6, 2, -10)), (2.0, (6, 0, -10))],
            "rotation": [(0, Z), (0.9, (40, 0, 60)), (1.5, (90, 0, 120)), (2.0, (90, 0, 120))]},
    "arm": {"rotation": [(0, Z), (0.5, (-50, 0, 20)), (1.3, (20, 0, 60)), (2.0, (20, 0, 60))]},
    "arm2": {"rotation": [(0, Z), (0.5, (-50, 0, -20)), (1.3, (20, 0, -60)), (2.0, (20, 0, -60))]},
    "sino1": {"rotation": [(0, Z), (1.3, (30, 0, 0)), (1.6, (-10, 0, 0)), (2.0, Z)]},
}))
for a in A:
    if a["loop"] == "hold_on_last_frame": a["loop"] = "hold"
d["animations"] = A
json.dump(d, open(DST, "w"))
im.save(DST.replace(".bbmodel", ".png"))
print("ok", DST, len(cubes), "cubos,", len(keys), "pedacos de UV, ate y =", y + shelf, "| animacoes:", [a["name"].split(".")[-1] for a in A])
