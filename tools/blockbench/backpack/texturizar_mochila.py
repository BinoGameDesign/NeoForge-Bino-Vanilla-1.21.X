# (03/12 15h57) O Bino refez o mapa e pintou a textura a mao no mochila.bbmodel: NAO rodar mais este script.
# Para atualizar o jogo: python3 tools/blockbench/bbmodel_block_to_json.py tools/blockbench/backpack/mochila.bbmodel src/main/resources/assets/binosvanillaplus/models/block/backpack.json binosvanillaplus:block/backpack block/block
# Mochila nova do Bino (03/12): textura + mapeamento + modelo do jogo, a partir de mochila_bino.bbmodel.
#  - Minecraft 1.21.1 (modelo de bloco) so aceita giro em UM eixo e de 22,5 em 22,5 graus (-45..45). Cubos girados em
#    mais de um eixo (alcas de arma/picareta/escudo, ziper) sao "desvirados": viram um cubo com os lados trocados (giro
#    de 90 graus vira troca de eixo) + um giro permitido. O que nao fecha certinho e' arredondado (o script avisa).
#  - Sobe o modelo 4 px (o bolso descia 4 px abaixo do chao do bloco: no chao a mochila afundava).
#  - Textura 64x64 (1 pixel por unidade do modelo, como o jogo), pintada por codigo:
#      lona marrom (corpo, aba, bolsos), couro escuro (alcas e porta-itens), metal (fivelas, ziper),
#      colchonete verde com faixas vermelhas (o mesmo saco de dormir), pontas do colchonete enroladas.
#  - Saidas: mochila.bbmodel (para o Bino continuar editando), backpack.png e models/block/backpack.json do jogo.
# Rodar: python3 tools/blockbench/backpack/texturizar_mochila.py
import json, math, os, io, base64, itertools
import numpy as np
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.abspath(os.path.join(HERE, "..", "..", ".."))
m = json.load(open(os.path.join(HERE, "mochila_bino.bbmodel")))
TS = 64
LIFT = 4.0
rng = np.random.default_rng(9)

# ---------------------------------------------------------------- giros: desvirar para o que o 1.21.1 aceita
def rx(a): c, s = math.cos(a), math.sin(a); return np.array([[1, 0, 0], [0, c, -s], [0, s, c]])
def ry(a): c, s = math.cos(a), math.sin(a); return np.array([[c, 0, s], [0, 1, 0], [-s, 0, c]])
def rz(a): c, s = math.cos(a), math.sin(a); return np.array([[c, -s, 0], [s, c, 0], [0, 0, 1]])
def euler(r): return rz(math.radians(r[2])) @ ry(math.radians(r[1])) @ rx(math.radians(r[0]))

PERMS = []
for p in itertools.permutations(range(3)):
    for sg in itertools.product((1, -1), repeat=3):
        P = np.zeros((3, 3))
        for i in range(3): P[i, p[i]] = sg[i]
        if abs(np.linalg.det(P) - 1) < 1e-6: PERMS.append(P)
ALLOWED = [-45, -22.5, 0, 22.5, 45]
AX = {"x": rx, "y": ry, "z": rz}

def simplify(rot):
    """R (do Blockbench) ~ A(eixo, angulo permitido) @ P (troca de eixos). Devolve (P, eixo, angulo, erro em graus)"""
    R = euler(rot)
    best = None
    for P in PERMS:
        A = R @ P.T
        for ax, f in AX.items():
            for ang in ALLOWED:
                err = np.degrees(np.arccos(np.clip((np.trace(A @ f(math.radians(ang)).T) - 1) / 2, -1, 1)))
                if best is None or err < best[3]: best = (P, ax, ang, err)
    return best

notes = []
for e in m["elements"]:
    r = e.get("rotation", [0, 0, 0])
    o = np.array(e["origin"], float)
    inf = e.get("inflate", 0) or 0
    fr = np.array(e["from"], float) - inf; to = np.array(e["to"], float) + inf
    e.pop("inflate", None)
    if any(abs(v) > 1e-6 for v in r):
        P, ax, ang, err = simplify(r)
        cs = np.array([[a, b, c] for a in (fr[0], to[0]) for b in (fr[1], to[1]) for c in (fr[2], to[2])]) - o
        cs = cs @ P.T + o
        fr, to = cs.min(0), cs.max(0)
        if err > 0.5: notes.append(f"{e['name']}: giro {r} -> {ax} {ang} (diferenca {err:.0f} graus)")
        e["rotation"] = [ang if ax == "x" else 0, ang if ax == "y" else 0, ang if ax == "z" else 0]
        e["_axis"] = ax; e["_angle"] = ang
    else:
        e["rotation"] = [0, 0, 0]; e["_angle"] = 0
    e["from"] = [round(v, 4) for v in fr]; e["to"] = [round(v, 4) for v in to]
    e["from"][1] += LIFT; e["to"][1] += LIFT; e["origin"] = [o[0], o[1] + LIFT, o[2]]

# ---------------------------------------------------------------- material de cada parte
def material(n):
    n = n.lower()
    if n.startswith(("fivela", "zíper", "ziper")): return "metal"
    if n.startswith("colchonete"): return "bedroll"
    if n.startswith(("alça", "porta")): return "leather"
    return "canvas"

# ---------------------------------------------------------------- mapa: cada face com o seu pedaco (1 px por unidade)
FACES = {"north": (0, 1), "south": (0, 1), "east": (2, 1), "west": (2, 1), "up": (0, 2), "down": (0, 2)}
rects = []
for i, e in enumerate(m["elements"]):
    for f, (a, b) in FACES.items():
        w = max(1, int(math.ceil(e["to"][a] - e["from"][a] - 1e-3)))
        h = max(1, int(math.ceil(e["to"][b] - e["from"][b] - 1e-3)))
        rects.append((i, f, w, h))
rects.sort(key=lambda t: -t[3])
x = y = rowh = 0; place = {}
for i, f, w, h in rects:
    if x + w > TS: x = 0; y += rowh; rowh = 0
    place[(i, f)] = (x, y, w, h); x += w; rowh = max(rowh, h)
assert y + rowh <= TS, f"nao coube em {TS}x{TS} (precisa {y + rowh})"

# ---------------------------------------------------------------- pintura
img = np.zeros((TS, TS, 4), np.float32)
CANVAS = np.array([139, 90, 43.]); LEATHER = np.array([74, 47, 30.]); METAL = np.array([196, 178, 120.])
GREEN = np.array([80, 118, 68.]); RED = np.array([164, 52, 46.])

def paint(i, f, e):
    x0, y0, w, h = place[(i, f)]
    mat = material(e["name"])
    yy, xx = np.mgrid[0:h, 0:w]
    if mat == "canvas":
        weave = ((xx + yy) % 2) * 6 - 3
        c = CANVAS + (rng.normal(0, 6, (h, w)) + weave)[..., None]
        if f in ("north", "south", "east", "west"):
            c = c - (yy / max(h - 1, 1) * 14)[..., None]                       # sombra embaixo
            if w > 2 and h > 2:                                                  # costura na borda
                edge = (xx == 0) | (xx == w - 1) | (yy == 0) | (yy == h - 1)
                c[edge] -= 22
        if f == "up": c += 10
    elif mat == "leather":
        c = LEATHER + rng.normal(0, 5, (h, w))[..., None]
        if f in ("north", "south", "east", "west") and w >= 2:
            c[:, 0] += 18; c[:, -1] -= 10                                        # brilho na borda
    elif mat == "metal":
        c = METAL + rng.normal(0, 8, (h, w))[..., None]
        c[0, :] += 30
    else:   # colchonete
        if f in ("east", "west"):   # ponta enrolada: espiral
            cx, cy = (w - 1) / 2, (h - 1) / 2
            rr = np.hypot(xx - cx, yy - cy) + np.arctan2(yy - cy, xx - cx) / (2 * math.pi)
            c = np.where((np.floor(rr) % 2 == 0)[..., None], GREEN, GREEN * 0.72) + rng.normal(0, 4, (h, w))[..., None]
        else:
            along = xx   # o colchonete e' comprido em x
            stripe = (np.abs(along - w * 0.22) < 1.0) | (np.abs(along - w * 0.78) < 1.0)
            c = np.where(stripe[..., None], RED, GREEN) + rng.normal(0, 5, (h, w))[..., None]
            if f in ("north", "south"): c = c - (np.abs(yy - (h - 1) / 2) / max(h, 1) * 30)[..., None]   # redondo
    img[y0:y0 + h, x0:x0 + w, :3] = np.clip(c, 0, 255)
    img[y0:y0 + h, x0:x0 + w, 3] = 255

for i, e in enumerate(m["elements"]):
    for f in FACES: paint(i, f, e)

png = Image.fromarray(img.round().astype(np.uint8), "RGBA")
png.save(os.path.join(HERE, "backpack.png"))
png.save(os.path.join(ROOT, "src/main/resources/assets/binosvanillaplus/textures/block/backpack.png"))
buf = io.BytesIO(); png.save(buf, "PNG")

def uv(i, f):
    x0, y0, w, h = place[(i, f)]
    k = 16 / TS
    return [round(x0 * k, 4), round(y0 * k, 4), round((x0 + w) * k, 4), round((y0 + h) * k, 4)]

# ---------------------------------------------------------------- .bbmodel atualizado (para o Bino)
for i, e in enumerate(m["elements"]):
    e["faces"] = {f: {"uv": uv(i, f), "texture": 0} for f in FACES}
    e["autouv"] = 0
bb = json.loads(json.dumps(m))
for e in bb["elements"]: e.pop("_axis", None); e.pop("_angle", None)
bb["resolution"] = {"width": TS, "height": TS}
bb["textures"] = [{"path": "", "name": "backpack.png", "folder": "block", "namespace": "binosvanillaplus", "id": "t", "width": TS,
                   "height": TS, "uv_width": 16, "uv_height": 16, "particle": True, "render_mode": "default", "render_sides": "auto",
                   "frame_time": 1, "frame_order_type": "loop", "frame_order": "", "frame_interpolate": False, "visible": True,
                   "internal": True, "saved": True, "uuid": "3e0f3c55-6b1a-4c6f-9a0b-0bac0bac0001",
                   "source": "data:image/png;base64," + base64.b64encode(buf.getvalue()).decode()}]
for g in bb.get("groups", []): g["origin"] = [g["origin"][0], g["origin"][1] + LIFT, g["origin"][2]]
json.dump(bb, open(os.path.join(HERE, "mochila.bbmodel"), "w"), indent=1, ensure_ascii=False)

# ---------------------------------------------------------------- modelo do jogo
els = []
for i, e in enumerate(m["elements"]):
    out = {"name": e["name"], "from": e["from"], "to": e["to"],
           "faces": {f: {"uv": uv(i, f), "texture": "#t"} for f in FACES}}
    if e.get("_angle"):
        out["rotation"] = {"angle": e["_angle"], "axis": e["_axis"], "origin": [round(v, 4) for v in e["origin"]]}
    els.append(out)
model = {"credit": "Modelo do Bino (Blockbench); textura gerada por tools/blockbench/backpack/texturizar_mochila.py",
         "parent": "block/block", "texture_size": [TS, TS],
         "textures": {"t": "binosvanillaplus:block/backpack", "particle": "binosvanillaplus:block/backpack"},
         "elements": els, "display": m.get("display", {})}
json.dump(model, open(os.path.join(ROOT, "src/main/resources/assets/binosvanillaplus/models/block/backpack.json"), "w"), indent=2, ensure_ascii=False)
print("ok:", len(els), "cubos; textura", TS, "x", TS)
for n in notes: print("  aviso:", n)
