# (23/12) Animacoes do Krampus, no mesmo metodo da rena: aqui se diz onde a mao esta, para onde ele olha e o que o corpo faz.
#   - os bracos sao resolvidos por IK: mao cravada no chao nao escorrega quando o corpo mexe;
#   - correntes, sinos, cachecol, lista, varas, saco, bengala das costas e cartola sao simulados (pendulo) em cima do
#     movimento do corpo, entao cada um atrasa e balanca sozinho;
#   - "walk" e "walk_cane" andam pela distancia: um ciclo = STRIDE px de chao (o mesmo numero esta em KrampusModel.java).
# So cria as animacoes que faltam no krampus.bbmodel. Para REFAZER uma (perde o que foi editado nela no Blockbench) passe o nome;
# "todas" refaz tudo.   Uso: python3 tools/blockbench/christmas/krampus_anims.py [todas | slam roar ...]
import json, math, os, sys, uuid
import numpy as np
from math import sin, cos, pi

HERE = os.path.dirname(os.path.abspath(__file__))
FILE = os.path.normpath(f"{HERE}/../../../christmas/src/main/resources/assets/binoschristmas/bbmodel/krampus.bbmodel")
STRIDE = 44
FPS = 60
V = lambda *a: np.array(a, float)

# ================================================================== esqueleto
def Rm(r):
    x, y, z = [math.radians(a) for a in r]
    cx, sx, cy, sy, cz, sz = cos(x), sin(x), cos(y), sin(y), cos(z), sin(z)
    return np.array([[cz * cy, cz * sy * sx - sz * cx, cz * sy * cx + sz * sx], [sz * cy, sz * sy * sx + cz * cx, sz * sy * cx - cz * sx], [-sy, cy * sx, cy * cx]])
def eul(R, near):       # angulos XYZ (graus) mais perto dos do quadro anterior: nao da volta de 360
    y = math.asin(max(-1, min(1, -R[2, 0])))
    a = V(math.atan2(R[2, 1], R[2, 2]), y, math.atan2(R[1, 0], R[0, 0])) * 180 / pi
    best = None
    for c in (a, V(a[0] + 180, 180 - a[1], a[2] + 180)):
        c = c + 360 * np.round((near - c) / 360)
        if best is None or np.abs(c - near).sum() < np.abs(best - near).sum(): best = c
    return best
unit = lambda v: v / max(1e-9, np.linalg.norm(v))
def basis(a, b):        # eixo a, e b endireitado para ficar a 90 graus dele
    a = unit(np.asarray(a, float)); b = unit(np.asarray(b, float) - a * (np.asarray(b, float) @ a)); return np.stack([a, b, np.cross(a, b)], 1)

M = json.load(open(FILE))
GR = {g["uuid"]: g for g in M["groups"]}
O, REST_R, PAR, GID = {}, {}, {}, {}
def index(n, par):
    g = GR[n["uuid"]]; b = g["name"]; O[b], REST_R[b], PAR[b], GID[b] = V(*g["origin"]), V(*g["rotation"]), par, g["uuid"]
    for c in n["children"]:
        if not isinstance(c, str): index(c, b)
for n in M["outliner"]: index(n, None)

ARM = {1: ("arm", "antebraco", "hand"), -1: ("arm2", "antebraco2", "hand4")}
FING = {1: ("finger_1", "finger 2", "finger_4r", "finger_3"), -1: ("finger_9", "finger_10", "finger_4r4", "finger_11")}   # o ultimo e o "polegar"
WR = O["hand"]                      # pulso direito parado (o esquerdo e espelhado)
GRIP = O["arma_mao"]                # onde a mao segura a bengala
TIP = 17.0                          # do meio do cabo ate a ponta de baixo
UPR = Rm((-32, 0, 0)); UPC = V(0, 15.2, -0.4)
BACK_P = UPC + UPR @ V(-3.6, 0.2, 8.8); BACK = basis(UPR @ V(1, 0.95, 0), UPR @ V(-1, 1, 0))      # bengala presa nas costas

class Frame:
    """um quadro: pose -> giro/posicao/escala de cada osso, e onde cada osso fica no mundo"""
    def __init__(s, prev): s.rot, s.pos, s.scl, s.W, s.prev = {}, {}, {}, {}, prev
    def set(s, b, R=None, pos=(0, 0, 0)):     # R = giro local total
        q = V(*pos); near = s.prev.rot.get(b, V(0, 0, 0)) if s.prev else V(0, 0, 0)
        R = Rm(REST_R[b]) if R is None else R
        s.rot[b] = eul(R, near + REST_R[b]) - REST_R[b]; s.pos[b] = q
        Rp, Tp = s.w(PAR[b]) if PAR[b] else (np.eye(3), V(0, 0, 0))
        s.W[b] = (Rp @ R, Rp @ (O[b] + q - R @ O[b]) + Tp)
    def add(s, b, r=(0, 0, 0), pos=(0, 0, 0)): s.set(b, Rm(REST_R[b] + V(*r)), pos)
    def w(s, b):            # osso que ninguem mexeu: vai junto com o pai
        if b in s.W: return s.W[b]
        (Rp, Tp), R = s.w(PAR[b]), Rm(REST_R[b]); return Rp @ R, Rp @ (O[b] - R @ O[b]) + Tp
    def at(s, b, p): R, T = s.w(b); return R @ p + T

DEF = dict(root=(0, 0, 0), rr=(0, 0, 0), body=(0, 0, 0), up=(0, 0, 0), upos=(0, 0, 0), bot=(0, 0, 0), bpos=(0, 0, 0), head=(0, 0, 0), hpos=(0, 0, 0), stab=1.0,
           hat=(0, 0, 0), hatp=(0, 0, 0), R=None, L=None, Rq=(0, 0, 0), Lq=(0, 0, 0), Rp=(0, 0, 0), Lp=(0, 0, 0), Rc=0.0, Lc=0.0, Rs=0.0, Ls=0.0,
           cane=None, two=None, back=None, scale={}, armR=(0, 0, 0), armL=(0, 0, 0), under=0)
def pose(p, prev):
    p = {**DEF, **p}; f = Frame(prev)
    f.add("bone", p["rr"], p["root"]); f.add("Body", p["body"]); f.add("Upper", p["up"], p["upos"]); f.add("Bottom", p["bot"], p["bpos"])
    Ru = f.W["Upper"][0]
    if p["stab"] >= 1: f.set("head", f.W["bone"][0].T @ f.W["bone"][0] @ Ru.T @ f.W["bone"][0] @ Rm(p["head"]) @ Rm(REST_R["head"]), p["hpos"])
    else: f.add("head", p["head"], p["hpos"])
    f.add("Hat", p["hat"], p["hatp"])
    grip = None
    for s in (1, -1):
        A, F, H = ARM[s]; k = "R" if s > 0 else "L"
        m = lambda v: V(v[0] * s, v[1], v[2]); sh, el, wr = O[A], O[F], O[H]
        Q = Rm(V(p[k + "q"][0], p[k + "q"][1] * s, p[k + "q"][2] * s))
        w = m(p[k]) if p[k] is not None else wr
        if s > 0 and p["cane"] is not None:   # (ponto do cabo, direcao da haste, lado do gancho)
            grip, D, X = p["cane"]; Q = basis(D, X) @ basis((-1, 0, 0), (0, 0, -1)).T; w = V(*grip) - Q @ (GRIP - wr)
        if s < 0 and p["two"] is not None and grip is not None:      # a esquerda tambem segura, "two" px abaixo da direita
            D, X = p["cane"][1:]; Q = basis(D, X) @ basis((1, 0, 0), (0, 0, -1)).T; g2 = V(*grip) - unit(V(*D)) * p["two"]; w2 = g2 - Q @ (V(-GRIP[0], GRIP[1], GRIP[2]) - wr)
            w = w2
        off = V(*p["armR" if s > 0 else "armL"]); S = f.at("Upper", sh) + Ru @ off
        if p["under"]:                       # debaixo da neve o ombro acompanha a mao (ninguem ve) ate o corpo subir
            far = np.linalg.norm(w - S) - np.linalg.norm(el - sh) - np.linalg.norm(wr - el) + 1.5
            if far > 0: off = off + Ru.T @ (unit(w - S) * far); S = f.at("Upper", sh) + Ru @ off
        a, b = el - sh, wr - el; la, lb = np.linalg.norm(a), np.linalg.norm(b); dv = w - S; D_ = np.linalg.norm(dv); u = dv / D_; D_ = max(lb - la + 0.4, min(la + lb - 0.15, D_))
        pole = Ru @ (V(s * 1.0, 1.1, 0.6) + m(p[k + "p"])); v = unit(pole - u * (pole @ u)); x = (la * la + D_ * D_ - lb * lb) / (2 * D_); h = math.sqrt(max(0, la * la - x * x))
        E_ = S + u * x + v * h; W_ = S + u * D_; n1 = -np.cross(u, v); n0 = unit(np.cross(a, b))
        Ra = basis(E_ - S, n1) @ basis(a, n0).T; Rf = basis(W_ - E_, n1) @ basis(b, n0).T
        f.set(A, Ru.T @ Ra, off); f.set(F, Ra.T @ Rf); f.set(H, Rf.T @ Q)
        c, sp = p[k + "c"], p[k + "s"]
        for i, g in enumerate(FING[s]):
            ci = c[i] if isinstance(c, (tuple, list)) else c
            f.add(g, (-34 * ci if i < 3 else -20 * ci, s * sp * (-10, 2, 6, 14)[i] + (s * 55 * max(0, ci) if i == 3 else 0), 0)); f.add(g + "_ponta", (-68 * ci, 0, 0))
    f.add("arma_mao"); f.add("bengala_haste"); f.add("bengala_gancho"); f.add("bola_doce"); f.add("bola_mao")
    if p["back"] is not None:                 # a bengala das costas solta, onde eu mandar
        g, D, X = p["back"]; R = Ru.T @ basis(D, X) @ BACK.T; o = O["arma"]; f.set("arma", R, Ru.T @ (V(*g) - f.W["Upper"][1]) - o - R @ (BACK_P - o))
    up_ = p["root"][1]                        # se ergueu: a base de neve estica e continua no chao
    if up_ > 0 and not p["under"]:
        f.add("rastro", (0, 0, 0), (0, -up_, 0)); f.add("Bottom", p["bot"], add(p["bpos"], (0, -.55 * up_, 0))); sc = p["scale"]; b0 = sc.get("Bottom", 1); b0 = b0 if isinstance(b0, tuple) else (b0,) * 3
        p["scale"] = {**sc, "Bottom": (b0[0], b0[1] * (1 + .05 * up_), b0[2])}
    f.scl = {b: V(*(v if isinstance(v, tuple) else (v,) * 3)) for b, v in p["scale"].items()}
    f.free_back = p["back"] is not None
    return f
def cane_of(f): R, _ = f.W["arma_mao"]; return f.at("arma_mao", GRIP), R @ V(0, 1, 0), R @ V(0, 0, -1)

# ================================================================== o que balanca: (osso, ponta parada em relacao ao pivo, gravidade, mola, freio)
HANG = [("corrente_e1", (0, -5.2, 0), 420, 0, 1.8), ("corrente_e2", (0, -2.6, 0), 420, 0, 1.8), ("corrente_e3", (0, -2.6, 0), 420, 0, 2.2), ("corrente_d1", (0, -5.2, 0), 420, 0, 1.8), ("corrente_d2", (0, -2.6, 0), 420, 0, 2.0),
        ("sino1", (0, -5, 0), 420, 3, 1.5), ("sino2", (0, -5, 0), 420, 3, 1.4), ("sino3", (0, -5, 0), 420, 3, 1.3), ("cachecol_ponta_a", (0, -3.4, 0), 260, 7, 4), ("cachecol_ponta_a2", (0, -4, 0), 220, 5, 4), ("cachecol_ponta_b", (0, -2.4, 0), 260, 7, 4), ("cachecol_ponta_b2", (0, -3.4, 0), 220, 5, 4),
        ("lista", (-1, -5.2, 0), 260, 6, 3.5), ("lista_2", (-0.6, -4, 0), 240, 5, 4), ("varas", (1.6, -7, 1.6), 160, 15, 6), ("saco", (0.6, -12, 5), 60, 17, 7), ("arma", (0, -10, 4), 40, 24, 9), ("Hat", (0, 7, 0), 0, 26, 9)]
def simulate(frames, dt, loop):
    st = {}; sub = 4; h = dt / sub; n = len(frames)
    def step(i, save):
        f = frames[i]
        for b, r, g, w, c in HANG:
            if b == "arma" and f.free_back: continue
            r = V(*r); L = np.linalg.norm(r); Rp, Tp = f.w(PAR[b]); anchor = Rp @ (O[b] + (f.pos["Hat"] if b == "Hat" else 0)) + Tp
            base = Rp @ (Rm(REST_R[b] + f.hat0) @ Rm(REST_R[b]).T if b == "Hat" else np.eye(3)); rigid = base @ r
            a0, r0, q, v = st.get(b, (anchor, rigid, anchor + rigid, V(0, 0, 0)))
            for k in range(1, sub + 1):
                a, ri = a0 + (anchor - a0) * k / sub, r0 + (rigid - r0) * k / sub; old = q
                v = v + (V(0, -g, 0) + w * w * (a + ri - q) - c * v) * h; q = q + v * h; q = a + unit(q - a) * L; v = np.clip((q - old) / h, -500, 500)
            st[b] = (anchor, rigid, q, v)
            u0, u1 = unit(rigid), unit(q - anchor); ang = math.acos(max(-1, min(1, u0 @ u1))); lim = {"Hat": .3, "saco": .28, "arma": .22, "varas": .6}.get(b, 1.6)
            ax = np.cross(u0, u1); ax = ax / np.linalg.norm(ax) if np.linalg.norm(ax) > 1e-9 else V(1, 0, 0); ang = lim * math.tanh(ang / lim)
            K_ = np.array([[0, -ax[2], ax[1]], [ax[2], 0, -ax[0]], [-ax[1], ax[0], 0]]); Rmin = np.eye(3) + sin(ang) * K_ + (1 - cos(ang)) * K_ @ K_
            f.set(b, Rp.T @ Rmin @ base @ Rm(REST_R[b]), f.pos.get(b, V(0, 0, 0)))
    for f in frames: f.hat0 = f.rot["Hat"].copy()
    if loop:
        for _ in range(3):
            for i in range(n - 1): step(i, False)
    else:
        for _ in range(120): step(0, False)
    for i in range(n): step(i, True)

# ================================================================== curvas
def K(t, *keys):
    """passa pelos valores de (tempo, valor) sem ultrapassar nenhum (cubica monotona); valor = numero ou tupla"""
    if isinstance(keys[0][1], (tuple, list)): return tuple(K(t, *[(k, v[i]) for k, v in keys]) for i in range(len(keys[0][1])))
    if t <= keys[0][0]: return keys[0][1]
    if t >= keys[-1][0]: return keys[-1][1]
    X, Y = [k[0] for k in keys], [k[1] for k in keys]
    s = [(Y[i + 1] - Y[i]) / (X[i + 1] - X[i]) for i in range(len(X) - 1)]
    m = [0] + [0 if s[i - 1] * s[i] <= 0 else 2 * s[i - 1] * s[i] / (s[i - 1] + s[i]) for i in range(1, len(s))] + [0]
    i = max(j for j in range(len(s)) if X[j] <= t); h = X[i + 1] - X[i]; u = (t - X[i]) / h
    return ((2 * u ** 3 - 3 * u * u + 1) * Y[i] + (u ** 3 - 2 * u * u + u) * h * m[i] + (3 * u * u - 2 * u ** 3) * Y[i + 1] + (u ** 3 - u * u) * h * m[i + 1])
S = lambda t, a, b: K(t, (a, 0.0), (b, 1.0))
wav = lambda t, c=1, p=0.0: sin(2 * pi * (c * t + p))
def ring(t, at, amp, fr=3.0, dec=5.0):      # tranco que vai morrendo
    return 0.0 if t < at else amp * math.exp(-dec * (t - at)) * sin(2 * pi * fr * (t - at))
def shiver(t, a, seed=0.0, f=9.0): return a * (sin(2 * pi * f * t + seed) * 0.6 + sin(2 * pi * f * 1.73 * t + seed * 2.1) * 0.4)
add = lambda a, b: tuple(x + y for x, y in zip(a, b))
mul = lambda a, k: tuple(x * k for x in a)
mix = lambda a, b, k: tuple(x + (y - x) * k for x, y in zip(a, b))
def nlerp(a, b, k): return tuple(unit(V(*mix(a, b, k))))

HOME = tuple(WR)                             # mao direita parada; L usa os mesmos numeros espelhados
FISTC = (0.95, 1.0, 0.95, 0.7)               # dedos fechados na bengala
CD, CX = (0.12, 1, -0.1), (0, 0, -1)         # bengala como cajado: em pe do lado direito
def staff(tip, D, X=CX): D = unit(V(*D)); return tuple(V(*tip) + D * TIP), tuple(D), X
CTIP = (17.5, 0.2, -13)
CREST = staff(CTIP, CD)
def hold(c, **k): return {**k, **(dict(cane=CREST, Rc=FISTC) if c else {})}

# ================================================================== parado e andar
def idle(t, c=False):
    b, sway = wav(t, 2), wav(t, 1, .08)
    tap = lambda i: max(0, wav(t, 2, -.05 * i + .1)) ** 8 * -0.55
    lift = K(t, (.56, 0), (.61, 1), (.65, .8), (.69, 0))        # troca a mao esquerda de lugar e crava de novo
    p = dict(root=(1.5 * sway, .5 * b - .3 * lift, 0), body=(0, 0, 1.2 * sway), up=(2.2 * b - 1, 4 * wav(t, 1, .2) + 5 * lift, -2.4 * sway - 2 * lift), bot=(0, 0, -1.8 * sway),
             head=(3 * wav(t, 2, -.08) + K(t, (0, 0), (.12, -5), (.2, -5), (.3, 2), (.5, 2), (.62, -7), (.74, -4), (.9, 1), (1, 0)), K(t, (0, 0), (.1, 20), (.24, 22), (.31, -6), (.48, -10), (.56, -24), (.74, -21), (.84, 4), (1, 0)), K(t, (0, 0), (.12, 6), (.26, 5), (.36, -3), (.6, -8), (.78, -4), (1, 0))),
             L=add(HOME, (K(t, (.56, 0), (.62, 2.5), (.69, 0)), 6 * lift, K(t, (.56, 0), (.61, 2), (.69, 0)))), Lq=(-26 * lift, 0, 0), Lc=.35 * lift, Rc=tuple(tap(i) for i in range(4)), scale={"coracao": 1 + .05 * max(0, wav(t, 4)), "manto": (1 + .02 * b, 1 + .03 * b, 1 + .02 * b)})
    if c:
        g, D, X = staff(CTIP, (.12 + .03 * sway, 1, -.1 - .03 * wav(t, 1, .3))); p.update(cane=(g, D, X), Rc=tuple(FISTC[i] + tap(i) * .5 for i in range(4)))
    return p

def plant(c, duty, front, sweep, lift, out=3.5):
    """caminho da mao num passo: c = 0 quando crava. No chao vai para tras em velocidade constante -> (dx, dy, z, quanto esta no ar, fase no ar)"""
    c %= 1
    if c < duty: u = c / duty; return 0.0, K(u, (0, -.5), (.12, -.9), (.3, 0), (1, 0)), front + sweep * u, 0.0, 0.0
    u = (c - duty) / (1 - duty); v = sweep / duty * (1 - duty) * .55
    z = (2 * u ** 3 - 3 * u * u + 1) * sweep + (u ** 3 - 2 * u * u + u) * v + (u ** 3 - u * u) * v
    return out * sin(pi * u), K(u, (0, 0), (.45, lift), (.7, lift * .85), (1, -.5)), front + z, sin(pi * u), u

def walk(t, c=False):
    d, sw = .62, STRIDE * .62; p = {}
    for k, ph in (("R", 0.0), ("L", .5)):
        dx, dy, z, air, u = plant(t + ph, d, -25.5, sw, 11)
        if k == "R" and c:
            dx, dy, z, air, u = plant(t + ph, d, -23, sw, 6); lean = K((t + ph) % 1, (0, .42), (d, -.42), (d + .12, -.3), (1, .42))
            p["cane"] = staff((17 + dx * .5, max(0, dy) + .2, z), (.1, 1, lean)); p["Rc"] = FISTC; continue
        q = K(u, (0, 0), (.25, -58), (.6, -30), (.85, 24), (1, 6)) if air else K((t + ph) % 1, (0, 6), (.08, 0), (d - .12, 0), (d, -14))
        p[k] = (HOME[0] + dx - .8, HOME[1] + dy, z); p[k + "q"] = (q, 0, -8 * air); p[k + "c"] = K(u, (0, .1), (.3, .55), (.7, -.35), (1, -.1)) if air else 0.0; p[k + "s"] = air
    pull = wav(t, 2, .02)
    p.update(root=(1.6 * wav(t, 1, .02), .9 * wav(t, 2, .13) + .4, 1.5 * wav(t, 2, .3)), rr=(0, 0, 0), body=(1.5 * pull, 3 * wav(t, 1, .22), 2.2 * wav(t, 1, .02)), up=(-6 + 2.6 * pull, 11 * wav(t, 1, .27), 4.5 * wav(t, 1, .02)),
             bot=(2.5 * wav(t, 2, .2), -5 * wav(t, 1, .1), -4 * wav(t, 1, .9)), head=(2.4 * wav(t, 2, -.05) - 2, -4 * wav(t, 1, .22), -3.5 * wav(t, 1, .06)),
             scale={"rastro": (1 + .05 * wav(t, 2), 1 + .3 * wav(t, 2, .2), 1 + .05 * wav(t, 2, .4)), "Bottom": (1 + .015 * wav(t, 2, .1), 1 - .03 * wav(t, 2, .1), 1 + .015 * wav(t, 2, .1))})
    return p

# ================================================================== fase 1
def slam(t):            # PANCADA. bate em 0.90 (tick 18); preso ate 2.50; 2.9 s
    HIT = .9; TUG = [(1.35, 1), (1.72, -1), (2.12, 1)]
    up_ = (13, 47, 1); down = (9.5, 2.6, -23)
    def hand(s):
        lag = .03 if s < 0 else 0
        h = K(t - lag, (0, HOME), (.14, add(HOME, (0, -.8, 1))), (.3, (17, 24, -12)), (.55, up_), (.76, add(up_, (1, 1.5, 3.5))), (.84, (12, 36, -17)), (HIT, down), (2.44, down))
        if t > 2.44: h = K(t, (2.44, down), (2.56, (12, 13, -14)), (2.72, add(HOME, (.6, 3, -2))), (2.84, HOME), (2.9, HOME))
        return h
    tug = sum(K(t, (a - .16, 0), (a, 1), (a + .07, .75), (a + .2, 0)) for a, s in TUG); side = sum(s * K(t, (a - .16, 0), (a, 1), (a + .2, 0)) for a, s in TUG)
    stuck = K(t, (HIT, 0), (HIT + .02, 1), (2.44, 1), (2.5, 0))
    q = K(t, (0, (0, 0, 0)), (.3, (-30, 0, 0)), (.55, (62, 0, 10)), (.76, (78, 0, 10)), (.86, (20, 0, 0)), (HIT, (-22, 0, 0)), (2.44, (-22, 0, 0)), (2.6, (-55, 0, 0)), (2.84, (0, 0, 0)), (2.9, (0, 0, 0)))
    cu = K(t, (0, 0), (.16, .25), (.5, -.5), (.8, -.6), (HIT, .35), (2.44, .5), (2.6, .5), (2.86, 0))
    return dict(root=add(K(t, (0, (0, 0, 0)), (.15, (0, -1.8, -1.5)), (.55, (0, 3.2, 4)), (.76, (0, 4, 5.2)), (HIT, (0, -1.6, -4.5)), (1.0, (0, -.9, -4)), (2.44, (0, -.6, -3.5)), (2.58, (0, 1.6, 2.4)), (2.9, (0, 0, 0))), (side * .8, tug * .9, tug * 2.4)),
                body=(K(t, (0, 0), (.55, 6), (.76, 7), (HIT, -9), (2.44, -7), (2.62, 3), (2.9, 0)) + tug * 3, side * 4, side * 2), up=(K(t, (0, 0), (.15, -7), (.55, 22), (.76, 27), (HIT, -26), (1.02, -20), (1.2, -22), (2.44, -20), (2.6, 9), (2.9, 0)) + tug * 9 + ring(t, HIT, 3, 6, 9), side * 13, side * 5 + K(t, (.15, 0), (.6, -3), (.85, 0))),
                bot=(K(t, (0, 0), (.6, -5), (HIT, 6), (1.3, 1), (2.9, 0)), 0, side * -3),
                head=(K(t, (0, 0), (.15, -9), (.5, 14), (.76, 10), (HIT, -16), (1.05, -4), (1.25, -14), (2.4, -10), (2.62, 12), (2.9, 0)) + ring(t, HIT, 7, 5, 6), side * -15 + shiver(t, 2.2 * tug, 1), side * 10),
                R=add(hand(1), (0, shiver(t, .25 * stuck * tug, 2), 0)), L=add(hand(-1), (0, shiver(t, .25 * stuck * tug, 5), 0)), Rq=q, Lq=q, Rc=cu, Lc=cu, Rs=K(t, (.3, 0), (.6, 1.4), (HIT, 1.8), (2.5, .5), (2.8, 0)), Ls=K(t, (.3, 0), (.6, 1.4), (HIT, 1.8), (2.5, .5), (2.8, 0)),
                Rp=K(t, (0, (0, 0, 0)), (.55, (1.2, 0, .6)), (HIT, (1, .4, .4)), (2.9, (0, 0, 0))), Lp=K(t, (0, (0, 0, 0)), (.55, (1.2, 0, .6)), (HIT, (1, .4, .4)), (2.9, (0, 0, 0))),
                hatp=(0, K(t, (HIT, 0), (HIT + .1, 3.4), (HIT + .24, 0), (HIT + .31, .7), (HIT + .38, 0)), 0), hat=(K(t, (HIT, 0), (HIT + .12, -13), (HIT + .3, 0)), 0, K(t, (HIT, 0), (HIT + .12, 9), (HIT + .3, 0))),
                scale={"Bottom": K(t, (HIT - .06, (1, 1, 1)), (HIT + .04, (1.08, .88, 1.08)), (HIT + .2, (.98, 1.03, .98)), (HIT + .36, (1, 1, 1))), "coracao": 1 + .1 * tug, "rastro": K(t, (HIT, (1, 1, 1)), (HIT + .06, (1.25, 1.8, 1.25)), (HIT + .5, (1, 1, 1)))})

def dash_in(t, c=False):        # ARRASTAO: arma o bote (0.8 s). Crava as maos la na frente e encolhe como mola
    k = S(t, .28, .6); sh = shiver(t, S(t, .4, .7), 1, 11); f = (12.5, 4.4, -24)
    h = lambda lag: K(t - lag, (0, HOME), (.12, add(HOME, (1, 9, -5))), (.24, f), (.8, f))
    p = dict(root=(sh * .15, -2.6 * k, 5.4 * k + sh * .2), body=(4 * k, 0, 0), up=(-7 * k + 4 * K(t, (0, 0), (.12, 1), (.3, 0)), sh, sh * .6), bot=(-7 * k, 0, 0), head=(9 * k - 6 * K(t, (0, 0), (.15, 1), (.35, 0)), sh * 1.2, 0), R=h(0), L=h(.07), Rq=(K(t, (0, 0), (.12, -40), (.2, 18), (.26, 0)), 0, 0), Lq=(K(t - .07, (0, 0), (.12, -40), (.2, 18), (.26, 0)), 0, 0), Rc=.3 * k, Lc=.3 * k, scale={"coracao": 1 + .08 * k})
    if c: p.update(cane=K3(t, (0, CREST), (.3, TRAIL), (.8, TRAIL)), Rc=FISTC); p.pop("Rq")
    return p
TRAIL = ((17, 13, 7), (.25, .25, 1), (.3, 1, 0))         # bengala para tras, na corrida
def K3(t, *keys):               # bengala entre poses: ponto por K, direcoes giram pelo caminho mais curto
    ts = [k[0] for k in keys]; g = K(t, *[(a, v[0]) for a, v in keys])
    if t <= ts[0]: return g, keys[0][1][1], keys[0][1][2]
    if t >= ts[-1]: return g, keys[-1][1][1], keys[-1][1][2]
    i = max(j for j in range(len(ts) - 1) if ts[j] <= t); u = (t - ts[i]) / (ts[i + 1] - ts[i]); u = u * u * (3 - 2 * u)
    A, B_ = basis(*keys[i][1][1:]), basis(*keys[i + 1][1][1:]); R = B_ @ A.T; ang = math.acos(max(-1, min(1, (np.trace(R) - 1) / 2)))
    if ang > 1e-5:
        if ang > pi - 1e-3: ax = unit(A[:, 1])
        else: ax = V(R[2, 1] - R[1, 2], R[0, 2] - R[2, 0], R[1, 0] - R[0, 1]) / (2 * sin(ang))
        a = ang * u; K_ = np.array([[0, -ax[2], ax[1]], [ax[2], 0, -ax[0]], [-ax[1], ax[0], 0]]); A = (np.eye(3) + sin(a) * K_ + (1 - cos(a)) * K_ @ K_) @ A
    return g, tuple(A[:, 0]), tuple(A[:, 1])
def dash_run(t, c=False):       # correndo (ciclo de 0.45 s): as duas maos puxam juntas e o corpo passa voando
    p = {}
    for k, ph in (("R", 0.0), ("L", .5 if c else .1)):
        dx, dy, z, air, u = plant(t + ph, .46, -27, 32, 12, 5)
        p[k] = (HOME[0] + dx - 1.5, HOME[1] + dy, z); p[k + "q"] = (K(u, (0, -12), (.3, -62), (.7, -8), (.88, 26), (1, 4)) if air else K((t + ph) % 1, (0, 4), (.1, 0), (.46, -12)), 0, 0); p[k + "c"] = K(u, (0, .1), (.35, .7), (.75, -.45), (1, 0)) if air else 0.0
    if c: p.pop("R"); p.pop("Rq"); p.update(cane=(add(TRAIL[0], (0, 1.5 * wav(t, 1), 1.2 * wav(t, 1, .2))), TRAIL[1], TRAIL[2]), Rc=FISTC)
    p.update(root=(0, 1.6 + 2.2 * wav(t, 1, .62), 2.4 * wav(t, 1, .2) - 2), body=(-9 + 5 * wav(t, 1, .55), 0, 0), up=(-15 + 8 * wav(t, 1, .5), (9 * wav(t, 1, .25) if c else 2 * wav(t, 1)), 2 * wav(t, 1)), bot=(9 * wav(t, 1, .7), 0, 5 * wav(t, 1, .1)), head=(6 + 4 * wav(t, 1, .4), 0, 2 * wav(t, 1, .3)), hat=(-9, 0, 0),
             scale={"rastro": (1.2, 1.7 + .5 * wav(t, 1), 1.3), "Bottom": (1 - .03 * wav(t, 1, .6), 1 + .05 * wav(t, 1, .6), 1)})
    return p
def dash_end(t, c=False):       # freia (0.7 s)
    f = (13.5, 4.4, -26); h = K(t, (0, (14, 10, -22)), (.09, f), (.42, f), (.54, (15, 8, -16)), (.66, HOME), (.7, HOME)); q = (K(t, (0, 20), (.09, 0), (.42, -10), (.54, -30), (.66, 0)), 0, 0)
    p = dict(root=K(t, (0, (0, 1, -3)), (.16, (0, .6, -7)), (.34, (0, -.6, -2)), (.7, (0, 0, 0))), body=(K(t, (0, -8), (.16, -14), (.4, 3), (.7, 0)), 0, 0), up=(K(t, (0, -15), (.12, 8), (.24, 13), (.45, -5), (.7, 0)), K(t, (0, 0), (.25, 9), (.7, 0)), 0), bot=(K(t, (0, 0), (.16, 12), (.45, -3), (.7, 0)), 0, 0), head=(K(t, (0, 6), (.14, -12), (.34, 6), (.7, 0)), 0, 0), R=h, L=K(t, (0, (14, 12, -20)), (.13, f), (.42, f), (.56, (15, 8, -16)), (.68, HOME), (.7, HOME)), Rq=q, Lq=q,
             scale={"rastro": K(t, (0, (1.2, 1.8, 1.3)), (.2, (1.4, 2.3, 1.2)), (.7, (1, 1, 1)))})
    if c: p.update(cane=K3(t, (0, TRAIL), (.12, TRAIL), (.5, CREST), (.7, CREST)), Rc=FISTC); p.pop("R"); p.pop("Rq")
    return p
def stun(t, c=False):           # bateu na parede: tonto (2.3 s)
    k = K(t, (0, 0), (.3, 1), (1.8, .8), (2.15, 0)); a = 2 * pi * 1.05 * t; lost = K(t, (0, 0), (.1, 1), (.3, 0))
    h1 = K(t, (0, (13, 11, -22)), (.12, (17, 24, -12)), (.34, (18, 4.4, -2)), (1.02, (18, 4.4, -2)), (1.16, (17, 8, -7)), (1.3, (14, 4.4, -12)), (1.95, (14, 4.4, -12)), (2.08, (15, 8, -10)), (2.2, HOME), (2.3, HOME))
    h2 = K(t, (0, (13, 11, -22)), (.16, (19, 21, -8)), (.42, (17, 4.4, 1)), (.72, (17, 4.4, 1)), (.9, (12, 24, -13)), (1.45, (11, 25, -13)), (1.62, (15, 4.4, -10)), (2.3, HOME))      # leva a mao a testa
    p = dict(root=add(K(t, (0, (0, 1, -4)), (.12, (0, 2.5, 6)), (.36, (0, -1.6, 5)), (1.9, (0, -1, 2)), (2.3, (0, 0, 0))), (2.2 * sin(a) * k, 0, 1.3 * cos(a) * k)), body=(4 * cos(a) * k, 0, 5 * sin(a) * k), up=(K(t, (0, -20), (.12, 24), (.36, 4), (1.9, -3), (2.3, 0)) + 7 * cos(a - .7) * k, 6 * sin(a * .5) * k, 8 * sin(a - .7) * k), bot=(-3 * cos(a) * k, 0, -5 * sin(a) * k),
             head=(K(t, (0, -10), (.1, 30), (.34, -4), (1.9, -6), (2.3, 0)) + 12 * cos(a - 1.5) * k + K(t, (1.72, 0), (1.8, 5), (1.95, 0)), 14 * sin(a - 1.2) * k + shiver(t, K(t, (1.75, 0), (1.85, 11), (2.12, 0)), 0, 7), 15 * sin(a - 1.5) * k), R=h1, L=h2, Rq=(K(t, (0, 30), (.12, 40), (.34, 0), (1.05, 0), (1.18, -30), (1.3, 0), (1.98, 0), (2.08, -28), (2.2, 0)), 0, 0), Lq=(K(t, (0, 30), (.2, 30), (.42, 0), (.72, 0), (.92, 70), (1.45, 70), (1.62, 0)), K(t, (.72, 0), (.92, -25), (1.45, -25), (1.62, 0)), 0), Lc=K(t, (.7, 0), (.9, .35), (1.45, .35), (1.62, 0)), Rc=.3 * lost,
             hatp=(0, K(t, (0, 0), (.12, 5.5), (.32, 0), (.4, 1), (.48, 0)), K(t, (0, 0), (.12, -2), (.32, 0))), hat=(0, K(t, (0, 0), (.32, 360), (2.3, 360)), 7 * sin(a) * k), scale={"coracao": 1 - .1 * k})
    if c:
        p.update(cane=K3(t, (0, TRAIL), (.15, ((18, 22, -6), (.4, 1, .3), CX)), (.36, staff((14, .2, -17), (.1, 1, .3))), (1.9, staff((14, .2, -17), (.1, 1, .3))), (2.2, CREST), (2.3, CREST)), Rc=FISTC); p.pop("R"); p.pop("Rq")
    return p
def throw(t):                   # BOLA DE NEVE: cava no chao, ergue e arremessa por cima. Solta em 1.15 (tick 23); 1.9 s
    REL = 1.15
    r = K(t, (0, HOME), (.12, (19, 9, -12)), (.26, (16, 3.4, -21)), (.5, (19, 4.2, -3)), (.68, (21, 22, 6)), (.86, (15, 40, 10)), (.98, (15, 42, 11)), (1.08, (13, 45, -7)), (REL, (9, 36, -22)), (1.26, (0, 14, -24)), (1.42, (-1, 9, -18)), (1.7, (13, 9, -11)), (1.84, HOME), (1.9, HOME))
    q = K(t, (0, (0, 0, 0)), (.12, (10, 0, 0)), (.26, (-34, 0, 0)), (.5, (-66, 0, 30)), (.68, (-120, 0, 10)), (.86, (-178, 0, 0)), (.98, (-186, 0, 0)), (1.08, (-150, 0, 0)), (REL, (-82, 0, 0)), (1.26, (-34, 0, 0)), (1.6, (-20, 0, 0)), (1.84, (0, 0, 0)), (1.9, (0, 0, 0)))
    wind = K(t, (.2, 0), (.5, .5), (.86, 1), (.98, 1.08), (1.12, -.6), (1.26, -1.15), (1.5, -.7), (1.9, 0)); size = K(t, (.24, 0), (.5, .8), (.8, 1), (REL - .01, 1), (REL + .001, 0))
    return dict(root=K(t, (0, (0, 0, 0)), (.26, (0, -1.8, -2)), (.86, (2, 1.4, 4)), (.98, (2, 1.6, 4.6)), (1.2, (-1.5, -.4, -5)), (1.45, (-1, -.8, -4)), (1.9, (0, 0, 0))), body=(0, -10 * wind, -3 * wind), up=(K(t, (0, 0), (.26, -16), (.86, 15), (.98, 18), (1.24, -23), (1.45, -18), (1.9, 0)), -26 * wind + K(t, (0, 0), (.26, 18), (.5, 0)), 6 * wind), bot=(0, 8 * wind, 2 * wind), head=(K(t, (0, 0), (.24, -14), (.44, -8), (.86, 6), (1.24, -9), (1.9, 0)), K(t, (0, 0), (.24, -16), (.5, 4), (.98, 0), (1.9, 0)), -5 * wind),
                R=r, Rq=q, Rc=K(t, (0, 0), (.2, -.3), (.34, .45), (REL - .02, .4), (REL + .05, -.4), (1.4, .3), (1.8, 0)), Rs=K(t, (.1, 0), (.3, 1.4), (REL, 1.2), (1.5, 0)), Rp=K(t, (0, (0, 0, 0)), (.86, (1, -1.0, 0)), (REL, (1.4, -.2, 0)), (1.9, (0, 0, 0))), L=K(t, (0, HOME), (.72, HOME), (.8, add(HOME, (0, 4, -6))), (.9, (15, 4.4, -18)), (1.55, (15, 4.4, -18)), (1.68, add(HOME, (0, 5, -4))), (1.82, HOME), (1.9, HOME)), Lc=.25 * abs(wind), scale={"bola_mao": max(.001, size)})
def bells(t, c=False):          # SINOS: se encolhe, abre os bracos e chacoalha o corpo todo; 2.4 s (pingentes a partir do tick 16)
    sh = K(t, (.42, 0), (.55, 1), (1.7, .9), (2.0, 0)); a = 2 * pi * 4.2 * t; op = K(t, (0, 0), (.3, -.35), (.52, 1), (1.75, .92), (2.2, 0))
    h = lambda s: add(K(t, (0, HOME), (.3, (9, 11, -17)), (.52, (24, 29, -10)), (1.75, (23, 27, -9)), (2.02, (19, 13, -10)), (2.2, HOME), (2.4, HOME)), (0, 2.6 * sh * sin(a + (0 if s > 0 else pi)), 1.2 * sh * cos(a)))
    q = (K(t, (0, 0), (.3, -30), (.52, 48), (1.75, 40), (2.1, -14), (2.22, 0)), 0, K(t, (0, 0), (.52, 26), (1.75, 24), (2.2, 0)))
    p = dict(root=(1.5 * sh * sin(a), K(t, (0, 0), (.3, -3), (.54, 2.4), (1.7, 1.8), (2.05, -.8), (2.4, 0)) + .5 * sh * sin(2 * a), 0), body=(0, 6 * sh * sin(a + .5), 4 * sh * sin(a)), up=(K(t, (0, 0), (.3, -16), (.54, 14), (1.7, 11), (2.05, -4), (2.4, 0)), 11 * sh * sin(a + .8), 6.5 * sh * sin(a + .3)), bot=(0, -8 * sh * sin(a), -3 * sh * sin(a)), head=(K(t, (0, 0), (.3, -18), (.54, 20), (1.7, 16), (2.05, -5), (2.4, 0)), 9 * sh * sin(a - .7), 12 * sh * sin(a - .4)), R=h(1), L=h(-1), Rq=q, Lq=q, Rc=-.4 * op + .2 * sh * sin(a), Lc=-.4 * op - .2 * sh * sin(a), Rs=1.5 * max(0, op), Ls=1.5 * max(0, op), Rp=(0, -.6 * max(0, op), 0), Lp=(0, -.6 * max(0, op), 0), hatp=(0, .5 * sh * abs(sin(a)), 0), scale={"coracao": 1 + .08 * max(0, op)})
    if c: p.update(cane=K3(t, (0, CREST), (.3, staff((14, 1, -18), (0, 1, .1))), (.52, ((23, 29, -10), (.35, 1, -.2), CX)), (1.75, ((23, 28, -10), (.35, 1, -.2), CX)), (2.15, CREST), (2.4, CREST)), Rc=FISTC); g, D, X = p["cane"]; p["cane"] = (add(g, (0, 2 * sh * sin(a), 0)), nlerp(D, add(D, (.25 * sin(a), 0, .2 * cos(a))), sh), X); p.pop("R"); p.pop("Rq"); p["Rp"] = (0, -.4 * max(0, op), 0)
    return p
def roar(t, c=False):           # rugido: engole o ar, ergue o peito e solta; 2.4 s
    k = K(t, (.46, 0), (.6, 1), (1.65, .85), (1.95, 0)); op = K(t, (0, 0), (.32, -.3), (.6, 1), (1.7, .95), (2.15, 0)); v = lambda a, s: shiver(t, a * k, s, 10)
    h = lambda s: add(K(t, (0, HOME), (.32, (12, 6, -11)), (.6, (25, 23, -12)), (1.1, (26, 25, -11)), (1.7, (25, 23, -11)), (2.0, (19, 11, -10)), (2.16, HOME), (2.4, HOME)), (v(.35, s), v(.35, s + 2), 0))
    q = (K(t, (0, 0), (.32, -34), (.6, 34), (1.7, 30), (2.05, -12), (2.18, 0)), K(t, (.3, 0), (.6, -22), (1.7, -22), (2.1, 0)), K(t, (.3, 0), (.6, 34), (1.7, 32), (2.1, 0)))
    p = dict(root=K(t, (0, (0, 0, 0)), (.34, (0, -2.6, 2.5)), (.6, (0, 2.6, -1.5)), (1.7, (0, 2, -1)), (2.4, (0, 0, 0))), body=(K(t, (0, 0), (.34, -4), (.6, 6), (1.7, 5), (2.4, 0)), 0, v(.5, 3)), up=(K(t, (0, 0), (.34, -15), (.6, 17), (1.15, 20), (1.7, 15), (2.05, -4), (2.4, 0)) + v(.7, 1), v(.9, 4), v(.6, 6)), bot=(K(t, (0, 0), (.6, -6), (1.7, -5), (2.4, 0)), 0, 0),
             head=(K(t, (0, 0), (.36, -24), (.6, 26), (.95, 31), (1.7, 24), (2.05, -6), (2.4, 0)) + v(1.8, 2), v(3.2, 5) + 9 * sin(pi * 2 * max(0, t - .6) / 1.1) * k, v(3, 7)), R=h(1), L=h(-1), Rq=q, Lq=q, Rc=-.5 * max(0, op) + .3 * max(0, -op), Lc=-.5 * max(0, op) + .3 * max(0, -op), Rs=2 * max(0, op), Ls=2 * max(0, op), Rp=(0, -.5 * max(0, op), 0), Lp=(0, -.5 * max(0, op), 0),
             hatp=(0, K(t, (.5, 0), (.66, 5), (.88, 0), (.97, 1), (1.05, 0)), 0), hat=(K(t, (.5, 0), (.66, -16), (.88, 0)), K(t, (.5, 0), (.88, 360), (2.4, 360)), K(t, (.5, 0), (.66, 12), (.88, 0))), scale={"coracao": 1 + .14 * k + v(.03, 1), "costelas": K(t, (0, (1, 1, 1)), (.34, (1.04, 1.03, 1.05)), (.6, (1.07, 1.05, 1.09)), (1.7, (1.05, 1.03, 1.06)), (2.2, (1, 1, 1)))})
    if c: p.update(cane=K3(t, (0, CREST), (.32, staff((13, .3, -17), (0, 1, .2))), (.6, ((25, 25, -11), (.5, 1, -.1), CX)), (1.7, ((25, 25, -11), (.5, 1, -.1), CX)), (2.12, CREST), (2.4, CREST)), Rc=FISTC); p.pop("R"); p.pop("Rq")
    return p

# ================================================================== troca de fase e bengala
def draw_cane(t):               # 4 s: ruge, leva a mao as costas (1.4), tranco (1.85: troca de bengala), gira no alto, crava (3.05 = tick 61)
    SW, HIT = 1.85, 3.05
    if t < 1.05: p = roar(t * 1.45); g = None
    else: p = {}
    bl = S(t, .82, 1.1)          # do rugido para a busca
    tug = K(t, (1.5, 0), (1.6, 1), (1.68, .2), (1.78, 1.25), (SW, .4), (1.95, 0))
    q = dict(root=add(K(t, (1.0, (0, 0, 0)), (1.4, (-1.5, -2, 1)), (1.78, (-1.5, -2.4, 1.6)), (2.0, (1.5, 3, -1)), (2.75, (0, 3.6, 3)), (2.94, (0, 4, 4)), (HIT, (0, -1.6, -4)), (3.2, (0, -.8, -3.4)), (3.6, (0, -.4, -2)), (4, (0, 0, 0))), (tug * .8, tug * .8, 0)), body=(0, K(t, (1, 0), (1.5, 9), (2.0, -9), (2.4, 0)), 0),
             up=add(K(t, (1.0, (0, 0, 0)), (1.42, (-20, 24, -10)), (1.8, (-21, 27, -12)), (1.98, (16, -22, 8)), (2.3, (8, 0, 0)), (2.78, (19, -5, 0)), (2.94, (23, -6, 0)), (HIT, (-22, 7, 0)), (3.25, (-16, 5, 0)), (4, (0, 0, 0))), (tug * 5, tug * -6, tug * 5 + ring(t, HIT, 3, 6, 8))), bot=(0, K(t, (1, 0), (1.5, -8), (2, 8), (2.5, 0)), 0),
             head=add(K(t, (1.0, (0, 0, 0)), (1.42, (-10, -8, 14)), (1.8, (-12, -4, 16)), (2.0, (18, 8, -6)), (2.35, (6, 0, 0)), (2.94, (10, 0, 0)), (HIT, (-12, 0, 0)), (3.3, (8, 0, 0)), (3.55, (12, 5, 6)), (4, (0, 0, 0))), (shiver(t, 1.5 * tug, 1), shiver(t, 2 * tug, 3), 0)),
             L=K(t, (1.0, HOME), (1.1, add(HOME, (1, 6, -4))), (1.25, (14, 4.4, -15)), (1.86, (14, 4.4, -15)), (2.05, (21, 21, -9)), (2.8, (20, 25, -8)), (HIT, (20, 12, -4)), (3.3, (19, 8, -8)), (3.5, HOME), (4, HOME)), Lq=(K(t, (1.9, 0), (2.1, 30), (2.9, 26), (3.2, -12), (3.5, 0)), 0, K(t, (1.9, 0), (2.1, 26), (2.9, 26), (3.4, 0))), Lc=K(t, (1.2, .1), (1.8, .4), (2.05, -.5), (2.9, -.4), (3.5, 0)), Ls=K(t, (1.9, 0), (2.1, 1.6), (3, 1.4), (3.5, 0)),
             hatp=(0, K(t, (SW, 0), (2.0, 3), (2.2, 0), (HIT, 0), (HIT + .1, 2.6), (HIT + .26, 0)), 0), scale={"coracao": 1.1 - .1 * S(t, 3.2, 4), "Bottom": K(t, (HIT - .05, (1, 1, 1)), (HIT + .05, (1.07, .9, 1.07)), (HIT + .3, (1, 1, 1))), "rastro": K(t, (HIT, (1, 1, 1)), (HIT + .07, (1.4, 2.4, 1.4)), (HIT + .6, (1, 1, 1)))}, Rp=K(t, (1, (0, 0, 0)), (1.4, (.4, .8, .6)), (2.1, (.6, -.3, 0)), (4, (0, 0, 0))), Rc=K(t, (.9, (0, 0, 0, 0)), (1.25, (-.5, -.5, -.5, -.4)), (1.45, FISTC), (4, FISTC)))
    if t < 1.1: q = {**blend(p, q, bl)}
    q["_cane"] = t
    return q
def blend(a, b, k):
    out = {}
    for key in set(a) | set(b):
        d = HOME if key in ("R", "L") else DEF.get(key); x, y = a.get(key, d), b.get(key, d)
        if key == "scale": out[key] = {**y, **x} if k < .5 else y; continue
        if isinstance(x, tuple) and not isinstance(y, tuple): y = (y,) * len(x)
        if isinstance(y, tuple) and not isinstance(x, tuple): x = (x,) * len(y)
        out[key] = mix(x, y, k) if isinstance(x, tuple) else x + (y - x) * k
    return out
def cane_draw(t, f):            # a mao vai ate a bengala das costas (onde ela estiver naquele quadro), arranca e gira
    Ru, Tu = f.W["Upper"]; B_ = Ru @ BACK; onback = (tuple(Ru @ BACK_P + Tu), tuple(B_[:, 0]), tuple(B_[:, 1])); SW, HIT = 1.85, 3.05
    if t <= SW: return onback
    a = 2 * pi * S(t, 2.02, 2.62)                  # uma volta inteira no alto
    spin = ((9 + 2 * sin(a), 45, -4), (cos(a) * .97, .22, sin(a) * -.97), (0, 1, 0))
    high = ((10, 47, 3), (.05, .75, .66), (0, -.5, -1)); hit = staff((9, .3, -21), (.12, 1, .22))
    if t < 2.02: return K3(t, (SW, onback), (2.02, spin))
    if t < 2.62: return spin
    return K3(t, (2.62, spin), (2.84, high), (2.94, high), (HIT, hit), (3.45, hit), (3.85, CREST), (4, CREST))

def candy(t):                   # BOLA DOCE: ergue a bengala, a bola cresce no gancho, arremessa como um taco. Solta em 1.2 (tick 24); 1.9 s
    REL = 1.2; w_ = K(t, (0, 0), (.5, .6), (.9, 1), (1.02, 1.1), (1.2, -.7), (1.36, -1.1), (1.9, 0)); a = 2 * pi * 1.6 * max(0, t - .4) * K(t, (.4, 0), (.6, 1), (.95, 0))
    st = K(t, (.4, 0), (.6, 1), (.9, 0)); c = K3(t, (0, CREST), (.42, ((13, 34, -11), (0, 1, -.35), (0, -.4, -1))), (.86, ((15, 41, 4), (.15, .72, .75), (0, .7, -.75))), (1.02, ((15, 42, 5), (.15, .6, .85), (0, .8, -.65))), (REL, ((9, 38, -17), (-.05, .85, -.6), (0, -.6, -.9))), (1.34, ((3, 19, -23), (-.3, -.1, -1), (0, -1, .1))), (1.5, ((3, 16, -21), (-.3, -.1, -1), (0, -1, .1))), (1.82, CREST), (1.9, CREST))
    c = (c[0], nlerp(c[1], add(c[1], (.35 * sin(a), 0, .35 * cos(a))), st), c[2])
    return dict(root=K(t, (0, (0, 0, 0)), (.3, (0, -1.4, 0)), (.9, (1.5, 2, 3.6)), (1.02, (1.5, 2.4, 4.4)), (1.28, (-1, -.6, -5)), (1.5, (-1, -.8, -4)), (1.9, (0, 0, 0))), body=(0, -7 * w_, 0), up=(K(t, (0, 0), (.3, -4), (.9, 16), (1.02, 20), (1.3, -22), (1.5, -17), (1.9, 0)), -20 * w_, 4 * w_), bot=(0, 6 * w_, 0), head=(K(t, (0, 0), (.45, 14), (.8, 10), (1.02, 6), (1.3, -10), (1.9, 0)), K(t, (0, 0), (.45, 8), (.95, 0)), -4 * w_), cane=c, Rc=FISTC, L=K(t, (0, HOME), (.62, HOME), (.72, add(HOME, (1, 5, -5))), (.86, (15, 4.4, -19)), (1.5, (15, 4.4, -19)), (1.64, add(HOME, (0, 5, -5))), (1.8, HOME), (1.9, HOME)), Lc=.25 * abs(w_), scale={"bola_doce": max(.001, K(t, (.35, 0), (.62, .7), (.7, .62), (.9, 1.08), (1.0, 1), (REL - .01, 1), (REL + .001, 0)))})
def sweep(t):                   # VARRIDA: enrola o corpo e da uma volta inteira com a bengala rente ao chao (ticks 15 a 22); 1.8 s
    a = K(t, (0, 0), (.3, -22), (.62, -38), (.7, -36), (.86, 120), (1.0, 270), (1.12, 352), (1.3, 372), (1.5, 360), (1.8, 360)); low = K(t, (0, 0), (.5, 1), (1.3, 1), (1.6, 0)); s_ = K(t, (.62, 0), (.8, 1), (1.05, 1), (1.3, 0))
    R = Rm((0, a, 0)); r = lambda v: tuple(R @ V(*v)); wd = K(t, (0, 0), (.62, 1), (.86, -.2), (1.2, 0)); side = lambda z: (r(z[0]), r(z[1]), r(z[2]))
    out_ = K3(t, (0, CREST), (.34, ((20, 13, -4), (.75, -.1, .7), (0, -1, 0))), (.62, ((18, 9, 4), (.6, -.12, .8), (0, -1, 0))), (.84, ((22, 7.5, -9), (.95, -.1, -.32), (0, -1, 0))), (1.12, ((20, 7.5, -13), (.75, -.1, -.66), (0, -1, 0))), (1.3, ((17, 9, -14), (.3, 0, -1), (0, -1, 0))), (1.66, CREST), (1.8, CREST))
    lh = K(t, (0, HOME), (.2, HOME), (.34, add(HOME, (-1, 5, -4))), (.46, (11, 4.4, -14)), (.68, (11, 4.4, -14)), (.84, (22, 15, 4)), (1.12, (21, 14, 3)), (1.34, (16, 4.4, -10)), (1.8, HOME)); lw = r((-lh[0], lh[1], lh[2]))
    plantd = K(t, (.62, 1), (.72, 0), (1.3, 0), (1.34, 1)); lp = mix(lw, (-lh[0], lh[1], lh[2]), plantd if t < 1 else 0)
    return dict(root=(0, K(t, (0, 0), (.5, -3.2), (.68, -3.4), (.86, -1), (1.1, -1.4), (1.4, -1), (1.8, 0)), 0), rr=(0, a, 0), body=(0, 0, -5 * s_), up=(-9 * low, K(t, (0, 0), (.62, -20), (.84, 22), (1.12, 10), (1.5, 0)), -4 * s_), bot=(0, K(t, (.5, 0), (.85, -26), (1.15, -10), (1.3, 9), (1.6, 0)), 0), head=(4 * low, K(t, (0, 0), (.35, 26), (.62, 34), (.8, -10), (1.12, 10), (1.5, 0)), 6 * s_), hat=(0, 0, -8 * s_), cane=side(out_), Rc=FISTC, Rp=(0, -.5 * low, .4 * low), L=(-lp[0], lp[1], lp[2]), Lq=(0, 0, 20 * s_), Lc=-.3 * s_, Ls=s_, scale={"rastro": (1 + .5 * s_, 1 + 1.4 * s_, 1 + .5 * s_)}, _wrap=1.5)
def plunge(t):                  # CRAVADA: duas maos no cabo, crava na frente em 1.05 (tick 21), fica presa e solta em 4.0; 4.4 s
    HIT = 1.05; TUG = [(1.7, 1), (2.25, 1.1), (2.8, 1.2), (3.25, .9), (3.55, 1.3)]; tug = sum(k * K(t, (a - .2, 0), (a, 1), (a + .08, .8), (a + .24, 0)) for a, k in TUG)
    side = K(t, (1.4, 0), (1.7, 5), (2.0, 0), (2.25, -7), (2.5, 0), (2.8, 7), (3.1, 0), (3.55, -4), (3.8, 0)); high = ((5, 49, 2), (0, .62, .78), (0, .8, -.6)); D = (.02, 1, .52); hit = staff((3, -3.5, -31), D)
    c = K3(t, (0, CREST), (.3, ((10, 30, -15), (0, 1, .1), CX)), (.62, high), (.88, (add(high[0], (0, 1.5, 2)), (0, .45, .9), (0, .9, -.45))), (HIT, hit), (3.9, hit), (4.02, ((9, 27, -14), (.1, 1, .1), CX)), (4.28, CREST), (4.4, CREST))
    c = (add(c[0], (side * .12, .5 * tug, .8 * tug)), nlerp(c[1], add(c[1], (.05 * side * .2, 0, .07 * tug)), 1), c[2])
    two = 7.0 if .34 < t < 4.0 else None; go = K(t, (0, HOME), (.16, add(HOME, (-2, 8, -4))), (.36, (4, 23, -14))); back = K(t, (3.98, (3, 25, -12)), (4.16, add(HOME, (0, 5, -2))), (4.3, HOME), (4.4, HOME))
    return dict(root=add(K(t, (0, (0, 0, 0)), (.2, (0, -2, 0)), (.62, (0, 4, 3.5)), (.88, (0, 5, 5)), (HIT, (0, -2, -6.5)), (1.2, (0, -1.2, -6)), (3.9, (0, -1, -5)), (4.04, (0, 2, 5)), (4.2, (0, -.8, 3)), (4.4, (0, 0, 0))), (side * .25, tug * .7, tug * 2.2)), body=(K(t, (0, 0), (.62, 5), (HIT, -8), (3.9, -6), (4.05, 6), (4.4, 0)) + tug * 3, side * .6, side * .3), up=(K(t, (0, 0), (.2, -8), (.62, 20), (.88, 26), (HIT, -27), (1.25, -21), (3.9, -20), (4.05, 16), (4.4, 0)) + tug * 10 + ring(t, HIT, 3, 6, 8), side * 1.4, side), bot=(K(t, (.5, 0), (.88, -6), (HIT, 7), (1.5, 0)), -side * .8, 0),
                head=(K(t, (0, 0), (.2, -8), (.62, 14), (.88, 10), (HIT, -18), (1.3, -8), (3.9, -10), (4.06, 20), (4.4, 0)) + ring(t, HIT, 7, 5, 6) + tug * 5, side * -2 + shiver(t, 2.4 * tug, 1), side * 1.3 + shiver(t, 1.5 * tug, 4)), cane=c, Rc=FISTC, two=two, L=go if t <= .5 else back, Lc=K(t, (.1, 0), (.24, -.4), (.38, .9), (3.95, .9), (4.1, 0)), hatp=(0, K(t, (HIT, 0), (HIT + .1, 3.8), (HIT + .26, 0), (HIT + .33, .7), (HIT + .4, 0)), 0),
                scale={"Bottom": K(t, (HIT - .06, (1, 1, 1)), (HIT + .04, (1.08, .87, 1.08)), (HIT + .22, (1, 1, 1))), "rastro": K(t, (HIT, (1, 1, 1)), (HIT + .06, (1.4, 2.3, 1.4)), (HIT + .6, (1, 1, 1))), "coracao": 1 + .1 * tug})
def hook(t):                    # GANCHO: mira, estica a bengala (0.75 a 0.95 = ticks 15 a 19; quem estica e o jogo) e puxa ate 1.5; 2.1 s
    aim = ((14, 24, -4), (.02, .02, -1), (0, -1, 0)); back = ((17, 25, 8), (.05, .05, -1), (0, -1, 0)); out_ = ((10, 25, -23), (0, 0, -1), (0, -1, 0)); w_ = K(t, (0, 0), (.6, 1), (.72, 1.1), (.88, -1), (1.05, -.9), (1.5, .8), (1.75, .5), (2.1, 0)); pull = K(t, (1.05, 0), (1.2, .5), (1.3, .4), (1.5, 1), (1.7, .7), (2.0, 0))
    return dict(root=K(t, (0, (0, 0, 0)), (.6, (1, -1, 4)), (.72, (1, -1, 4.6)), (.9, (-1, -.6, -6)), (1.05, (-1, -.6, -6)), (1.5, (1, .8, 5)), (1.75, (.5, 0, 3)), (2.1, (0, 0, 0))), body=(0, -8 * w_, 0), up=(K(t, (0, 0), (.6, 5), (.72, 7), (.9, -17), (1.05, -15), (1.5, 15), (1.8, 5), (2.1, 0)), -26 * w_, 3 * w_), bot=(0, 9 * w_, 0), head=(K(t, (0, 0), (.4, -5), (.72, -4), (.9, 5), (1.5, 9), (2.1, 0)), 0, -6 * w_), cane=K3(t, (0, CREST), (.38, aim), (.62, back), (.73, back), (.88, out_), (1.06, out_), (1.5, back), (1.66, ((18, 27, 2), (.2, .6, -.7), CX)), (1.98, CREST), (2.1, CREST)), Rc=FISTC, Rp=K(t, (0, (0, 0, 0)), (.6, (1.2, -.4, .6)), (.9, (1, -.3, 0)), (2.1, (0, 0, 0))), L=K(t, (0, HOME), (.2, add(HOME, (0, 7, -4))), (.36, (14, 4.4, -19)), (1.6, (14, 4.4, -19)), (1.74, add(HOME, (0, 6, -5))), (1.9, HOME), (2.1, HOME)), Lc=.3 * pull + .15)

# ================================================================== cenas
def arrival(t):                 # CHEGADA (9 s, junto com a camera): so aparece em 4.5. Uma mao, a outra, sai da neve, cresce e ruge em 7.0
    if t > 6.75:
        r = roar(min(2.4, (t - 6.75) * 1.06)); base_ = up_from(6.75); k = S(t, 6.75, 7.0); return blend(base_, r, k) if k < 1 else r
    return up_from(t)
def up_from(t):
    rh = (12.5, 4.4, -25); lh = (13, 4.4, -22)
    R = K(t, (4.45, (11, -22, -20)), (4.6, (12, 2, -26)), (4.76, (13, 15, -25)), (4.86, (13, 14, -26)), (4.96, rh), (6.2, rh), (6.36, add(HOME, (1, 7, -7))), (6.52, HOME), (9, HOME)); L = K(t, (5.05, (12, -22, -16)), (5.2, (13, 5, -20)), (5.34, (14, 17, -20)), (5.42, (14, 16, -22)), (5.52, lh), (6.32, lh), (6.48, add(HOME, (1, 7, -6))), (6.64, HOME), (9, HOME))
    heave = K(t, (5.5, 0), (5.72, 1), (5.84, .6), (6.05, 1.2), (6.4, 0))
    return dict(under=t < 6.3, root=(1.6 * wav(t, .9) * S(t, 5.5, 5.8) * (1 - S(t, 6.3, 6.7)), K(t, (4.4, -52), (5.5, -46), (5.74, -29), (5.86, -31), (6.12, -8), (6.24, -9.5), (6.5, 0), (9, 0)), K(t, (5.4, 7), (6.1, -4), (6.5, 0), (9, 0))), body=(0, 0, 0), up=(K(t, (5.4, -26), (5.74, -8), (5.86, -18), (6.12, 6), (6.3, -14), (6.6, -3), (6.75, 0)), K(t, (5.5, 14), (5.74, -8), (5.9, -4), (6.12, 9), (6.5, 0)), 3 * heave), bot=(0, 0, 0),
                head=(K(t, (5.4, -34), (5.8, -30), (6.12, -20), (6.35, -24), (6.55, 4), (6.75, 0)), K(t, (5.6, 0), (5.85, 16), (6.1, -14), (6.35, -10), (6.5, 0)), K(t, (5.6, 0), (6.1, -10), (6.38, 9), (6.55, 0))), R=R, L=L, Rq=(K(t, (4.45, 80), (4.76, 55), (4.88, 20), (4.96, -6), (5.1, 0), (6.2, 0), (6.34, -40), (6.52, 0)), 0, 0), Lq=(K(t, (5.05, 80), (5.34, 55), (5.44, 20), (5.52, -6), (5.66, 0), (6.32, 0), (6.46, -40), (6.64, 0)), 0, 0),
                Rc=K(t, (4.5, .6), (4.76, -.55), (4.96, -.1), (5.1, .35), (6.1, .5), (6.5, 0)), Lc=K(t, (5.1, .6), (5.34, -.55), (5.52, -.1), (5.7, .35), (6.2, .5), (6.6, 0)), Rs=K(t, (4.5, 0), (4.8, 2), (5.1, 1.4), (6.4, 0)), Ls=K(t, (5.1, 0), (5.36, 2), (5.6, 1.4), (6.5, 0)), scale={"rastro": K(t, (5.5, (.4, .1, .4)), (6.2, (1.7, 3, 1.7)), (6.8, (1, 1, 1)))})
def leave(t):                   # vai embora: larga o corpo e afunda na neve; 2.6 s
    k = K(t, (.5, 0), (1.0, .18), (1.2, .16), (2.4, 1)); h = K(t, (0, HOME), (1.0, HOME), (1.6, add(HOME, (-1, 10, -6))), (2.4, (12, -30, -14)))
    return dict(root=(.8 * wav(t, 1.2), -58 * k, 0), up=(K(t, (0, 0), (.4, 12), (.9, -12), (2.4, -20)), 0, 3 * wav(t, 1.2)), head=(K(t, (0, 0), (.4, 14), (.9, -14), (1.4, 10), (2.4, 14)), K(t, (.8, 0), (1.3, 22), (2, 0)), 0), R=h, L=h, Rc=K(t, (1, 0), (1.5, .5), (2.4, .9)), Lc=K(t, (1, 0), (1.5, .5), (2.4, .9)), scale={"rastro": K(t, (0, (1, 1, 1)), (1, (1.6, 2.6, 1.6)), (2.4, (1.5, .2, 1.5)))})
def over(t, up, head, **k):     # movimento curto por cima do parado (comeca e termina nele). O jogo desconta o parado e soma so a diferenca no golpe que estiver tocando
    p = idle(t / 5.0); return {**p, **k, "up": add(p["up"], up), "head": add(p["head"], head)}
def hit(t):                     # tranco de quem apanhou; 0.4 s
    k = K(t, (0, 0), (.06, 1), (.16, -.3), (.27, .12), (.4, 0)); return over(t, (6 * k, 3 * k, -4 * k), (-7 * k, 5 * k, 7 * k))
def death(t):                   # MORTE (8 s, com camera): cambaleia, os bracos quebram (1.5 e 2.3), desmorona em 3.2, a cartola cai em cima (4.3), a bengala finca (4.9) e encolhe
    slow = K(t, (0, 0), (1.0, .55), (3.0, 2.55), (8, 7.55)); u = slow    # o primeiro segundo passa devagar
    B1, B2, FALL = 1.05, 1.85, 2.75                                      # em "u"
    r1 = K(u, (0, HOME), (.18, (18, 9, -13)), (.5, (15, 4.4, -19)), (2.0, (15, 4.4, -19)))
    c = K3(u, (0, CREST), (.2, ((19, 24, -8), (.35, 1, .1), CX)), (.5, staff((11, .3, -18), (.15, 1, .25))), (B2, staff((11, .3, -18), (.15, 1, .32)))) if u < B2 else staff((11, .3, -18), (.15, 1, .32))
    fallL = K(u, (B1, (0, 0, 0)), (B1 + .2, (-2, -5, 1)), (B1 + .42, (-5, -14.5, 1)), (B1 + .5, (-5, -13.6, 1)), (B1 + .58, (-5, -14.6, 1)), (7, (-5, -14.6, 1))); fallR = K(u, (B2, (0, 0, 0)), (B2 + .2, (2, -4, 0)), (B2 + .4, (5, -14, 0)), (B2 + .48, (5, -13.2, 0)), (B2 + .56, (5, -14.2, 0)), (7, (5, -14.2, 0)))
    dn = K(u, (FALL, 0), (FALL + .22, .5), (FALL + .5, 1), (FALL + .6, .94), (FALL + .72, 1)); st = lambda a, b_: K(u, (a, 0), (a + .08, b_), (a + .3, b_ * .4), (a + .7, 0))
    lie = K(u, (B1, 0), (B1 + .42, 1)); lier = K(u, (B2, 0), (B2 + .4, 1))
    p = dict(root=(K(u, (0, 0), (.3, -2), (.7, 1.5), (B1, 0), (B1 + .3, -2.5), (B2, .5), (B2 + .4, 2), (FALL, 0)), K(u, (0, 0), (.2, 1), (.5, -1), (B2, -1.2), (B2 + .35, -3), (FALL, -3)), K(u, (0, 0), (.22, 4), (.6, -1), (FALL, 0))), body=(K(u, (0, 0), (.22, 7), (.6, -4), (B2, -4), (FALL, -2)), 0, K(u, (B1, 0), (B1 + .35, 7), (B2, 3), (B2 + .35, -5), (FALL, 0))),
             up=(K(u, (0, 0), (.2, 20), (.55, -14), (.9, -9), (B1, -12), (B1 + .3, -20), (B2, -16), (B2 + .35, -24), (FALL, -10), (FALL + .5, -22)), K(u, (0, 0), (.2, -12), (.6, 5), (B1 + .3, 13), (B2 + .3, -10), (FALL, 0)), K(u, (0, 0), (.2, -6), (B1, 0), (B1 + .3, 11), (B2, 6), (B2 + .35, -8), (FALL, 2), (FALL + .5, 6)) + shiver(u, .8 * S(u, .8, 1.2) * (1 - S(u, FALL, FALL + .3)), 1, 6)), upos=(0, -9.5 * dn, -3 * dn), bpos=(0, -2.4 * dn, 0),
             head=(K(u, (0, 0), (.14, 30), (.5, -14), (.9, -8), (B1 + .1, 16), (B2, -10), (B2 + .1, 18), (FALL - .15, 6), (FALL + .5, 4), (FALL + .62, 13), (FALL + .75, 9)), K(u, (0, 0), (.16, 18), (.6, -10), (B1 + .15, -20), (B2 + .15, 20), (FALL, 0), (FALL + .5, 26)), K(u, (0, 0), (.6, 6), (FALL, -6), (FALL + .5, 21), (FALL + .62, 17), (FALL + .75, 20))), hpos=K(u, (FALL, (0, 0, 0)), (FALL + .5, (1, 2.4, -5)), (FALL + .6, (1, 4.6, -5)), (FALL + .72, (1, 3, -5.2)), (8, (1, 2.8, -5.2))),
             R=r1, Rq=(0, 0, 0), L=mix(K(u, (0, HOME), (.2, (20, 22, -8)), (.55, (17, 4.4, -14)), (B1, (17, 4.4, -14))), (29, 3.2, -6), lie), Lq=mix((0, 0, 0), (-6, -60, 0), lie), armL=fallL, armR=fallR, Lc=K(u, (B1, 0), (B1 + .5, .55), (2.4, .4)), Lp=mix((0, 0, 0), (0, -.4, 1.5), lie), Rp=mix((0, 0, 0), (0, -.4, 1.5), lier),
             scale={"Upper": K(u, (FALL, (1, 1, 1)), (FALL + .5, (1.16, .7, 1.16)), (FALL + .62, (1.1, .78, 1.1)), (FALL + .75, (1.15, .71, 1.15)), (8, (1.17, .69, 1.17))), "head": K(u, (FALL, (1, 1, 1)), (FALL + .5, (.862, 1.43, .862)), (FALL + .62, (.91, 1.28, .91)), (FALL + .75, (.87, 1.41, .87)), (8, (.855, 1.45, .855))), "Bottom": K(u, (FALL, (1, 1, 1)), (FALL + .5, (1.25, .62, 1.25)), (FALL + .62, (1.2, .7, 1.2)), (8, (1.27, .62, 1.27))), "coracao": max(.001, K(u, (0, 1.1), (.4, .9), (B1, 1.15), (B1 + .4, .8), (B2, 1.1), (FALL, .7), (FALL + 1, .001))), "rastro": K(u, (FALL, (1, 1, 1)), (FALL + .25, (1.5, 3.2, 1.5)), (FALL + .7, (1.7, 2.2, 1.7)), (8, (1.7, 2.0, 1.7)))},
             hatp=K(u, (FALL - .05, (0, 0, 0)), (FALL + .4, (-1, 21, 1)), (FALL + .62, (-1, 23, 1)), (FALL + 1.05, (0, 0, .3)), (FALL + 1.15, (0, 1.6, .3)), (FALL + 1.25, (0, 0, .3)), (8, (0, 0, .3))), hat=K(u, (FALL - .05, (0, 0, 0)), (FALL + .5, (-25, 200, 15)), (FALL + 1.05, (-2, 360, -9)), (FALL + 1.15, (-7, 360, -14)), (FALL + 1.25, (-2, 360, -10)), (8, (-2, 360, -10))), _death=(u, B2, lier, c))
    return p
def death_arm(p, f):            # braco direito: apoiado na bengala ate quebrar; depois a bengala voa, gira e finca do lado
    u, B2, lie, c = p["_death"]
    if u < B2: return dict(cane=c, Rc=FISTC, back=c)
    g, D, X = c; k = u - B2; fly = K(k, (0, 0), (1.05, 1)); a = 2 * pi * 2.25 * fly; end = V(19, 14.6, -10)
    pos = V(*g) * (1 - fly) + end * fly + V(0, 34 * 4 * fly * (1 - fly), 0); th = math.atan2(D[2], D[1]) * (1 - fly) + 2 * pi * 2 * fly; land = ring(k, 1.05, .12, 5, 5)
    D2 = (D[0] * (1 - fly) + .14 * fly + land, cos(th), sin(th)); X2 = (0, sin(th) if abs(cos(th)) > .01 else 1, -cos(th)); s_ = K(u, (5.9, 1), (6.7, .36))
    return dict(R=mix((13, 12, -17), (28, 3.2, -9), lie), Rq=mix((0, 0, 0), (-6, -60, 0), lie), Rc=.5, back=(tuple(pos - V(0, (1 - s_) * 14.6, 0)), D2, X2), scale={**p["scale"], "arma": s_})
def bafo(t):                    # sopro gelado, de vez em quando: enche o peito e solta; 1.6 s
    k = K(t, (0, 0), (.3, -1), (.52, 1), (.95, .7), (1.6, 0)); return over(t, (-3.5 * k, 0, 0), (-4 * k, 0, 0))

def particles(name, f, t, L):   # ossos p_*: nascem, andam e somem
    def life(b, ph, n, move, size):
        k = ((t / L) * n - ph) % 1.0; s = size * min(1, k / .15) * (1 if k < .55 else max(0, 1 - (k - .55) / .45)); f.pos[b] = V(*move(k)); f.scl[b] = V(*(max(.001, s),) * 3)
    if name == "bafo":
        for i in range(5): life(f"p_bafo_{i + 1}", 0, 1, lambda k, i=i: ((i - 2) * 1.2 * k, -5.2 - 1.2 * k + 2.6 * k * k, -15.8 - (8.5 + i) * k), 1.05)
        return
    for i in range(18): b = f"p_neve_{i + 1}"; y = O[b][1]; life(b, (i * .381) % 1, 1, lambda k, i=i, y=y: (1.6 * sin(k * 7 + i), 42 - y - 41 * k, 1.3 * cos(k * 6 + i * 2)), .75 + .2 * (i % 3))
    for i in range(9): life(f"p_brasa_{i + 1}", (i * .618) % 1, 2, lambda k, i=i: (1.6 * sin(k * 7 + i * 2) * k, k * (9 + i % 4 * 2), 1.5 * cos(k * 6 + i) * k + 3 * k), 1.1)
    for s, c in ((1, "e"), (-1, "d")):
        for i in range(4): life(f"p_olho_{c}{i + 1}", i * .25 + (.12 if s > 0 else 0), 4, lambda k, s=s, i=i: (s * (.3 + k * 3.6), k * 3.4 + .4 * sin(k * 8 + i), -1.5 - 1.6 * sin(k * 3) + k * 3.0), 1.0)
    i = 0
    while f"p_peito_{i + 1}" in O: life(f"p_peito_{i + 1}", (i * .29) % 1, 2, lambda k, i=i: (sin(k * 6 + i) * .7, k * 6, -k * 1.6), .9); i += 1

#            funcao, duracao (s), repete, tempo de 0 a 1
ANIMS = {"idle": (idle, 5.0, 1, 1), "idle_cane": (lambda t: idle(t, 1), 5.0, 1, 1), "walk": (walk, 1.6, 1, 1), "walk_cane": (lambda t: walk(t, 1), 1.6, 1, 1),
         "slam": (slam, 2.9, 0, 0), "dash_in": (dash_in, .8, 0, 0), "dash_run": (dash_run, .45, 1, 1), "dash_end": (dash_end, .7, 0, 0), "stun": (stun, 2.3, 0, 0), "throw": (throw, 1.9, 0, 0), "bells": (bells, 2.4, 0, 0), "roar": (roar, 2.4, 0, 0),
         "draw_cane": (draw_cane, 4.0, 0, 0), "candy": (candy, 1.9, 0, 0), "sweep": (sweep, 1.8, 0, 0), "plunge": (plunge, 4.4, 0, 0), "hook": (hook, 2.1, 0, 0), "dash_in_cane": (lambda t: dash_in(t, 1), .8, 0, 0), "dash_run_cane": (lambda t: dash_run(t, 1), .45, 1, 1), "dash_end_cane": (lambda t: dash_end(t, 1), .7, 0, 0),
         "stun_cane": (lambda t: stun(t, 1), 2.3, 0, 0), "bells_cane": (lambda t: bells(t, 1), 2.4, 0, 0), "roar_cane": (lambda t: roar(t, 1), 2.4, 0, 0), "arrival": (arrival, 9.0, 0, 0), "death": (death, 8.0, 0, 0), "leave": (leave, 2.6, 0, 0), "hit": (hit, .4, 0, 0), "bafo": (bafo, 1.6, 0, 0), "aura": (idle, 5.0, 1, 1)}

def sample(name):
    fn, L, loop, cyc = ANIMS[name]; n = round(L * FPS); fr = []; prev = None; wrap = None
    for i in range(n + 1):
        t = L * i / n; p = fn((i % n) / n if cyc else t); extra = {}
        wrap = p.pop("_wrap", None); ct = p.pop("_cane", None)
        if ct is not None and ct > .95:
            f0 = pose({**p, "cane": None}, prev); reach = cane_draw(ct, f0); k = S(ct, .95, 1.42)
            if k < 1:                          # do ar ate a bengala: a mao faz um arco por fora
                A_ = basis(*reach[1:]); w0 = f0.at("hand", GRIP); R0 = f0.W["hand"][0] @ basis((-1, 0, 0), (0, 0, -1)); now = (tuple(w0), tuple(R0[:, 0]), tuple(R0[:, 1])); c = K3(k, (0, now), (1, reach)); extra["cane"] = (add(c[0], (7 * sin(pi * k), 6 * sin(pi * k), 0)), c[1], c[2])
            else: extra["cane"] = reach
        if "_death" in p: extra = death_arm(p, None); p.pop("_death")
        f = pose({**p, **extra}, prev); fr.append(f); prev = f
    simulate(fr, L / n, loop)
    for i, f in enumerate(fr):
        t = L * i / n; held = name.endswith("_cane") and name != "draw_cane" or name in ("candy", "sweep", "plunge", "hook") or name == "draw_cane" and t >= 1.85
        for b in f.W | dict.fromkeys(O):         # o que nao aparece nesta animacao fica com escala 0 (as duas bengalas, as bolas e as particulas)
            if b.startswith("p_"): f.scl[b] = V(0, 0, 0)
        f.scl["arma_mao"] = V(1, 1, 1) * held
        if held: f.scl["arma"] = V(0, 0, 0)
        if name != "candy": f.scl["bola_doce"] = V(0, 0, 0)
        if name != "throw": f.scl["bola_mao"] = V(0, 0, 0)
        if name in ("idle", "idle_cane", "aura", "bafo"): particles(name, f, t, L)
    # volta inteira do corpo (varrida): depois de "wrap" o giro volta a ser 0 sem desenrolar
    return fr, L, loop, wrap

def cat(p0, p1, p2, p3, u): return .5 * (2 * p1 + (p2 - p0) * u + (2 * p0 - 5 * p1 + 4 * p2 - p3) * u * u + (3 * p1 - p0 - 3 * p2 + p3) * u ** 3)
def curve(ks, V_, n):           # a curva do jogo (catmullrom por numero de chave)
    out = np.empty((n, 3)); m = len(ks)
    for j in range(m - 1):
        a, b = ks[j], ks[j + 1]; u = (np.arange(a, b + 1) - a)[:, None] / (b - a); out[a:b + 1] = cat(V_[ks[max(0, j - 1)]], V_[a], V_[b], V_[ks[min(m - 1, j + 2)]], u)
    return out
def reduce(V_, tol):            # poe chaves so onde a curva erra mais que "tol"
    n = len(V_); ks = [0, n - 1]
    if np.abs(V_ - V_[0]).max() < tol * .5: return [0]
    ks = sorted({0, n - 1} | set(range(0, n, max(6, n // 8))))
    while True:
        e = np.abs(curve(ks, V_, n) - V_).max(1); bad = []
        for a, b in zip(ks, ks[1:]):
            if b - a > 1 and e[a:b + 1].max() > tol: i = a + int(e[a:b + 1].argmax()); bad.append(min(b - 1, max(a + 1, i)))
        if not bad: return ks
        ks = sorted(set(ks) | set(bad))
HANGERS = {h[0] for h in HANG}
def build(name):
    fr, L, loop, wrap = sample(name); U = lambda: str(uuid.uuid4()); an = {}; n = len(fr); cnt = 0
    def put(b, ch, ks): an.setdefault(GID[b], {"name": b, "type": "bone", "rotation_global": False, "quaternion_interpolation": False, "keyframes": []})["keyframes"].extend(
        {"channel": ch, "data_points": [dict(zip("xyz", (str(round(float(x), 2) + 0.0) if ch != "scale" else str(round(float(x), 3)) for x in v)))], "uuid": U(), "time": round(t, 4), "color": -1, "interpolation": ip} for t, v, ip in ks)
    for ch, get in (("rotation", lambda f: f.rot), ("position", lambda f: f.pos), ("scale", lambda f: f.scl)):
        for b in sorted({b for f in fr for b in get(f)}):
            zero = V(1, 1, 1) if ch == "scale" else V(0, 0, 0); A = np.array([get(f).get(b, zero) for f in fr])
            if np.abs(A - zero).max() < (.004 if ch == "scale" else .03): continue
            if loop: A = A + (A[0] - A[-1])[None] * np.linspace(0, 1, n)[:, None] ** 3    # emenda do pendulo
            p_ = b.startswith("p_"); tol = {"rotation": 1.6 if b in HANGERS else .5, "position": .3 if p_ else .07, "scale": .06 if p_ else .012}[ch]
            cuts = [i + 1 for i in range(n - 1) if np.abs(A[i + 1] - A[i]).max() > {"rotation": 70, "position": 12, "scale": .5}[ch]] if (p_ or ch == "scale" or b == "arma") else []; out = []
            if wrap and b == "bone" and ch == "rotation": cuts = [round(wrap / L * (n - 1))]; A[cuts[0]:] -= 360 * np.round(A[cuts[0]:] / 360)
            for a, z in zip([0] + cuts, cuts + [n]):
                seg = A[a:z]; ks = reduce(seg, tol) if len(seg) > 1 else [0]
                if cuts and len(seg) > 1 and ks == [0]: ks = [0, len(seg) - 1]
                out += [((a + k) * L / (n - 1) - (0 if a + k != z - 1 or z == n else -(L / (n - 1) - .002)), seg[k], "linear" if cuts and (k in (0, len(seg) - 1) or p_) else "catmullrom") for k in ks]
            put(b, ch, out); cnt += len(out)
    print(f"{name:14s} {L:4.1f} s  {len(an):3d} ossos {cnt:5d} chaves")
    return {"uuid": U(), "name": "animation.krampus." + name, "loop": "loop" if loop else "hold" if name in ("death", "leave") else "once", "override": False, "length": L, "snapping": 20, "selected": False, "anim_time_update": "", "blend_weight": "", "start_delay": "", "loop_delay": "", "animators": an}

def check():                    # mao cravada nao escorrega e o andar fecha
    for name in ("walk", "idle", "slam"):
        fr, L, loop, _ = sample(name); fn, _, _, cyc = ANIMS[name]; worst = 0
        for i, f in enumerate(fr):
            t = i / (len(fr) - 1); p = fn((i % (len(fr) - 1)) / (len(fr) - 1) if cyc else t * L); w = p.get("R")
            if w is not None and w[1] <= 4.5: worst = max(worst, np.linalg.norm(f.at("hand", O["hand"]) - V(*w)))
        print(name, "erro da mao no chao: %.2f px" % worst); assert worst < 1.2, name

if __name__ == "__main__":
    args = [a for a in sys.argv[1:]]; redo = set(ANIMS) if "todas" in args else set(args); assert redo <= set(ANIMS), redo - set(ANIMS)
    check(); old = {a["name"].split(".")[-1]: a for a in M["animations"]}
    new = [n for n in ANIMS if n in redo or n not in old]; made = {n: build(n) for n in new}
    M["animations"] = [made.get(n) or old[n] for n in ANIMS] + [a for n, a in old.items() if n not in ANIMS]
    for e in M["elements"]: e["visibility"] = True      # escondidos no Blockbench nao apareciam nem nas animacoes
    json.dump(M, open(FILE, "w"), ensure_ascii=False, separators=(",", ":")); print("refeitas:", ", ".join(new) or "nenhuma", "|", os.path.getsize(FILE) // 1024, "KB")
