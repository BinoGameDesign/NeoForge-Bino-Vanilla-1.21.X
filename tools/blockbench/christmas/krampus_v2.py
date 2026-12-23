# Krampus v2 (23/12): pega o krampus.bbmodel (blocagem do Bino) e monta em cima dele a versao detalhada.
#   Mantem os ossos e os cubos do Bino (corpo, caveira, chifres, galhos, dedos, sinos); troca a cartola e a bengala.
#   Pinta textura 256x256 nova + krampus_v2_glow.png (so o que brilha, para a camada de brilho no jogo).
#   Particulas = ossos pequenos "p_*" animados dentro do proprio modelo.
# Uso: python3 tools/blockbench/christmas/krampus_v2.py      NAO RODAR DE NOVO depois que o Bino editar o krampus_v2.bbmodel.
import base64, io, json, math, random, uuid, os
import numpy as np
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
d = json.load(open(f"{HERE}/krampus.bbmodel"))
rnd = random.Random(24)
def U(): return str(uuid.UUID(int=rnd.getrandbits(128), version=4))
E = {e["uuid"]: e for e in d["elements"]}
G = {g["uuid"]: g for g in d["groups"]}
B, MAT = {}, {}          # nome do osso -> no do outliner; uuid do cubo -> (material, detalhe)
def index(n):
    B[G[n["uuid"]]["name"]] = n
    for c in n["children"]:
        if not isinstance(c, str): index(c)
for n in d["outliner"]: index(n)

# ================================================================== geometria
V = lambda *a: np.array(a, float)
def Rm(r):
    x, y, z = [math.radians(a) for a in r]
    cx, sx, cy, sy, cz, sz = math.cos(x), math.sin(x), math.cos(y), math.sin(y), math.cos(z), math.sin(z)
    return np.array([[cz, -sz, 0], [sz, cz, 0], [0, 0, 1]]) @ np.array([[cy, 0, sy], [0, 1, 0], [-sy, 0, cy]]) @ np.array([[1, 0, 0], [0, cx, -sx], [0, sx, cx]])
def eul(R):
    y = math.asin(max(-1, min(1, -R[2, 0])))
    return [round(math.degrees(a), 3) for a in (math.atan2(R[2, 1], R[2, 2]), y, math.atan2(R[1, 0], R[0, 0]))]
class Frame:             # sistema local de uma bola do corpo (inclinada -32 graus): -z = frente, +y = topo
    def __init__(s, c, r): s.c, s.R = V(*c), Rm(r)
    def p(s, x, y, z): return s.c + s.R @ V(x, y, z)
UP, BT, W = Frame((0, 15.2, -0.4), (-32, 0, 0)), Frame((0, 6.2, 6.6), (-32, 0, 0)), Frame((0, 0, 0), (0, 0, 0))

def bone(name, parent, pivot, rot=(0, 0, 0)):
    g = {**{k: v for k, v in next(iter(G.values())).items()}, "name": name, "uuid": U(), "origin": [round(float(a), 3) for a in pivot], "rotation": list(rot), "visibility": True, "selected": False, "isOpen": False}
    g.pop("children", None)
    n = {"uuid": g["uuid"], "isOpen": False, "children": []}
    d["groups"].append(g); G[g["uuid"]] = g; B[name] = n
    B[parent]["children"].append(n) if parent else d["outliner"].append(n)

def box(b, c, size, mat, R=None, r=None, inf=0.0, sp="", name=None, vis=True):
    R = np.eye(3) if R is None else R
    if r is not None: R = R @ Rm(r)
    c, s = V(*c), V(*size)
    e = {"name": name or mat, "box_uv": True, "render_order": "default", "locked": False, "export": True, "scope": 0, "allow_mirror_modeling": True,
         "from": [round(float(a), 3) for a in c - s / 2], "to": [0, 0, 0], "autouv": 0, "color": 0, "inflate": round(inf, 3), "rotation": eul(R),
         "origin": [round(float(a), 3) for a in c], "uv_offset": [0, 0], "type": "cube", "uuid": U(), "visibility": vis,
         "faces": {f: {"uv": [0, 0, 0, 0], "texture": 0} for f in ("north", "east", "south", "west", "up", "down")}}
    e["to"] = [round(e["from"][i] + float(s[i]), 3) for i in range(3)]
    d["elements"].append(e); E[e["uuid"]] = e; B[b]["children"].append(e["uuid"]); MAT[e["uuid"]] = (mat, sp)
    return e

def along(a, b, twist=0):      # rotacao que leva o eixo +y para a direcao a->b
    y = V(*b) - V(*a); y /= np.linalg.norm(y)
    h = V(0, 0, 1) if abs(y[2]) < 0.9 else V(1, 0, 0)
    x = np.cross(y, h); x /= np.linalg.norm(x)
    return np.stack([x, y, np.cross(x, y)], 1) @ Rm((0, twist, 0))
def stick(b, p, q, w, mat, inf=0.0, twist=0, sp="", wz=None, name=None, vis=True):
    p, q = V(*p), V(*q); L = max(1, round(float(np.linalg.norm(q - p)) - 2 * inf))
    return box(b, (p + q) / 2, (w, L, wz or w), mat, along(p, q, twist), inf=inf, sp=sp, name=name, vis=vis)
def path(b, pts, w, mat, **k):
    for p, q in zip(pts, pts[1:]): stick(b, p, q, w, mat, **k)
def taper(b, p, q, mat, w=1, inf=-0.1, name=None):   # ponta fina: 2 pedacos
    p, q = V(*p), V(*q); m = p + (q - p) * 0.55
    stick(b, p, m, w, mat, inf=inf, name=name); stick(b, m, q, w, mat, inf=inf - 0.2 * w, name=name)
def icicle(b, p, L): p = V(*p); taper(b, p, p - V(0, L, 0), "gelo", inf=-0.05, name="pingente")
def chain(b, pts, mat="ferro", step=2.6, inf=-0.12, start=0):     # corrente ao longo de um caminho
    pts = [V(*p) for p in pts]; seg = [np.linalg.norm(q - p) for p, q in zip(pts, pts[1:])]; tot = sum(seg); n = max(1, round(tot / step))
    def at(t):
        for p, q, s in zip(pts, pts[1:], seg):
            if t <= s: return p + (q - p) * t / s
            t -= s
        return pts[-1]
    for i in range(n):
        a, c = at(tot * i / n), at(tot * (i + 1) / n); m = (a + c) / 2; u = (c - a) / np.linalg.norm(c - a)
        box(b, m, (3, 4, 1), mat, along(a, c, 45 + 90 * ((i + start) % 2)), inf=inf, sp="elo", name="elo")
def ends(e):
    f, t, o, R = V(*e["from"]), V(*e["to"]), V(*e["origin"]), Rm(e["rotation"]); k = int(np.argmax(t - f)); c = (f + t) / 2; a, b = c.copy(), c.copy(); a[k], b[k] = f[k], t[k]
    return o + R @ (a - o), o + R @ (b - o)
cubes_of = lambda b: [E[c] for c in B[b]["children"] if isinstance(c, str)]
def drop(b):
    for c in [c for c in B[b]["children"] if isinstance(c, str)]:
        B[b]["children"].remove(c); d["elements"].remove(E.pop(c))

# ================================================================== material dos cubos do Bino
def bino(n, path_):
    nm = G[n["uuid"]]["name"].lower(); P = path_ + [nm]
    for c in n["children"]:
        if not isinstance(c, str): bino(c, P); continue
        e = E[c]; o = e["uv_offset"]
        m = ("ouro" if any(x.startswith("sino") for x in P) else "carvao" if "botões" in P else "chifre" if any(x.startswith("chifre") for x in P)
             else "osso" if "head" in P else "galho" if any(x.startswith(("arm", "hand", "finger")) for x in P) else "neve")
        sp = ""
        if nm == "head" and o == [104, 91]: sp = "orbita"
        if nm == "head" and o == [40, 91]: sp = "narina"
        MAT[c] = (m, sp); e["inflate"] = e.get("inflate") or 0
drop("arma"); drop("Hat")
for n in d["outliner"]: bino(n, [])
for i, e in enumerate(cubes_of("botões")): e["name"] = "botao"

# ================================================================== CORPO
def crust(b, F, hx, hy, hz, n, faces):      # placas de neve batida por cima das bolas, em posicoes sorteadas
    for i in range(n):
        f = faces[i % len(faces)]; a, c = rnd.uniform(-0.62, 0.62), rnd.uniform(-0.62, 0.62); s = (rnd.randint(4, 7), rnd.randint(1, 2), rnd.randint(3, 6)); j = rnd.uniform(-0.25, 0.3)
        tw = rnd.uniform(-14, 14)
        P, r = {"+x": ((hx + j, a * hy, c * hz), (0, 0, -90)), "-x": ((-hx - j, a * hy, c * hz), (0, 0, 90)), "+y": ((a * hx, hy + j, c * hz), (0, 0, 0)),
                "+z": ((a * hx, c * hy, hz + j), (90, 0, 0)), "-z": ((a * hx, c * hy, -hz - j), (-90, 0, 0))}[f]
        box(b, F.p(*P), s, "neve", F.R @ Rm(r), r=(rnd.uniform(-5, 5), tw, rnd.uniform(-5, 5)), inf=rnd.uniform(-0.2, 0.1), sp="placa", name="placa_neve")
crust("Upper", UP, 6.3, 5.7, 5.7, 11, ["+x", "-x", "+y", "+z"])
crust("Bottom", BT, 6.7, 5.7, 5.9, 18, ["+x", "-x", "+z", "+x", "-x", "+z", "-z"])
for x, y, z, L in ((-5.6, -5.2, -5.6, 4), (-4.1, -5.8, -5.4, 2.5), (5.7, -5.2, -5.2, 3.4), (3.6, -5.8, -5.4, 2), (6.4, -4.6, 2.4, 3), (-6.5, -4.6, 1.2, 2.6)): icicle("Upper", UP.p(x, y, z), L)
# presente roubado meio enterrado nas costas e galhinhos presos na neve
q = Rm((24, 31, 12)); c = BT.p(-3.6, 1.4, 6.6)
box("Bottom", c, (5, 5, 5), "papel", BT.R @ q, sp="presente", name="presente_roubado"); box("Bottom", c + BT.R @ q @ V(0, 2.1, 0), (6, 1, 6), "papel", BT.R @ q, inf=-0.15, sp="presente", name="presente_tampa")
for s in (-1, 1): box("Bottom", c + BT.R @ q @ V(s * 1.2, 3.2, 0), (2, 2, 1), "ouro", BT.R @ q, r=(0, 0, s * 28), inf=-0.15, name="presente_laco")
for x, y, z, X, Y, Z in ((5.6, 2, 5, 9, 5, 8), (-6.2, -1, 2, -9.6, 1.5, 4), (4, -4, 6, 6, -5, 10)): taper("Bottom", BT.p(x, y, z), BT.p(X, Y, Z), "galho", name="graveto")

# caixa toracica: brasa de carvao dentro do peito, com as costelas por cima
bone("coracao", "Upper", UP.p(0, 0.4, -5))
for s in (-1, 1):
    box("coracao", UP.p(s * 3.75, 0.3, -5.75), (4, 7, 1), "brasa", UP.R, r=(0, s * -8, 0), inf=0.05, name="brasa_peito")
bone("costelas", "Upper", UP.p(0, 0, -5))
for s in (-1, 1):
    for i, y in enumerate((3.2, 1.1, -1.0, -3.0)):
        k = 1 - i * 0.05
        path("costelas", [UP.p(s * 1.5, y - 0.5, -6.6), UP.p(s * 4.6 * k, y - 0.1, -7.2), UP.p(s * 7.3 * k, y + 0.7, -5.4), UP.p(s * 7.6 * k, y + 1.6, -2.0 + i * 0.4)], 1, "osso", inf=0.08 - i * 0.05, name="costela")

# manto de pelo sujo nos ombros e nas costas (pontas rasgadas)
bone("manto", "Upper", UP.p(0, 5.5, 0))
for lay, (y, L, o) in enumerate(((5.8, 4, 0.7), (6.6, 3, 0.1))):
    for s in (-1, 1):
        for z in (1.4, 4.2): box("manto", UP.p(s * (6.7 + o), y - L / 2, z + rnd.uniform(-0.3, 0.3)), (4, L, 1), "pelo", UP.R, r=(0, 90, s * (10 + 5 * lay)), inf=0.12 - lay * 0.03, sp="franja", name="pelo")
    for x in (-5.0, -1.7, 1.7, 5.0): box("manto", UP.p(x, y - L / 2 - rnd.uniform(0, 0.8), 6.5 + o), (4, L, 1), "pelo", UP.R, r=(-(10 + 5 * lay), 0, rnd.uniform(-6, 6)), inf=0.12 - lay * 0.03, sp="franja", name="pelo")
for x, z, w, l in ((-4.6, 2.8, 5, 5), (4.6, 2.8, 5, 5), (0, 4.6, 6, 4)): box("manto", UP.p(x, 6.3, z), (w, 1, l), "pelo", UP.R, r=(0, 0, -x * 1.6), inf=0.05, name="pelo_topo")
for x, z in ((-5.2, 1.5), (4.8, -1.0), (1.0, 5.2)): box("manto", UP.p(x, 7.0, z), (4, 1, 3), "neve", UP.R, r=(0, 20 * x, -x * 1.6), inf=-0.1, sp="placa", name="neve_no_manto")

# cachecol rasgado (o osso "cachecol" ja existia, vazio)
G[B["cachecol"]["uuid"]]["origin"] = [round(float(a), 3) for a in UP.p(0, 6.5, -2)]
for c_, s, r in (((0, 6.6, -5.7), (9, 2, 2), (6, 0, 2)), ((-4.9, 7.0, -2.0), (2, 2, 7), (0, 0, 5)), ((4.9, 7.0, -2.0), (2, 2, 7), (0, 0, -5)), ((0, 7.2, 1.9), (10, 3, 2), (0, 0, 0))): box("cachecol", UP.p(*c_), s, "la", UP.R, r=r, inf=0.1, name="cachecol")
for nm, x, L, sw in (("ponta_a", 5.0, 4, -7), ("ponta_b", 3.4, 3, 9)):
    a = UP.p(x, 5.4, -7.6); bone(f"cachecol_{nm}", "cachecol", a); box(f"cachecol_{nm}", a - V(0, L / 2 - 0.4, 0), (3, L, 1), "la", r=(-12, 0, sw / 3), inf=0.05 if L == 5 else -0.05, name="cachecol")
    b_ = a - V(0, L - 0.6, -0.9); bone(f"cachecol_{nm}2", f"cachecol_{nm}", b_); box(f"cachecol_{nm}2", b_ - V(0, L / 2 - 0.3, -0.3), (3, L, 1), "la", r=(-8, 0, sw), inf=-0.02 if L == 5 else -0.12, sp="franja", name="cachecol")
box("cachecol", UP.p(4.2, 5.9, -7.2), (3, 3, 2), "la", UP.R, r=(0, 0, 18), inf=0.05, name="no_do_cachecol")

# correntes: bandoleira no peito e nas costas, e o cinto dos sinos
bone("corrente_peito", "Upper", UP.p(0, 0, 0))
chain("corrente_peito", [UP.p(-6.6, 5.4, -6.4), UP.p(-2.2, 1.6, -8.0), UP.p(2.6, -2.4, -8.0), UP.p(7.6, -5.2, -5.4)])
chain("corrente_peito", [UP.p(7.6, -5.2, -5.4), UP.p(8.0, -4.6, 2), UP.p(5.6, -3.4, 7.2), UP.p(1.6, -0.4, 7.6)], start=1)
box("corrente_peito", UP.p(0.2, -0.4, -8.5), (4, 4, 1), "ferro", UP.R, r=(0, 0, 45), inf=0, sp="cadeado", name="cadeado"); box("corrente_peito", UP.p(0.2, -0.4, -8.9), (2, 2, 1), "ouro", UP.R, inf=-0.1, name="cadeado")
bone("corrente_cinto", "Upper", UP.p(0, -6.0, 0))
chain("corrente_cinto", [UP.p(-7.4, -4.6, 2.4), UP.p(-7.2, -5.6, -4.2), UP.p(-3.6, -6.3, -6.2), UP.p(0, -6.7, -6.4), UP.p(3.6, -6.3, -6.2), UP.p(7.2, -5.6, -4.2), UP.p(7.4, -4.6, 2.4)])
# sinos: pivo em cima (penduram no cinto), argola e fita
for nm, x in (("sino1", -0.3), ("sino2", -4.87), ("sino3", 4.87)):
    g = G[B[nm]["uuid"]]; o = V(*g["origin"]); t = V(x, 7.0 if nm != "sino1" else 6.2, -0.3 if nm != "sino1" else -1.1); g["origin"] = [round(float(a), 3) for a in t]
    for e in cubes_of(nm): e["name"] = "sino"
    box(nm, t + V(0, 0.5, 0), (2, 2, 1), "ferro", inf=-0.2, sp="argola", name="argola")
    for s in (-1, 1): box(nm, t + V(s * 1.1, -0.1, -1.1), (2, 1, 1), "la", r=(0, 0, s * -24), inf=-0.1, name="laco_sino")

# lista dos malcriados, pendurada no cinto
a = UP.p(-7.6, -5.0, -1.5); bone("lista", "Upper", a, (0, 0, 0))
box("lista", a + V(-0.5, -0.4, 0), (1, 1, 5), "ouro", inf=0.05, name="rolo"); box("lista", a + V(-0.6, -2.9, 0), (1, 5, 4), "papel", r=(0, 0, -6), inf=-0.3, sp="lista", name="lista")
b_ = a + V(-0.95, -5.2, 0); bone("lista_2", "lista", b_); box("lista_2", b_ + V(-0.3, -1.8, 0), (1, 4, 4), "papel", r=(0, 0, -14), inf=-0.32, sp="lista", name="lista"); box("lista_2", b_ + V(-0.9, -3.8, 0), (1, 1, 4), "papel", inf=0, name="lista_enrolada")
# feixe de varas
a = UP.p(7.9, -4.4, 0.6); bone("varas", "Upper", a)
for i, (dx, dz, L) in enumerate(((0, 0, 11), (0.8, 0.5, 9.5), (0.2, 1.1, 10.5), (-0.3, -0.8, 9), (0.9, -0.6, 10))): p = a + V(dx * 0.5, 4.2, dz * 0.6 - 0.6); path("varas", [p, a + V(dx * 0.5 + 0.7, -0.6, dz * 0.6), a + V(1.6 + dx * 1.6, 4.2 - L, 1.6 + dz * 1.9)], 1, "galho", inf=-0.18, twist=i * 20, name="vara")
box("varas", a + V(0.9, -0.4, 0), (3, 2, 3), "la", r=(12, 10, 10), inf=-0.05, name="fita_varas")

# saco de carvao apoiado nas costas
a = V(3.4, 23.2, 7.0); bone("saco", "Upper", a)
SR = Rm((-14, 14, -10)); S = lambda x, y, z: V(4.0, 17.6, 12.0) + SR @ V(x, y, z)
box("saco", S(0, -0.6, 0), (9, 8, 8), "juta", SR, inf=0.2, sp="saco", name="saco"); box("saco", S(0, -1.6, 0), (10, 5, 9), "juta", SR, r=(0, 4, 0), inf=0.05, sp="saco", name="saco"); box("saco", S(0.4, -4.6, 0.3), (8, 2, 7), "juta", SR, r=(3, 0, -3), inf=0.1, name="saco")
box("saco", S(0, 3.7, 0), (7, 2, 6), "juta", SR, inf=0.1, name="saco"); box("saco", S(0, 5.0, 0), (5, 1, 5), "corda", SR, inf=0.2, name="corda"); box("saco", S(3.0, 3.6, -3.0), (1, 4, 1), "corda", SR, r=(0, 0, 14), inf=-0.1, name="corda")
box("saco", S(-2.4, -0.4, 4.4), (4, 4, 1), "juta", SR, r=(0, 0, 9), inf=-0.15, sp="remendo", name="remendo"); box("saco", S(4.8, -0.8, 1.2), (1, 3, 4), "juta", SR, r=(-12, 0, 0), inf=-0.15, sp="remendo", name="remendo")
for x, z, ry in ((0, -2.7, 0), (0, 2.7, 180), (-2.7, 0, 90), (2.7, 0, -90)): box("saco", S(x * 1.12, 6.7, z * 1.12), (6, 3, 1), "juta", SR @ Rm((0, ry, 0)), r=(14, 0, 0), inf=-0.05, sp="boca", name="saco_boca")
for i, (x, y, z, s_, m) in enumerate(((-1.2, 6.6, -0.9, 3, "carvao"), (1.3, 6.9, 0.6, 3, "brasa"), (-0.9, 7.2, 1.5, 2, "carvao"), (1.5, 7.3, -1.4, 2, "carvao"), (0, 8.2, 0.1, 3, "carvao"), (-1.7, 8.0, 0.4, 2, "brasa"))): box("saco", S(x, y, z), (s_,) * 3, m, SR, r=(i * 31, i * 47, i * 23), inf=-0.12, name="carvao")
for p, q in ((S(-2, 5, -2.8), UP.p(-1.6, 7.6, 3)), (UP.p(-1.6, 7.6, 3), UP.p(-4.6, 7.4, -3)), (UP.p(-4.6, 7.4, -3), UP.p(-6.4, 3.4, -6.8)), (S(-4.4, -3.5, -3), UP.p(-6.9, -1.5, 4.8))): stick("saco", p, q, 1, "corda", inf=0.1, name="alca")

# ================================================================== BENGALA: nas costas (arma) e a copia na mao (arma_mao, escondida)
def cane(b, P, D, X, vis=True):      # P = meio do cabo, D = direcao do cabo (para o gancho), X = lado para onde o gancho dobra
    P, D, X = V(*P), V(*D) / np.linalg.norm(D), V(*X); X = X - D * (X @ D); X /= np.linalg.norm(X); at = lambda x, y: P + X * x + D * y
    k = dict(vis=vis, name="bengala")
    for i in range(4): stick(b, at(0, -14 + i * 7), at(0, -7 + i * 7), 3, "doce", inf=-0.1 - 0.03 * (i % 2), sp=str(i), **k)
    pts = [at(4.6 - 4.6 * math.cos(t), 14 + 4.6 * math.sin(t)) for t in [i * math.pi / 5 for i in range(6)]] + [at(9.4, 11.4)]
    for i, (p, q) in enumerate(zip(pts, pts[1:])): m = (p + q) / 2; stick(b, m + (p - m) * 1.22, m + (q - m) * 1.22, 3, "doce", inf=-0.12 - 0.04 * (i % 2), sp=str(i), **k)
    taper(b, at(0, -13.8), at(0, -17), "doce", w=3, inf=-0.45, name="bengala"); [E[c].update(visibility=vis) for c in B[b]["children"][-2:]]
    R = along(at(0, 0), at(0, 1)); 
    for y in (-3.4, -1.9, -0.4): box(b, at(0, y), (3, 1, 3), "corda", R, inf=0.18, name="cabo_enrolado", vis=vis)
    box(b, at(0, 10.6), (3, 2, 3), "la", R, inf=0.25, name="laco_bengala", vis=vis)
    n_ = np.cross(D, X)
    for s in (-1, 1): stick(b, at(0, 10.6) + n_ * 2, at(s * 3.6, 10.6 + 1.3) + n_ * 2.3, 2, "la", inf=-0.1, wz=1, name="laco_bengala", vis=vis); stick(b, at(0, 10.4) + n_ * 2, at(s * 1.8, 6.6) + n_ * 2.6, 2, "la", inf=-0.2, wz=1, sp="franja", name="laco_bengala", vis=vis)
G[B["arma"]["uuid"]]["origin"] = [round(float(a), 3) for a in UP.p(0, 1, 8.6)]
cane("arma", UP.p(-3.6, 0.2, 8.8), UP.R @ V(1, 0.95, 0), UP.R @ V(-1, 1, 0))

# ================================================================== BRACOS
def reparent(cubes, src, dst):
    for e in cubes: B[src]["children"].remove(e["uuid"]); B[dst]["children"].append(e["uuid"])
for s, arm, hand, fa, fingers in ((1, "arm", "hand", "antebraco", ("finger_1", "finger 2", "finger_3", "finger_4r")), (-1, "arm2", "hand4", "antebraco2", ("finger_9", "finger_10", "finger_11", "finger_4r4"))):
    M = lambda x, y, z: V(s * x, y, z)
    sh, el, wr = M(5.4, 18.5, -0.4), M(18.0, 21.0, 3.4), M(15.3, 4.4, -7.6)
    if s < 0:                                 # gravetos soltos do Bino: refeitos presos no galho
        for e in [e for e in cubes_of(arm) if max(b - a for a, b in zip(e["from"], e["to"])) < 6]: B[arm]["children"].remove(e["uuid"]); d["elements"].remove(E.pop(e["uuid"]))
    bone(fa, arm, el); fore = [e for e in cubes_of(arm) if e["to"][0] - e["from"][0] > 20]; reparent(fore, arm, fa)
    hn = B[hand]; B[arm]["children"].remove(hn); B[fa]["children"].append(hn); G[hn["uuid"]]["origin"] = [round(float(a), 3) for a in wr]
    at = lambda p, q, t, o=(0, 0, 0): p + (q - p) * t + V(*o)
    # casca em camadas, nos e cotovelo
    for t0, t1, w, i_ in ((0.0, 0.34, 4, -0.35), (0.3, 0.62, 3, -0.02), (0.58, 0.96, 3, -0.2)): stick(arm, at(sh, el, t0), at(sh, el, t1), w, "galho", inf=i_, twist=20 + t0 * 90, sp="casca", name="casca")
    for t0, t1, w, i_ in ((0.02, 0.3, 3, 0.05), (0.27, 0.55, 3, -0.18), (0.6, 0.86, 3, -0.1), (0.84, 1.0, 3, 0.12)): stick(fa, at(el, wr, t0), at(el, wr, t1), w, "galho", inf=i_, twist=15 + t0 * 110, sp="casca", name="casca")
    box(arm, sh, (5, 5, 5), "galho", r=(20, 30, 15), inf=-0.45, sp="no", name="no_ombro"); box(fa, el, (4, 4, 4), "galho", r=(25, 40, 10), inf=0, sp="no", name="no_cotovelo"); box(fa, el + M(0.6, 0.6, 0.4), (3, 3, 3), "galho", r=(50, 10, 35), inf=0.1, sp="no", name="no_cotovelo")
    # cipo enrolado no antebraco
    ax = along(el, wr); path(fa, [at(el, wr, t) + ax @ V(2.0 * math.cos(t * 13), 0, 2.0 * math.sin(t * 13)) for t in np.linspace(0.05, 0.95, 9)], 1, "galho", inf=-0.12, name="cipo")
    # gravetos com galhinho
    for b_, p, v, L in ((arm, at(sh, el, 0.35), M(0.1, 1, 0.5), 4), (arm, at(sh, el, 0.7), M(0.4, -0.5, 1), 4), (fa, el, M(0.7, 1.1, 0.8), 6), (fa, el, M(1, 0.35, 0.1), 4), (fa, at(el, wr, 0.33), M(1, 0.1, 0.6), 4), (fa, at(el, wr, 0.66), M(-0.7, 0.4, 1), 3.5)):
        v = v / np.linalg.norm(v); e_ = p + v * L; taper(b_, p, e_, "galho", inf=-0.05, name="graveto"); f_ = p + v * L * 0.55; taper(b_, f_, f_ + (v + M(-0.3, 0.7, -0.5)) * L * 0.36, "galho", inf=-0.18, name="graveto")
    # neve por cima e pingentes embaixo
    for t, w in ((0.3, 4), (0.62, 3)): box(arm, at(sh, el, t, (0, 1.6, 0)), (w, 1, 3), "neve", along(sh, el) @ Rm((0, 0, 90 * s)), inf=-0.05, sp="placa", name="neve_no_galho", r=(0, 0, 180 if s < 0 else 0))
    box(fa, el + V(0, 2.0, 0), (4, 1, 4), "neve", r=(0, 25, 5 * s), inf=-0.1, sp="placa", name="neve_no_galho")
    for t, L in ((0.28, 2.6), (0.46, 4), (0.6, 2.2), (0.84, 3.2)): icicle(arm, at(sh, el, t, (0, -1.1, 0.2)), L)
    # algema com corrente partida
    k = 0.6; c = at(el, wr, k); R = along(el, wr); nm = "corrente_e" if s > 0 else "corrente_d"
    box(fa, c, (4, 2, 4), "ferro", R, inf=0.22, sp="algema", name="algema"); box(fa, at(el, wr, k + 0.05), (5, 1, 5), "ferro", R, inf=-0.1, sp="algema", name="algema"); box(fa, at(el, wr, k - 0.05), (5, 1, 5), "ferro", R, inf=-0.1, sp="algema", name="algema")
    p, par = c + V(s * 1.6, -1.6, 1.6), fa
    for i in range(3 if s > 0 else 2):
        b_ = f"{nm}{i + 1}"; bone(b_, par, p); chain(b_, [p, p - V(0, 5.2 if i == 0 else 2.6, 0)], start=i); p = p - V(0, 5.2 if i == 0 else 2.6, 0); par = b_
    if s < 0: chain(fa, [at(el, wr, t) + ax @ V(2.4 * math.cos(t * 26), 0, 2.4 * math.sin(t * 26)) for t in np.linspace(0.16, 0.46, 9)], inf=-0.3)
    # palma e garras
    box(hand, M(15.0, 4.8, -6.9), (4, 3, 4), "galho", r=(20, 30, 0), inf=-0.1, sp="no", name="palma"); box(hand, M(14.8, 5.6, -7.6), (3, 2, 3), "galho", r=(10, 60, 10), inf=0.1, sp="no", name="palma")
    for f in fingers:
        two = cubes_of(f); (a0, a1), (b0, b1) = ends(two[0]), ends(two[1])
        far = lambda p, q: (p, q) if np.linalg.norm(p - a0) + np.linalg.norm(p - a1) < np.linalg.norm(q - a0) + np.linalg.norm(q - a1) else (q, p)
        k0, tip = far(b0, b1); box(f, k0, (2, 2, 2), "galho", r=(30, 40, 20), inf=-0.2, sp="no", name="junta")
        u = (tip - k0) / np.linalg.norm(tip - k0); stick(f, tip - u * 3.4, tip - u * 0.2, 2, "garra", inf=-0.42, twist=45, name="garra"); stick(f, tip - u * 0.8, tip + u * 0.9, 1, "garra", inf=-0.12, twist=45, sp="ponta", name="garra")
bone("arma_mao", "hand", (15.0, 4.0, -9.0)); cane("arma_mao", (15.0, 3.6, -9.4), (-1, 0.12, -0.35), (0, 1, 0.2), vis=False)

# ================================================================== CABECA
ex = [e for e in cubes_of("head") if e["uv_offset"] == [24, 91]]
bone("mandibula", "head", (0, 23.0, -5.6)); reparent(ex, "head", "mandibula"); [E[e["uuid"]].update(name="queixo") for e in ex]
for e in ex: MAT[e["uuid"]] = ("osso", "")
for s in (-1, 1):
    path("mandibula", [(s * 2.9, 23.6, -5.4), (s * 2.7, 21.3, -7.0), (s * 1.7, 20.9, -12.4)], 1, "osso", inf=0.22, name="mandibula")
    for i, z in enumerate((-8.4, -9.7, -11.0, -12.2)): box("mandibula", (s * (2.45 - i * 0.24), 21.9, z), (1, 1, 1), "dente", r=(0, 0, s * 8), inf=-0.18, name="dente")
    taper("mandibula", (s * 1.2, 21.2, -13.0), (s * 1.7, 24.0, -14.0), "dente", inf=0.02, name="presa")
    for i, (z, y) in enumerate(((-9.4, 23.7), (-10.8, 23.1), (-12.2, 22.6), (-13.5, 22.1))): box("head", (s * (2.0 - i * 0.12), y, z), (1, 2, 1), "dente", r=(0, 0, s * 6), inf=-0.2 - 0.03 * (i % 2), name="dente")
    # sobrancelha, maca do rosto, orelha
    pass; stick("head", (s * 1.8, 23.8, -10.6), (s * 3.9, 23.6, -6.0), 1, "osso", inf=0.3, name="maca_rosto")
    nm = "orelha_e" if s > 0 else "orelha_d"; p = V(s * 3.4, 25.4, -2.2); bone(nm, "head", p); stick(nm, p, p + V(s * 4.6, -1.6, 1.0), 3, "pelo", inf=-0.15, wz=1, twist=90, name="orelha"); stick(nm, p + V(s * 4.2, -1.5, 1.0), p + V(s * 6.4, -3.0, 1.2), 2, "pelo", inf=-0.2, wz=1, twist=90, sp="franja", name="orelha")
box("mandibula", (0, 20.9, -12.6), (3, 1, 2), "osso", r=(-6, 0, 0), inf=0.1, name="queixo")
stick("head", (0, 27.9, -9.6), (0, 26.0, -15.0), 1, "osso", inf=0.12, sp="racha", name="osso_nariz")
# olhos em brasa dentro das orbitas
bone("olhos", "head", (0, 26.8, -8))
for s in (-1, 1):
    R = Rm((-8, s * -14, s * 26)); c = V(s * 2.25, 26.9, -9.25)
    box("head", c, (4, 3, 1), "osso", R, inf=0.05, sp="olheira", name="orbita"); box("olhos", c + R @ V(-s * 0.2, -0.1, -0.3), (2, 1, 1), "olho", R, inf=0.0, name="olho")
    stick("head", c + R @ V(-s * 2.2, 1.35, -0.45), c + R @ V(s * 2.6, 1.55, -0.1), 1, "osso", inf=0.12, name="sobrancelha"); stick("head", c + R @ V(s * 2.4, 1.5, 0), c + R @ V(s * 4.2, 2.6, 1.8), 1, "osso", inf=0.0, name="sobrancelha")
# lingua comprida (3 partes) e barba de pelo com gelo
bone("lingua", "mandibula", (0, 22.4, -9.5)); box("lingua", (0, 22.3, -11.8), (2, 1, 6), "lingua", r=(4, 0, 0), inf=-0.1, name="lingua")
bone("lingua_2", "lingua", (0, 22.0, -14.6)); box("lingua_2", (0.1, 20.3, -15.2), (2, 4, 1), "lingua", r=(8, 0, 4), inf=-0.08, name="lingua")
bone("lingua_3", "lingua_2", (0.2, 18.5, -15.5)); box("lingua_3", (0.4, 17.0, -15.4), (2, 3, 1), "lingua", r=(-14, 0, 10), inf=-0.16, sp="fina", name="lingua")
bone("barba", "mandibula", (0, 20.8, -11.6))
for x, z, L, r in ((0, -12.0, 6, 0), (-1.2, -10.8, 5, -8), (1.2, -10.8, 5, 8)): box("barba", (x, 20.8 - L / 2, z), (2, L, 2), "pelo", r=(10, 0, r), inf=-0.15, sp="franja", name="barba")
for x, z, L in ((-1.9, -9.4, 3), (1.9, -9.4, 2.4), (0.4, -9.4, 3.6)): icicle("barba", (x, 20.9, z), L)
for i in range(3): p = V(0, 24.6, -0.6) + V(0, -1.7, 1.6) * i; box("head", p, (3, 1, 3), "osso", r=(-45, 0, 0), inf=0.15 - i * 0.05, name="vertebra"); box("head", p + V(0, 1.3, 1.3), (1, 2, 1), "osso", r=(45, 0, 0), inf=-0.1, name="vertebra")

# chifres: pontas nas palmas, gelo, neve; pisca-pisca roubado e uma bola quebrada
for s, b_ in ((1, "chifre costas"), (-1, "chifre_costas2")):
    for e in cubes_of(b_):
        f, t, o, R = V(*e["from"]), V(*e["to"]), V(*e["origin"]), Rm(e["rotation"]); c = o + R @ ((f + t) / 2 - o); z_ = R @ V(0, 0, 1); x_ = R @ V(1, 0, 0); hz = (t - f)[2] / 2
        out = x_ if (x_[0] > 0) == (s > 0) else -x_
        if (t - f)[1] == 2 and hz >= 2 and c[1] < 32: taper(b_, c + out * 3.2, c + out * 5.6 + V(0, 1.7, 0) - z_ * 0.4, "chifre", w=2, inf=-0.4, name="ponta_chifre")
        if c[2] > 3.5:
            for x, L in ((-2.4, 2.4), (0.2, 5.0), (2.9, 3.6)) if c[1] > 32 else (): p = c + z_ * 2.1 + out * x; taper(b_, p, p + z_ * L + out * (x * 0.28), "chifre", w=2, inf=-0.35, name="ponta_chifre")
    icicle(b_, (s * 9.6, 27.5, -2.6), 3); icicle(b_, (s * 7.2, 27.4, -3.0), 2); box(b_, (s * 8.2, 29.0, -2.2), (4, 1, 2), "neve", r=(0, s * 8, s * 7), inf=-0.1, sp="placa", name="neve_no_chifre")
bone("luzes", "head", (0, 33, 4))
wire = [V(9.0, 30.4, 0.8), V(7.6, 32.4, 2.6), V(5.0, 34.0, 3.4), V(2.6, 32.2, 3.0), V(0, 31.3, 2.6), V(-2.6, 32.2, 3.0), V(-5.0, 34.0, 3.4), V(-7.4, 32.0, 2.4), V(-9.4, 30.0, 0.6), V(-10.6, 26.6, 0.4), V(-10.2, 23.4, 0.2)]
path("luzes", wire, 1, "fio", inf=-0.33, name="fio")
for i, p in enumerate(wire): box("luzes", p - V(0, 0.9, 0.2), (1, 2, 1), "luz", r=(0, i * 40, (i % 3 - 1) * 14), inf=-0.02, sp=("verm", "verde", "azul", "ouro", "apagada")[i % 5], name="lampada"); box("luzes", p, (1, 1, 1), "fio", inf=-0.12, name="soquete")
p = V(11.6, 29.8, -8.8); bone("enfeite", "head", p); stick("enfeite", p, p - V(0, 2.4, 0), 1, "ouro", inf=-0.35, name="fio_enfeite"); box("enfeite", p - V(0, 2.6, 0), (2, 1, 2), "ouro", inf=-0.25, name="enfeite"); box("enfeite", p - V(0, 4.5, 0), (3, 3, 3), "bola", inf=0.1, name="enfeite"); box("enfeite", p - V(0, 4.5, 0), (4, 2, 2), "bola", inf=-0.15, name="enfeite"); box("enfeite", p - V(0, 4.5, 0), (2, 2, 4), "bola", inf=-0.15, name="enfeite")

# cartola amassada
H = Frame((0, 29.3, -4.2), (4, 0, -5)); G[B["Hat"]["uuid"]]["origin"] = [0, 28.6, -4.2]
def hb(c, s, m, r=(0, 0, 0), **k): return box("Hat", H.p(*c), s, m, H.R, r=r, **k)
hb((0, 0, 0), (8, 1, 8), "cartola", inf=-0.05, sp="aba", name="aba"); hb((3.9, 0.3, 0), (1, 1, 7), "cartola", (0, 0, 25), inf=-0.1, name="aba"); hb((-3.9, 0.3, 0), (1, 1, 7), "cartola", (0, 0, -25), inf=-0.1, name="aba")
hb((0, 1.9, 0), (5, 3, 5), "cartola", name="copa"); hb((0, 1.3, 0), (5, 1, 5), "la", inf=0.18, name="fita"); hb((1.3, 1.4, -2.75), (2, 2, 1), "ouro", inf=-0.1, sp="fivela", name="fivela")
hb((-0.2, 3.9, 0.2), (5, 3, 5), "cartola", (4, 5, 5), inf=-0.12, sp="furo", name="copa"); hb((-0.7, 5.9, 0.6), (5, 2, 5), "cartola", (9, -4, 13), inf=0.08, name="copa"); hb((-1.0, 7.1, 0.8), (6, 1, 6), "cartola", (9, -4, 13), inf=-0.1, sp="topo", name="copa_topo")
hb((-1.4, 7.8, 1.0), (4, 1, 4), "neve", (9, 12, 13), inf=-0.05, sp="placa", name="neve_na_cartola"); hb((-2.6, 0.8, 2.2), (3, 1, 3), "neve", (0, 20, 0), inf=0, sp="placa", name="neve_na_cartola")
for x, r in ((-2.5, 28), (-0.9, -20)): hb((x, 2.0, -2.9), (3, 2, 1), "azevinho", (0, 0, r), inf=-0.15, name="azevinho")
for x, y in ((-2.0, 1.5), (-1.3, 2.0), (-1.7, 2.6)): hb((x, y, -3.5), (1, 1, 1), "bola", inf=-0.12, name="azevinho_fruta")

# monte de neve que ele arrasta (fica no chao)
bone("rastro", "bone", (0, 0, 7))
for x, z, s, y in ((-6.2, 5, (5, 2, 6), 0.7), (6.2, 6, (5, 2, 6), 0.6), (0, 12.6, (9, 2, 5), 0.7), (-5.2, 11.4, (5, 1, 4), 0.4), (5.0, 11.8, (5, 1, 4), 0.4), (0, 0.6, (7, 1, 3), 0.3), (2.8, 15.6, (4, 1, 4), 0.2), (-2.2, 16.4, (5, 1, 3), 0.1)): box("rastro", (x, y, z), s, "neve", r=(rnd.uniform(-5, 5), rnd.uniform(-20, 20), rnd.uniform(-6, 6)), inf=-0.05, sp="placa", name="rastro_neve")

# ================================================================== PARTICULAS (ossos pequenos)
bone("particulas", "bone", (0, 16, 0)); PN = []
for i in range(14):
    a = i / 14 * 2 * math.pi; r = 15 + 5 * (i * 7 % 5) / 4; y = 3 + (i * 11 % 14) / 13 * 26; p = V(r * math.cos(a), y, r * math.sin(a)); nm = f"p_neve_{i + 1}"; bone(nm, "particulas", p); PN.append((nm, a, r, y))
    s = 2 if i % 3 == 0 else 1
    if s == 2: box(nm, p, (3, 3, 1), "floco", inf=-0.3, name="floco"); box(nm, p, (3, 3, 1), "floco", r=(0, 90, 0), inf=-0.31, name="floco")
    else: box(nm, p, (1, 1, 1), "faisca", r=(45, 45, 0), inf=-0.15, sp="neve", name="floco")
bone("p_saco", "saco", S(0, 8, 0)); PB = []
for i in range(9): nm = f"p_brasa_{i + 1}"; p = S(rnd.uniform(-2, 2), 8.4, rnd.uniform(-2, 2)); bone(nm, "p_saco", p); PB.append(nm); box(nm, p, (1, 1, 1), "faisca", r=(45, 45, 0), inf=-0.12 - 0.05 * (i % 3), sp="brasa", name="brasa")
PO = []
for s in (-1, 1):
    for i in range(4): nm = f"p_olho_{'e' if s > 0 else 'd'}{i + 1}"; p = V(0, 26.2, -3.7); bone(nm, "olhos", p); PO.append((nm, s)); box(nm, p, (1, 1, 1), "faisca", r=(0, 45, 45), inf=-0.1 - 0.05 * i, sp="brasa", name="fogo_olho")
PF = []
for i in range(5): nm = f"p_bafo_{i + 1}"; p = V(0, 26.2, -3.7); bone(nm, "head", p); PF.append(nm); box(nm, p, (3, 3, 3), "bafo", r=(i * 20, i * 35, 10), inf=-0.4, name="bafo")
PC = []
for i in range(5): nm = f"p_peito_{i + 1}"; s = -1 if i % 2 else 1; p = UP.p(s * (3.2 + i * 0.5), rnd.uniform(-2, 2), -7.4); bone(nm, "coracao", p); PC.append(nm); box(nm, p, (1, 1, 1), "faisca", r=(45, 45, 0), inf=-0.2, sp="brasa", name="brasa")

# ================================================================== UV 256x256
RES = 256
def size(e): return tuple(max(1, int(math.floor(b - a + 1e-3))) if b - a > 1e-3 else 0 for a, b in zip(e["from"], e["to"]))
keys, seen = {}, {}
VAR = {"neve": 2, "galho": 2, "osso": 2, "ferro": 1}
for e in d["elements"]:
    m, sp = MAT[e["uuid"]]; s = size(e); b0 = (m, sp) + s; c = seen.get(b0, 0); seen[b0] = c + 1
    keys.setdefault(b0 + (c % VAR.get(m, 1),), []).append(e)
x = y = shelf = 0; place = {}
for k in sorted(keys, key=lambda k: (-(k[3] + k[4]), -(k[2] + k[4]), str(k))):
    w, h, dd = k[2:5]; fw, fh = 2 * (w + dd), h + dd
    if x + fw > RES: x, y, shelf = 0, y + shelf, 0
    place[k] = (x, y); x += fw; shelf = max(shelf, fh)
assert y + shelf <= RES, f"nao coube: {y + shelf}"
def fuv(u, v, w, h, dd):
    return {"north": [u + dd, v + dd, u + dd + w, v + dd + h], "east": [u, v + dd, u + dd, v + dd + h], "south": [u + 2 * dd + w, v + dd, u + 2 * dd + 2 * w, v + dd + h],
            "west": [u + dd + w, v + dd, u + 2 * dd + w, v + dd + h], "up": [u + dd + w, v + dd, u + dd, v], "down": [u + dd + 2 * w, v, u + dd + w, v + dd]}

# ================================================================== pintura: tons de uma paleta curta (pixel art), com ruido em manchas
H_ = lambda s: [tuple(int(h[i:i + 2], 16) for i in (0, 2, 4)) for h in s.split()]
PAL = {"neve": H_("7f97ba a5bcd8 c6d8ea dfeaf5 f0f6fc ffffff"), "galho": H_("1a100c 2b1c15 402c20 573e2c 70533a 8a6b4c"), "osso": H_("4a3828 7a6447 a89068 cdb98e e6d8b2 f6eed4"),
       "chifre": H_("2c1c12 4b3420 6d4f31 8f6c44 b08c5e cfb085"), "cartola": H_("08070d 12101a 1d1a29 2b273b 3d3852 524c6b"), "ouro": H_("4a2c0a 805411 b98019 e3af33 f8d966 fff3b4"),
       "ferro": H_("101116 20222a 353842 50545f 727783 9aa0ac"), "carvao": H_("060608 0f0f13 1a1a20 2a2a32 41414c 5e5e6c"), "brasa": H_("240604 5e1006 a82508 ea5412 ff9226 ffd668"),
       "juta": H_("33230f 54391c 77532c 987041 b58d58 cfab78"), "corda": H_("4a3418 6e5028 95723c b99655 d4b578 e8d09a"), "la": H_("2e0409 540911 83131d ab2129 c93a39 e05d52"),
       "pelo": H_("0c0807 1a110e 2b1d17 402d23 594133 755846"), "gelo": H_("4f8fc4 79b4de a3d3f0 c9e8fa e6f6ff ffffff"), "papel": H_("6b5836 9c8556 c7b07d dfcd9f efe2bd fbf4da"),
       "garra": H_("0d0a0c 1b1518 2e2529 463a3e 65565a 8a797c"), "dente": H_("6e5a36 a88f5e d4c08e ebdfb8 f8f1d8 ffffff"), "lingua": H_("35061a 5c0f2b 861c3d ad3052 cc5270 e58199"),
       "fio": H_("06140a 0c2412 14361c 1d4a27 2a6034 3b7a45"), "azevinho": H_("06200e 0c3a19 145526 1f7335 319248 55b566"), "bola": H_("38040c 6e0a16 a81522 d8303a f26a66 ffc0b4"),
       "olho": H_("7a0c04 c81c08 ff3a10 ff7a24 ffc04e fff2b0"), "bafo": H_("9fb4cc b9cbdf d0deec e2ecf5 f1f7fc ffffff"), "floco": H_("8cc0e8 b4d8f4 d4eafb eaf6ff ffffff ffffff")}
PAL["faisca"] = PAL["floco"]
LUZ = {"verm": H_("8a0c0c e02020 ff6a50 ffd0b8"), "verde": H_("0a6a1c 22c03c 76f07a dcffd0"), "azul": H_("0c3a9a 2a78f0 7ab8ff dceeff"), "ouro": H_("9a6204 f0a818 ffd860 fff6c8"), "apagada": H_("14161a 22262c 343a42 4c545e")}
im = Image.new("RGBA", (RES, RES), (0, 0, 0, 0)); gl = Image.new("RGBA", (RES, RES), (0, 0, 0, 0)); px, gx = im.load(), gl.load()
nr = np.random.RandomState(24)
def blotch(w, h, k=3):          # ruido em manchas, -1..1
    g = nr.uniform(-1, 1, (h // k + 3, w // k + 3)); o = np.zeros((h, w))
    for j in range(h):
        for i in range(w):
            a, b = j / k, i / k; j0, i0 = int(a), int(b); fa, fb = a - j0, b - i0; fa, fb = fa * fa * (3 - 2 * fa), fb * fb * (3 - 2 * fb)
            o[j, i] = (g[j0, i0] * (1 - fb) + g[j0, i0 + 1] * fb) * (1 - fa) + (g[j0 + 1, i0] * (1 - fb) + g[j0 + 1, i0 + 1] * fb) * fa
    return o
def paint(k, face, r):
    m, sp, bw, bh, bd, var = k; x0, y0, x1, y1 = min(r[0], r[2]), min(r[1], r[3]), max(r[0], r[2]), max(r[1], r[3]); w, h = x1 - x0, y1 - y0
    if w <= 0 or h <= 0: return
    side = face not in ("up", "down"); N = blotch(w, h); f = nr.uniform(-1, 1, (h, w)); P = PAL.get(m)
    fs = {"up": 0.7, "down": -1.1, "north": 0.1, "south": -0.1, "east": -0.15, "west": -0.15}[face]
    crack = {}
    if (m == "neve" and w > 9 and h > 9) or sp == "racha" or (m == "osso" and w * h > 14):      # rachaduras
        for _ in range(2 if m == "neve" else 1):
            i, j = nr.randint(w), nr.randint(h)
            for _ in range(nr.randint(3, 8)):
                if 0 <= i < w and 0 <= j < h: crack[(i, j)] = 1
                j += 1; i += nr.randint(-1, 2)
    for j in range(h):
        for i in range(w):
            t = j / max(1, h - 1); edge = i in (0, w - 1) or j in (0, h - 1); glow = None; al = 255
            q = 2.6 + fs + N[j, i] * 0.8 + f[j, i] * 0.28 - (0.9 * (t - 0.4) if side else 0)
            if m == "neve":
                q = 3.7 + fs * 1.1 + N[j, i] * 0.7 + f[j, i] * 0.2 - (1.0 * t if side else 0)
                if sp == "placa": q += 0.55 + (0.5 if side and j == 0 else 0)
                if (i, j) in crack: q -= 1.6
                if f[j, i] > 0.96: q = 5
            elif m in ("galho", "chifre"):
                lng = i if h >= w else j; grain = [0, -1.0, 0.35, 0.1, -0.7, 0.5][(lng * 2 + var * 3 + (1 if N[j, i] > 0.35 else 0)) % 6]
                q = 2.5 + fs * 0.6 + grain * (0.9 if m == "galho" else 0.6) + N[j, i] * 0.5 - (0.3 * t if m == "galho" else 0)
                if sp == "no" and w >= 3 and h >= 3:
                    dist = max(abs(i - (w - 1) / 2), abs(j - (h - 1) / 2)); q = 2.4 + (1.1 if int(dist) % 2 else -0.9) + f[j, i] * 0.3
                if sp == "casca" and f[j, i] > 0.86: q = 4.4
                if m == "chifre" and (j if h >= w else i) % 4 == 3: q -= 0.55
            elif m == "osso":
                q = 3.7 + fs * 0.9 + N[j, i] * 0.7 - (1.1 * t if side else 0)
                if (i, j) in crack: q = 1.0
                if sp == "olheira" and face == "north" and 0 < i < w - 1 and j > 0: q = -1
                if sp == "narina" and face == "north" and 0 < j < h - 0 and i != 0 and i != w - 1: q = -1
            elif m == "cartola":
                q = 1.9 + fs * 0.8 + N[j, i] * 0.7
                if edge and sp in ("aba", "topo"): q += 1.0
                if sp == "furo" and face == "north" and (i, j) in ((3, 1), (4, 1), (4, 2)): q = -1
                if sp == "furo" and face == "north" and (i, j) in ((2, 1), (3, 2), (5, 1), (4, 0)): q = 4
            elif m == "ouro":
                q = 3.5 + fs - 1.6 * (t if side else 0) + f[j, i] * 0.2 + (1.4 if side and i == max(0, w // 2 - 1) and j < h - 1 else 0)
                if sp == "fivela" and face == "north": q = 4
            elif m == "ferro":
                q = 2.6 + fs + N[j, i] * 0.7 + (0.8 if j == 0 else 0)
                if sp == "elo":
                    if face in ("north", "south"):
                        q = 3.2 - 0.6 * t + (0.9 if i == 0 or j == 0 else -0.3)
                        if i == 1 and 0 < j < 3: al = 0
                    if (f[j, i] > 0.7): P_ = H_("5a2c14 7a3e1c"); q = None
                if sp == "argola" and face in ("north", "south"): q = 3.5
                if sp == "algema" and w >= 4 and (i % 3 == 1) and j == h // 2 and side: q = 4.8
                if sp == "cadeado" and face == "north" and (i in (0, 3) or j in (0, 3)): q = 4.2
            elif m == "carvao": q = 1.7 + fs + (1.4 if f[j, i] > 0.55 else -0.6 if f[j, i] < -0.5 else 0) + (1.0 if i == 0 and j == 0 else 0)
            elif m == "brasa":
                v = abs(N[j, i] * 1.6 + f[j, i] * 0.4); q = 4.6 - v * 6.5
                if q < 0.6: glow = 0; q = None; P_ = PAL["carvao"][1:3]
                else: glow = 1
            elif m in ("juta", "corda"):
                wv = 0.3 if (i + j) % 2 else -0.2; q = 2.8 + fs * 0.8 + wv + N[j, i] * 0.8 - (0.8 * t if side else 0)
                if m == "corda": q = 3 + fs * 0.6 + (0.9 if (i + j * 2) % 3 == 0 else -0.6)
                if sp == "remendo": q += 0.7 if not edge else (-1.6 if (i + j) % 2 else 1.2)
                if sp == "saco" and side and N[j, i] < -0.55: q -= 0.6
                if sp == "boca" and side and j == 0 and i % 3 == 1: al = 0
            elif m == "la":
                q = 2.7 + fs * 0.7 + (0.45 if j % 2 else -0.25) + (0.25 if i % 3 == 0 else 0) + N[j, i] * 0.6
            elif m == "pelo": q = 2.3 + fs * 0.7 + [0.9, -0.8, 0.2, -0.3, 1.2][(i * 2 + int(abs(N[j, 0]) * 1.5)) % 5] - 0.7 * t
            elif m == "gelo": q = 4.4 - 1.4 * t + (0.8 if i == 0 else 0) + f[j, i] * 0.3
            elif m == "papel":
                q = 3.8 + fs * 0.6 + N[j, i] * 0.6
                if sp == "lista" and w == 4 and side:
                    if j % 2 == 1 and i < 3 + (j % 4 == 1): q = 0.4
                    if j % 4 == 3 and i == 0: q = None; P_ = H_("a81522 c93a39")
                if sp == "presente":
                    q = 2.4 + fs * 0.7 + N[j, i] * 0.5; P = PAL["azevinho"]
                    if (i == w // 2) or (not side and j == h // 2): q = 3.4 + fs * 0.4; P = PAL["ouro"]
            elif m == "doce":
                b = (i + j + (0 if side else 1)) % 6 if side else (i + j) % 6
                P = H_("5c0a14 8e121e c21e2c e23c42 f06a68 ff9c96") if b < 3 else H_("8f8a92 b8b2b6 dcd6d6 f1ecea fbf8f6 ffffff")
                q = 3.0 + fs * 0.7 + (0.9 if i == 0 else 0) - (0.5 if i == w - 1 else 0) + N[j, i] * 0.4
                if f[j, i] > 0.93: q -= 1.5
            elif m == "olho": q = (4 if i == 0 else 2) if not sp else 2 + f[j, i] * 0.6; glow = 1
            elif m == "luz":
                P = LUZ[sp]; q = 1.9 - 1.0 * t + (0.4 if i == 0 else 0); glow = 0 if sp == "apagada" else 1
            elif m == "bola": q = 2.8 + fs - 1.0 * (t if side else 0) + (2.2 if (i, j) == (0, 0) and w > 1 else 0)
            elif m == "bafo":
                q = 3.8 + fs * 0.4 + f[j, i] * 0.5
                if w == 3 and (i, j) in ((0, 0), (2, 0), (0, 2), (2, 2)): al = 0
            elif m == "floco":
                q = 4; al = 255 if face in ("north", "south") and (i == 1 or j == 1) else 0
                glow = 1 if al else None
            elif m == "faisca":
                P = PAL["olho"] if sp == "brasa" else PAL["floco"]; q = 4; glow = 1 if sp == "brasa" else None
            elif m in ("garra", "dente", "lingua"): q = (2.4 if m == "garra" else 3.6 if m == "dente" else 2.8) + fs * 0.7 - (1.2 * t if side else 0) + (0.9 if i == 0 else 0) + f[j, i] * 0.2 - (1.3 if m == "lingua" and i == w // 2 and w == 2 and face in ("up", "north") else 0)
            # borda escura leve nos cantos (volume), menos em coisas pequenas
            if q is not None and edge and w > 3 and h > 3 and m not in ("brasa", "olho", "luz", "doce", "ferro", "cartola") and sp != "placa": q -= 0.35
            if sp == "franja" and side and h >= 3:           # barra rasgada
                cut = [0, 2, 1, 0, 1, 2, 0][(i * 3 + var + w) % 7]
                if j >= h - cut: al = 0
            if sp == "franja" and face == "down": al = 0
            if q is None: c = P_[int(f[j, i] > 0) % len(P_)]
            elif q == -1: c = (12, 6, 8)
            else: c = P[max(0, min(len(P) - 1, int(round(q))))]
            px[x0 + i, y0 + j] = c + (al,)
            if glow and al: gx[x0 + i, y0 + j] = c + (255,)
for k, els in keys.items():
    u, v = place[k]; F = fuv(u, v, *k[2:5])
    for f_, r in F.items(): paint(k, f_, r)
    for e in els:
        e["uv_offset"] = [u, v]; e["box_uv"] = True; e["name"] = {"cube": "neve" if k[0] == "neve" else k[0], "head": "caveira"}.get(e["name"], e["name"])
        for f_ in F: e["faces"][f_] = {"uv": F[f_], "texture": 0}
def b64(i): b = io.BytesIO(); i.save(b, "PNG"); return "data:image/png;base64," + base64.b64encode(b.getvalue()).decode()
d["textures"][0].update(name="krampus_v2.png", width=RES, height=RES, uv_width=RES, uv_height=RES, source=b64(im), uuid=U()); d["resolution"] = {"width": RES, "height": RES}

# ================================================================== ANIMACOES (no Blockbench 5: X positivo leva o braco para a frente/cima)
sin, pi = math.sin, math.pi
def kf(ch, t, v, ip="catmullrom"): return {"channel": ch, "data_points": [{"x": str(round(float(v[0]), 3)), "y": str(round(float(v[1]), 3)), "z": str(round(float(v[2]), 3))}], "uuid": U(), "time": round(t, 4), "color": -1, "interpolation": ip}
class Anim:
    def __init__(s, name, L, loop): s.name, s.L, s.loop, s.tr = name, L, loop, {}
    def keys(s, b, ch, pts, ip="catmullrom"): s.tr.setdefault(b, []).extend(kf(ch, t, v, ip) for t, v in pts)
    def fn(s, b, ch, f, n=8): s.keys(b, ch, [(i * s.L / n, f(i / n)) for i in range(n + 1)])
    def out(s): return {"uuid": U(), "name": "animation.krampus." + s.name, "loop": s.loop, "override": False, "length": s.L, "snapping": 20, "selected": False, "group_name": "", "scope": 0, "anim_time_update": "", "blend_weight": "", "start_delay": "", "loop_delay": "",
                       "animators": {B[b]["uuid"]: {"name": b, "type": "bone", "rotation_global": False, "quaternion_interpolation": False, "keyframes": k} for b, k in s.tr.items()}}
Z = (0, 0, 0)
def life(A, b, phase, n, move, size):          # particula: nasce pequena, anda, some; n vidas por ciclo (loop sem emenda)
    P = A.L / n; ks = []
    for c in range(-1, n + 1):
        for u in (0, 0.15, 0.4, 0.7, 0.985):
            ks.append(((c + phase + u) * P, u))
        ks.append(((c + phase + 0.99) * P, 0))
    ks = sorted(ks)
    def val(t):
        u = (t / P - phase) % 1.0; k = u / 0.985 if u < 0.985 else 0.0; return k
    ts = sorted({0.0, A.L} | {round(t, 4) for t, _ in ks if 0 < t < A.L})
    sc = lambda k: max(0.001, size * (min(1, k / 0.15) * (1 if k < 0.55 else max(0, 1 - (k - 0.55) / 0.45))))
    A.keys(b, "position", [(t, move(val(t))) for t in ts], "linear"); A.keys(b, "scale", [(t, (sc(val(t)),) * 3) for t in ts], "linear")
def particles(A, snow=1.0, fire=1.0, breath=1, wind=0.0, n=None):
    n = n or max(1, round(A.L / 1.6))
    for i, (b, a, r, y) in enumerate(PN):
        def mv(k, a=a, r=r, y=y, i=i): aa = a + k * (1.1 + wind); rr = r * (1 - 0.12 * k); return (rr * math.cos(aa) - r * math.cos(a), 5 - 11 * k + 1.2 * sin(k * 9 + i), rr * math.sin(aa) - r * math.sin(a))
        life(A, b, (i * 0.381) % 1, max(1, n // 2), mv, (1.0 + 0.25 * (i % 3)) * snow); A.fn(b, "rotation", lambda q, i=i: (0, 360 * q * (1 if i % 2 else -1), 0), 4)
    for i, b in enumerate(PB): life(A, b, (i * 0.618) % 1, n, lambda k, i=i: (1.6 * sin(k * 7 + i * 2) * k, k * (9 + i % 4 * 2) * (0.7 + 0.3 * fire), 1.5 * math.cos(k * 6 + i) * k + 3 * k), 1.1 * fire)
    for i, (b, s) in enumerate(PO): life(A, b, ((i % 4) * 0.25 + (0.12 if s > 0 else 0)) % 1, 2 * n, lambda k, s=s, i=i: (s * (3.3 + k * 4.5), 0.9 + k * 2.6 + 0.4 * sin(k * 8 + i), -6.2 + k * 3.4), 1.0 * fire)
    for i, b in enumerate(PC): life(A, b, (i * 0.29) % 1, n, lambda k, i=i: (sin(k * 6 + i) * 0.7, k * 6, -k * 1.6), 0.9 * fire)
    for i, b in enumerate(PF): life(A, b, (i * 0.13) % 1 if breath > 1 else (0.1 + i * 0.17) % 1, n if breath > 1 else max(1, n // 2), lambda k, i=i: ((i - 2) * 0.9 * k * breath, -3.2 - 1.2 * k + 2.6 * k * k, -11.5 - 6.5 * k * breath), 0.75 + 0.25 * breath)
def sway(A, b, ax, amp, cyc, ph=0.0, base=0.0, n=8): A.fn(b, "rotation", lambda q: tuple((base + amp * sin(2 * pi * (cyc * q + ph))) if a == ax else 0.0 for a in range(3)), n * max(1, cyc))
CH = [f"corrente_{c}{i}" for c, m in (("e", 3), ("d", 2)) for i in range(1, m + 1)]
def cloth(A, cyc, k):          # tudo que balanca, cada parte atrasada em relacao a anterior
    for j, b in enumerate(CH): sway(A, b, 0, (4 + 2 * (j % 3)) * k, cyc, 0.1 + 0.09 * (j % 3))
    for j, b in enumerate(("cachecol_ponta_a", "cachecol_ponta_a2", "cachecol_ponta_b", "cachecol_ponta_b2")): sway(A, b, 0, (4 if j % 2 == 0 else 7) * k, cyc, 0.15 * j)
    for b, a in (("lista", 4), ("lista_2", 6)): sway(A, b, 0, a * k, cyc, 0.2 if b == "lista" else 0.32)
    sway(A, "varas", 0, 2 * k, cyc, 0.3); sway(A, "enfeite", 2, 7 * k, cyc, 0.25); sway(A, "barba", 0, 3 * k, cyc, 0.2); sway(A, "saco", 2, 1.2 * k, cyc, 0.1); sway(A, "arma", 2, 0.8 * k, cyc, 0.2)
    sway(A, "sino1", 0, 6 * k, cyc, 0.1); sway(A, "sino2", 2, 7 * k, cyc, 0.2); sway(A, "sino3", 2, 7 * k, cyc, 0.45); sway(A, "orelha_e", 2, 4 * k, cyc, 0.1); sway(A, "orelha_d", 2, 4 * k, cyc, 0.6)
def pulse(A, cyc, hi=1.06): A.fn("coracao", "scale", lambda q: (1 + (hi - 1) * max(0, sin(2 * pi * cyc * q)),) * 3, 8 * cyc)
AN = []
# parado: respira pesado, cabeca procura, dedos tamborilam, lingua serpenteia
A = Anim("idle", 4.0, "loop"); w = lambda c, p=0: (lambda q: sin(2 * pi * (c * q + p)))
A.fn("Upper", "rotation", lambda q: (2.2 * w(1)(q), 1.2 * w(1, .25)(q), 0)); A.fn("Upper", "scale", lambda q: (1 + .012 * w(1)(q), 1 + .018 * w(1)(q), 1 + .012 * w(1)(q))); A.fn("Bottom", "rotation", lambda q: (0, 0, 1.0 * w(1, .1)(q)))
A.fn("head", "rotation", lambda q: (2 * w(1, .1)(q), 13 * w(1, .3)(q), 4 * w(1, .55)(q)), 12); A.fn("mandibula", "rotation", lambda q: (-3 - 3 * w(2)(q), 0, 0), 16); A.fn("Hat", "rotation", lambda q: (0, 0, 2 * w(1, .4)(q)))
for i, b in enumerate(("lingua", "lingua_2", "lingua_3")): A.fn(b, "rotation", lambda q, i=i: (3 * w(2, -.1 * i)(q), 0, (4 + 5 * i) * w(1, -.13 * i)(q)), 16)
for s, a, f, h in ((1, "arm", "antebraco", "hand"), (-1, "arm2", "antebraco2", "hand4")): A.fn(a, "rotation", lambda q, s=s: (2 * w(1, .1)(q), 0, s * 1.5 * w(1)(q))); A.fn(f, "rotation", lambda q: (-2 * w(1, .1)(q), 0, 0)); A.fn(h, "rotation", lambda q: (0.6 * w(1, .1)(q), 0, 0))
for i, b in enumerate(("finger_1", "finger 2", "finger_4r", "finger_9", "finger_10", "finger_4r4")): A.fn(b, "rotation", lambda q, i=i: (7 * max(0, w(1, -.09 * i)(q)) ** 6, 0, 0), 24)
cloth(A, 1, 1); pulse(A, 4); particles(A, breath=1); AN.append(A)
# andar: crava uma garra, puxa o corpo, crava a outra
A = Anim("walk", 1.8, "loop")
def drag(q):            # (levantar 0..1, avanco -1..1): 40% no ar indo para a frente, 60% cravado puxando
    q %= 1.0
    if q < .4: u = q / .4; u = u * u * (3 - 2 * u); return sin(pi * q / .4), -1 + 2 * u
    return 0.0, 1 - 2 * (q - .4) / .6
for s, a, f, h, ph in ((1, "arm", "antebraco", "hand", 0), (-1, "arm2", "antebraco2", "hand4", .5)):
    A.fn(a, "rotation", lambda q, ph=ph, s=s: (17 * drag(q + ph)[1] + 24 * drag(q + ph)[0], s * 6 * drag(q + ph)[1], s * 5 * drag(q + ph)[0]), 20); A.fn(f, "rotation", lambda q, ph=ph: (-6 * drag(q + ph)[1] + 12 * drag(q + ph)[0], 0, 0), 20); A.fn(h, "rotation", lambda q, ph=ph: (-12 * drag(q + ph)[1] - 30 * drag(q + ph)[0], 0, 0), 20)
A.fn("Body", "rotation", lambda q: (2 * w(2, .1)(q), 5 * w(1, .1)(q), 3.5 * w(1, .05)(q)), 16); A.fn("bone", "position", lambda q: (0, 0.5 + 0.5 * w(2)(q), 0.9 * w(2, .3)(q)), 16); A.fn("Bottom", "rotation", lambda q: (0, -5 * w(1)(q), -3 * w(1)(q)))
A.fn("head", "rotation", lambda q: (3 * w(2, .35)(q), -5 * w(1, .1)(q), -4 * w(1, .1)(q)), 16); A.fn("mandibula", "rotation", lambda q: (-5 - 4 * w(2, .2)(q), 0, 0), 16); A.fn("Hat", "rotation", lambda q: (2 * w(2, .5)(q), 0, 3 * w(1, .2)(q)), 16)
for i, b in enumerate(("lingua", "lingua_2", "lingua_3")): A.fn(b, "rotation", lambda q, i=i: (5 * w(2, .1 - .1 * i)(q), 0, (6 + 5 * i) * w(1, -.13 * i)(q)), 16)
A.fn("rastro", "scale", lambda q: (1 + .05 * w(2)(q), 1 + .25 * w(2, .2)(q), 1 + .05 * w(2, .4)(q)), 16)
cloth(A, 2, 2.2); pulse(A, 2); particles(A, wind=.5); AN.append(A)
# pecas soltas depois de um impacto: balanco que vai morrendo
def ring(A, t0, k=1.0, pre=()):
    for j, (b, ax, amp, fr) in enumerate([(c, 0, 16, 2.1) for c in CH] + [("sino1", 0, 28, 3), ("sino2", 2, 28, 3.1), ("sino3", 2, -28, 2.9), ("enfeite", 2, 30, 2), ("cachecol_ponta_a", 0, 20, 1.8), ("cachecol_ponta_a2", 0, 26, 1.8), ("cachecol_ponta_b", 0, 18, 1.9), ("cachecol_ponta_b2", 0, 24, 1.9), ("lista", 0, 14, 2), ("lista_2", 0, 20, 2), ("barba", 0, 12, 2.2), ("orelha_e", 2, -14, 2.5), ("orelha_d", 2, 14, 2.5), ("saco", 0, 4, 2.4), ("arma", 0, 3, 3), ("luzes", 0, 3, 4), ("varas", 0, 6, 2.6)]):
        t = t0 + .03 * (j % 4); ts = [t] + [t + (i + 1) * .09 for i in range(int((A.L - t) / .09))]; g = lambda T: k * amp * math.exp(-3.2 * (T - t)) * sin(2 * pi * fr * (T - t)) * min(1, (A.L - T) / .15)
        A.keys(b, "rotation", [(0, Z)] + [(T, tuple(g(T) if a == ax else 0 for a in range(3))) for T in ts] + ([(A.L, Z)] if ts[-1] < A.L - .01 else []))
# ataque (Pancada): recolhe, ergue os dois galhos, esmaga o chao em 0,75 s, garras presas, solta
A = Anim("attack", 1.8, "once")
A.keys("Body", "rotation", [(0, Z), (.4, (13, 0, 0)), (.62, (16, 0, 0)), (.75, (-15, 0, 0)), (.85, (-12, 0, 0)), (1.3, (-12, 0, 0)), (1.8, Z)]); A.keys("bone", "position", [(0, Z), (.5, (0, .8, 2.2)), (.75, (0, -.6, -3)), (1.3, (0, -.4, -2.6)), (1.8, Z)])
for s, a, f, h in ((1, "arm", "antebraco", "hand"), (-1, "arm2", "antebraco2", "hand4")):
    A.keys(a, "rotation", [(0, Z), (.4, (82, 0, s * 8)), (.62, (90, 0, s * 10)), (.75, (15, 0, s * -4)), (.84, (12, 0, s * -4)), (1.3, (12, 0, s * -4)), (1.5, (24, 0, 0)), (1.8, Z)])
    A.keys(f, "rotation", [(0, Z), (.4, (34, 0, 0)), (.62, (42, 0, 0)), (.75, (6, 0, 0)), (1.3, (4, 0, 0)), (1.8, Z)]); A.keys(h, "rotation", [(0, Z), (.4, (28, 0, 0)), (.62, (36, 0, 0)), (.75, (-16, 0, 0)), (1.3, (-14, 0, 0)), (1.8, Z)])
A.keys("head", "rotation", [(0, Z), (.4, (16, 0, 0)), (.62, (20, 0, 0)), (.75, (-6, 0, 0)), (.86, (12, 0, 5)), (1.3, (10, 0, -3)), (1.8, Z)]); A.keys("mandibula", "rotation", [(0, Z), (.5, (-16, 0, 0)), (.75, (-26, 0, 0)), (.86, (2, 0, 0)), (1.0, (-10, 0, 0)), (1.8, Z)])
A.keys("Hat", "position", [(0, Z), (.75, Z), (.88, (0, 2.6, .4)), (1.02, Z), (1.1, (0, .6, 0)), (1.18, Z), (1.8, Z)]); A.keys("Hat", "rotation", [(0, Z), (.75, Z), (.88, (-9, 0, 9)), (1.02, Z), (1.8, Z)])
for i, b in enumerate(("lingua", "lingua_2", "lingua_3")): A.keys(b, "rotation", [(0, Z), (.55, (14 + 8 * i, 0, 0)), (.8, (-18 - 10 * i, 0, 8)), (1.05, (8, 0, -6)), (1.3, (-3, 0, 3)), (1.8, Z)])
ring(A, .75); pulse(A, 2); particles(A, fire=1.3, wind=.6, n=2); AN.append(A)
# rugido: abre a boca, bracos abertos, peito em brasa, tudo chacoalha
A = Anim("roar", 2.6, "once"); sh = lambda t, a: a * sin(t * 47) if .55 < t < 1.75 else 0
T = [i * .05 for i in range(11, 35)]
A.keys("Body", "rotation", [(0, Z), (.35, (-8, 0, 0)), (.6, (17, 0, 0)), (1.7, (15, 0, 0)), (2.6, Z)]); A.keys("bone", "position", [(0, Z), (.35, (0, -.6, 0)), (.6, (0, 1.2, 1)), (1.7, (0, 1, 1)), (2.6, Z)])
A.keys("head", "rotation", [(0, Z), (.35, (-14, 0, 0)), (.5, (20, 0, 0))] + [(t, (24 + sh(t, 1.6), sh(t + .03, 4), sh(t + .06, 3))) for t in T] + [(1.95, (8, 0, 0)), (2.6, Z)]); A.keys("mandibula", "rotation", [(0, Z), (.35, (3, 0, 0)), (.55, (-40, 0, 0))] + [(t, (-41 + sh(t, 2.5), 0, 0)) for t in T] + [(1.95, (-6, 0, 0)), (2.6, Z)])
for i, b in enumerate(("lingua", "lingua_2", "lingua_3")): A.keys(b, "rotation", [(0, Z), (.5, (10 + 14 * i, 0, 0))] + [(t, ((16 + 14 * i) + 6 * sin(t * 22 - i), 0, (5 + 6 * i) * sin(t * 19 - i * .9))) for t in T] + [(2.0, (-6, 0, 0)), (2.6, Z)])
for s, a, f, h in ((1, "arm", "antebraco", "hand"), (-1, "arm2", "antebraco2", "hand4")):
    A.keys(a, "rotation", [(0, Z), (.35, (-6, 0, 0)), (.6, (12, s * -22, s * 24)), (1.15, (15, s * -22, s * 28)), (1.7, (12, s * -22, s * 24)), (2.2, (10, 0, 4 * s)), (2.6, Z)]); A.keys(f, "rotation", [(0, Z), (.6, (16, 0, s * 16)), (1.7, (14, 0, s * 16)), (2.6, Z)]); A.keys(h, "rotation", [(0, Z), (.6, (14, 0, 0)), (1.7, (12, 0, 0)), (2.6, Z)])
for i, b in enumerate(("finger_1", "finger 2", "finger_3", "finger_4r", "finger_9", "finger_10", "finger_11", "finger_4r4")): A.keys(b, "rotation", [(0, Z), (.6, (20, 0, 0)), (1.1, (12 + 3 * (i % 3), 0, 0)), (1.7, (20, 0, 0)), (2.6, Z)])
A.keys("Hat", "position", [(0, Z), (.5, Z), (.68, (0, 4.2, .6)), (.92, Z), (1.02, (0, .8, 0)), (1.12, Z), (2.6, Z)]); A.keys("Hat", "rotation", [(0, Z), (.5, Z), (.68, (-14, 25, 12)), (.92, Z), (2.6, Z)])
A.keys("coracao", "scale", [(0, (1, 1, 1)), (.6, (1.1, 1.1, 1.1)), (.9, (1.05, 1.05, 1.05)), (1.2, (1.1, 1.1, 1.1)), (1.7, (1.05, 1.05, 1.05)), (2.6, (1, 1, 1))])
ring(A, .55, 1.2); particles(A, snow=1.3, fire=1.6, breath=2.4, wind=1.6, n=3); AN.append(A)
# morte: o golpe entorta o corpo, os bracos soltam um de cada vez, a cabeca cai para tras, a brasa apaga e tudo desaba
A = Anim("death", 3.2, "hold")
A.keys("bone", "rotation", [(0, Z), (.25, (9, 0, -5)), (.7, (-5, 0, 5)), (1.2, (3, 0, -3)), (1.6, (6, 0, 0)), (3.2, (6, 0, 0))]); A.keys("Upper", "rotation", [(0, Z), (.25, (12, 0, 0)), (.7, (-7, 0, 5)), (1.4, (-4, 0, -4)), (2.0, (-30, 0, 9)), (2.15, (-26, 0, 9)), (3.2, (-28, 0, 9))])
A.keys("Upper", "position", [(0, Z), (1.4, Z), (2.0, (0, -7, -4)), (2.15, (0, -6.4, -4)), (2.3, (0, -7, -4)), (3.2, (0, -7.4, -4))]); A.keys("Upper", "scale", [(0, (1, 1, 1)), (1.4, (1, 1, 1)), (2.0, (1.12, .78, 1.12)), (2.2, (1.06, .86, 1.06)), (3.2, (1.12, .78, 1.12))])
A.keys("Bottom", "scale", [(0, (1, 1, 1)), (1.4, (1, 1, 1)), (2.0, (1.16, .76, 1.16)), (3.2, (1.2, .7, 1.2))]); A.keys("Bottom", "position", [(0, Z), (1.4, Z), (2.0, (0, -1.6, 0)), (3.2, (0, -2, 0))])
A.keys("arm", "rotation", [(0, Z), (.25, (22, 0, 16)), (.8, (-4, 0, 0)), (1.0, (0, 0, 24)), (1.3, (4, -10, 44)), (3.2, (4, -10, 46))]); A.keys("arm", "position", [(0, Z), (.8, Z), (1.3, (3, -15, 1)), (1.42, (3, -14, 1)), (1.55, (3, -15, 1)), (2.0, (3, -8, 3)), (3.2, (3, -8, 3))])
A.keys("arm2", "rotation", [(0, Z), (.25, (22, 0, -16)), (.7, (12, 0, -6)), (1.4, (-4, 0, 4)), (1.8, (4, 10, -42)), (3.2, (4, 10, -46))]); A.keys("arm2", "position", [(0, Z), (1.4, Z), (1.8, (-3, -11, 1)), (2.0, (-3, -3.6, 3)), (3.2, (-3, -4, 3))])
A.keys("antebraco", "rotation", [(0, Z), (.8, Z), (1.3, (0, 0, 34)), (3.2, (0, 0, 36))]); A.keys("antebraco2", "rotation", [(0, Z), (1.4, Z), (1.8, (0, 0, -34)), (3.2, (0, 0, -36))])
A.keys("head", "rotation", [(0, Z), (.25, (22, 14, 0)), (.7, (-6, -10, 0)), (1.4, (4, 8, 6)), (2.0, (30, 14, 20)), (2.12, (24, 14, 18)), (3.2, (28, 15, 20))]); A.keys("head", "position", [(0, Z), (1.4, Z), (2.0, (0, -13, -5)), (2.12, (0, -12, -5)), (2.24, (0, -13, -5)), (3.2, (0, -13.4, -5))])
A.keys("mandibula", "rotation", [(0, Z), (.25, (-28, 0, 0)), (.7, (-10, 0, 0)), (1.4, (-22, 0, 0)), (2.0, (-6, 0, 6)), (3.2, (-14, 0, 8))])
A.keys("Hat", "position", [(0, Z), (1.5, Z), (1.85, (3, 11, 1)), (2.2, (10, 5, -5)), (2.5, (13, -11, -10)), (2.62, (13.3, -9.6, -10)), (2.75, (13.6, -11, -10)), (3.2, (13.6, -11, -10))]); A.keys("Hat", "rotation", [(0, Z), (1.5, Z), (1.85, (-40, 60, -50)), (2.2, (-20, 130, -90)), (2.5, (-6, 170, -20)), (3.2, (-8, 172, -22))])
A.keys("coracao", "scale", [(0, (1, 1, 1)), (.25, (1.12, 1.12, 1.12)), (.8, (1, 1, 1)), (1.4, (1.06, 1.06, 1.06)), (2.2, (.9, .9, .9)), (3.2, (.86, .86, .86))]); A.keys("rastro", "scale", [(0, (1, 1, 1)), (1.4, (1, 1, 1)), (2.0, (1.4, 2.2, 1.4)), (3.2, (1.5, 2.0, 1.5))])
A.keys("olhos", "scale", [(0, (1, 1, 1)), (1.9, (1, 1, 1)), (2.1, (.5, .5, .5)), (2.25, (1, 1, 1)), (2.5, (.4, .4, .4)), (2.7, (.8, .8, .8)), (3.0, (.001,) * 3), (3.2, (.001,) * 3)])
for i, b in enumerate(("lingua", "lingua_2", "lingua_3")): A.keys(b, "rotation", [(0, Z), (.3, (12 + 10 * i, 0, 0)), (.7, (-10, 0, 8)), (1.4, (6, 0, -6)), (2.1, (-16, 0, 14)), (3.2, (-8 - 6 * i, 0, 16))])
ring(A, .1, .8); particles(A, snow=1.3, fire=1.2, wind=1.0, n=2)
for b, k in A.tr.items():                      # no fim as particulas ja sumiram
    if b.startswith("p_"):
        for q in k:
            if q["channel"] == "scale":
                f_ = max(0.001, min(1, (2.9 - q["time"]) / .8)); q["data_points"][0] = {c: str(round(max(.001, float(v) * f_), 3)) for c, v in q["data_points"][0].items()}
AN.append(A)
for a in AN:                                   # confere: ciclo sem emenda e nada fora do tempo
    for b, ks in a.tr.items():
        for ch in {k["channel"] for k in ks}:
            q = sorted((k["time"], [float(v) for v in k["data_points"][0].values()]) for k in ks if k["channel"] == ch); assert 0 <= q[0][0] and q[-1][0] <= a.L + 1e-3, (a.name, b)
            if a.loop == "loop": assert all(abs((u - v + 180) % 360 - 180) < 0.05 for u, v in zip(q[0][1], q[-1][1])), (a.name, b, ch, q[0], q[-1])
d["animations"] = [a.out() for a in AN]; d["name"] = "krampus_v2"
json.dump(d, open(f"{HERE}/krampus_v2.bbmodel", "w"), ensure_ascii=False); im.save(f"{HERE}/krampus_v2.png"); gl.save(f"{HERE}/krampus_v2_glow.png")
ids = [e["uuid"] for e in d["elements"]] + [g["uuid"] for g in d["groups"]]; assert len(ids) == len(set(ids)) and set(E) == set(MAT) & set(E)
print(len(d["elements"]), "cubos,", len(d["groups"]), "ossos,", len(keys), "pedacos de UV, y =", y + shelf, [a.name for a in AN])
