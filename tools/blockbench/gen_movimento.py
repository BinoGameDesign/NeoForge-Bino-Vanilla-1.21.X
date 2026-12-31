# Gera as animacoes do Movement+ (o jogo le depois do importar_animacoes.py):
#   movimento.bbmodel  corpo inteiro: locomocao (movement:player) e acoes dos bracos (nomes em ACTS)
#   maos.bbmodel       mao com item em primeira pessoa (movement:hands)
#   python3 gen_movimento.py            -> todas        python3 gen_movimento.py andar correr -> so essas
# CUIDADO: refaz por cima. Depois de mexer numa animacao no Blockbench, nao rode este script para ela.
#
# O boneco dobra: right/left_forearm (cotovelo), right/left_shin (joelho) e waist (cintura) so giram no eixo X.
# As poses dizem ONDE ficam o quadril, as solas e as maos; as contas (cinematica inversa) acham juntas e ossos.
#  - pe de apoio parado no chao; o ciclo de passada anda a distancia certa (STRIDE, a mesma de Locomotion.java)
#  - o tronco inclina pelo quadril e enrola pela cintura; cabeca e bracos vao junto
# Eixos do Blockbench: Y para cima, boneco olhando para -Z, direita dele = +X. "frente" aqui = -Z.
import copy, json, math, os, sys, uuid
import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
FILE, HANDS = os.path.join(HERE, 'movimento.bbmodel'), os.path.join(HERE, 'maos.bbmodel')
PX = 0.9375 / 16                      # um pixel do modelo em blocos
STRIDE = {'andar': (2.0, .44), 'andar_tras': (2.0, .44), 'andar_lado_d': (2.0, .44), 'andar_lado_e': (2.0, .44), 'correr': (2.75, .32), 'andar_agachado': (1.15, .58)}
SHOULDER = {'r': np.array([5., 22, 0]), 'l': np.array([-5., 22, 0])}
LEG = {'r': np.array([1.9, 12, 0]), 'l': np.array([-1.9, 12, 0])}
NECK, HIP = np.array([0, 24., 0]), np.array([0, 12., 0])
UPPER, FORE = 4., 5.5                 # ombro-cotovelo, cotovelo-palma
R2D, D2R = 180 / math.pi, math.pi / 180

def rot(x, y=0, z=0, roll=0):
    cx, sx, cy, sy, cz, sz = [f(a * D2R) for a in (x, y, z) for f in (math.cos, math.sin)]
    m = (np.array([[cz, -sz, 0], [sz, cz, 0], [0, 0, 1]]) @ np.array([[cy, 0, sy], [0, 1, 0], [-sy, 0, cy]])
         @ np.array([[1, 0, 0], [0, cx, -sx], [0, sx, cx]]))
    return m @ rot(0, roll) if roll else m

def euler(m):
    y = math.asin(max(-1, min(1, -m[2, 0]))) * R2D
    return np.array([math.atan2(m[2, 1], m[2, 2]) * R2D, y, math.atan2(m[1, 0], m[0, 0]) * R2D])

def near(e, ref):                     # a mesma rotacao, escrita com os angulos mais perto da chave anterior
    c = [np.array(q) - 360 * np.round((np.array(q) - ref) / 360) for q in (e, (e[0] + 180, 180 - e[1], e[2] + 180))]
    return min(c, key=lambda q: np.abs(q - ref).sum())

def unit(v): return v / max(1e-9, np.linalg.norm(v))

warn = []
def arm_ik(S, T, pole):               # ombro S, palma T, cotovelo para o lado do pole -> matriz do braco e dobra
    v = T - S; d = np.linalg.norm(v)
    if d > UPPER + FORE + .6: warn.append(round(d - UPPER - FORE, 1))
    d = min(max(d, 2.0), UPPER + FORE - .02); u = unit(v)
    e = unit(np.array(pole, float) - np.dot(pole, u) * u)
    ca = (UPPER**2 + d*d - FORE**2) / (2 * UPPER * d); up = ca * u + math.sqrt(max(0, 1 - ca * ca)) * e
    fore = unit(u * d - UPPER * up); f = fore - np.dot(fore, up) * up
    f = unit(f) if np.linalg.norm(f) > 1e-3 else -e
    Y, Z = -up, -f
    return np.column_stack([np.cross(Y, Z), Y, Z]), math.acos(max(-1, min(1, np.dot(up, fore)))) * R2D

def leg_ik(R, pos, hip, T, h, yaw):   # sola em T (x, z no mundo) com o canto mais baixo a h do chao
    y = h; ang = np.zeros(3); fl = 0
    for _ in range(14):
        t = R.T @ (np.array([T[0], y, T[1]]) - pos) - hip
        d = min(np.linalg.norm(t), 12.9); e = d if d < 11.4 else 11.98 - .58 * math.exp((11.4 - d) / .58); o = d - e; d = e;   # perna quase esticada: chega macio, o joelho nao estala
        t = unit(t)
        fl = math.acos(max(-1, min(1, d * d / 72 - 1)))
        q = rot(0, yaw).T @ t         # direcao no plano da ponta do pe
        ax = math.asin(max(-1, min(1, -q[2]))) + fl / 2
        bz = math.atan2(q[0], -q[1])
        M = rot(0, 0, bz * R2D) @ rot(ax * R2D)
        ang = euler(rot(0, yaw) @ M)
        S = R @ rot(*ang) @ rot(-fl * R2D)
        t = abs(S[1, 2])              # o pe e' a ponta da canela: canela pouco inclinada afunda um tiquinho em vez de dobrar o joelho todo
        y += .7 * (h + 2 * t * .5 + abs(S[1, 0]) - y)
    return ang, fl * R2D, np.array([0, -o, 0])

# root = giro do corpo todo (pelos pes), pos = quadril, chest = (inclina para a frente, torce, lado), head = no mundo,
# tum = giro pelo meio do corpo (mergulho). Bracos: (x, y, z, cotovelo[, roll]) em relacao ao tronco, ou
# ('i', x, y, z[, pole]) palma naquele ponto ('w' = no mundo, com root e pos). d = para onde
# o item aponta (direita, cima, frente). Pernas: ('s', x, frente, altura, ponta) sola | ('f', x, z, joelho, y) solta
def solve(p, prev=None):
    r = np.array(p.get('root', (0, 0, 0)), float); pos = np.array(p.get('pos', (0, 0, 0)), float)
    lean, tw, side = p.get('chest', (0, 0, 0)); hd = p.get('head', (0, 0, 0)); w = lean * p.get('curl', .5)
    R, C = rot(*r), rot(-lean, tw, side)
    out = {'root': dict(rotation=r, position=pos)}
    if 'tum' in p: out['tumble'] = dict(rotation=np.array(p['tum'], float))
    neck = HIP + C @ np.array([0, 6., 0]) + C @ rot(w) @ np.array([0, 6., 0])
    out['body'] = dict(rotation=np.array([-lean, tw, side], float), position=neck - NECK)
    out['waist'] = dict(rotation=np.array([w, 0, 0], float))
    out['head'] = dict(rotation=np.array(hd, float) - r, position=neck - NECK)
    ref = lambda b: prev[b]['rotation'] if prev and b in prev else np.zeros(3)
    for s, b, f in (('r', 'right_arm', 'right_forearm'), ('l', 'left_arm', 'left_forearm')):
        a = p.get(s + 'a')
        if a is None: continue
        S = neck + C @ (SHOULDER[s] - NECK)
        if a[0] in ('i', 'w'):
            pole = a[4] if len(a) > 4 else ((.6, -1, .3) if s == 'r' else (-.6, -1, .3))
            if s == 'r' and 'd' in p:  # o item aponta para onde 'd' manda: o cotovelo entra no plano dele, sem trocar de lado no meio do gesto
                u = unit(np.array(a[1:4]) - S); D = unit(np.array(p['d'], float) * (1, 1, -1)); e = D - np.dot(D, u) * u; n = np.linalg.norm(e)
                pole = unit(np.array(prev['_pole'] if prev and '_pole' in prev else pole, float)); pole = -e * (1 if np.dot(-e, pole) >= 0 else -1) + .3 * (1 - min(1, n)) * pole; out['_pole'] = pole
            to = np.array(a[1:4], float); M, el = arm_ik(S, to if a[0] == 'i' else R.T @ (to - pos), pole)
        else: M, el = C @ rot(a[0], a[1], a[2], a[4] if len(a) > 4 else 0), a[3]
        out[b] = dict(rotation=near(euler(M), ref(b)), position=S - SHOULDER[s])
        out[f] = dict(rotation=np.array([el, 0, 0], float))
        out['_i' + s] = ('i', *(S + M @ np.array([0, -UPPER, 0]) + M @ rot(el) @ np.array([0, -FORE, 0])), tuple(M @ np.array([0, -UPPER, 0]) + .01 * (M @ np.array([0, 0, 1]))))
        if s == 'r' and 'd' in p:
            d = (M @ rot(el)).T @ (np.array(p['d'], float) * (1, 1, -1)); g = math.atan2(d[1], -d[2]) * R2D; g0 = prev['item']['rotation'][0] if prev and 'item' in prev else 0
            p = {**p, 'item': g - 360 * round((g - g0) / 360)}
        out['_blade_' + s] = M @ rot(el) @ rot(p.get('item', 0)) @ np.array([0, 0, -1.])
        out['_' + s] = pos + R @ (S + M @ np.array([0, -UPPER, 0]) + M @ rot(el) @ np.array([0, -FORE, 0]))
    if 'item' in p: out['item'] = dict(rotation=np.array([p['item'], 0, 0], float))
    for s, b, f in (('r', 'right_leg', 'right_shin'), ('l', 'left_leg', 'left_shin')):
        k = p.get(s + 'l')
        if k is None: continue
        if k[0] == 'f': ang, fl, o = np.array([k[1] - r[0], k[4] if len(k) > 4 else 0, k[2]], float), k[3], np.zeros(3)
        else: ang, fl, o = leg_ik(R, pos, LEG[s], (k[1], -k[2]), k[3], k[4])
        out[b] = dict(rotation=near(ang, np.zeros(3)), position=o); out[f] = dict(rotation=np.array([-fl, 0, 0], float))
        K = LEG[s] + o + rot(*ang) @ np.array([0, -6., 0]); L = rot(*ang) @ rot(-fl)
        out['_knee'] = min(out.get('_knee', 99), (pos + R @ K)[1]); sole = [pos + R @ (K + L @ np.array([x, -6, z])) for x in (-2, 2) for z in (-2, 2)]
        out['_low'] = min(out.get('_low', 99), min(v[1] for v in sole)); out['_f' + s] = pos + R @ (K + L @ np.array([0, -6., 0]))
    return out

# ================================================================ ciclos (fase 0 = pe direito toca o chao)
def cos(ph, at=0., n=1): return math.cos(2 * math.pi * n * (ph - at))
def sin(ph, at=0., n=1): return math.sin(2 * math.pi * n * (ph - at))
def curve(ph, pts):                    # curva suave passando por (fase, valor); fecha em 1
    ph %= 1; ts = [a[0] for a in pts]; vs = [a[1] for a in pts]; n = len(pts)
    T = lambda i: ts[i % n] + i // n; V = lambda i: vs[i % n]
    i = next((k for k in range(n - 1, -1, -1) if ph >= ts[k]), -1)
    t0, t1 = T(i), T(i + 1); u = (ph - t0) / (t1 - t0); g = t1 - t0
    def m(k):
        a, b = (V(k) - V(k-1)) / (T(k) - T(k-1)), (V(k+1) - V(k)) / (T(k+1) - T(k)); return (a + b) / 2 if a * b > 0 else 0
    return (2*u**3 - 3*u*u + 1) * V(i) + (u**3 - 2*u*u + u) * g * m(i) + (3*u*u - 2*u**3) * V(i+1) + (u**3 - u*u) * g * m(i+1)

def foot(ph, duty, a, b, swing):       # apoio: a sola anda de a ate b na velocidade do chao; depois o balanco (fase, frente, altura)
    ph %= 1
    if ph <= duty: return a + (b - a) * ph / duty, 0.
    p = [(duty, b, 0)] + swing + [(1, a, 0)]; v = (b - a) / duty
    i = next(k for k in range(len(p) - 1) if ph <= p[k+1][0]); t0, t1 = p[i][0], p[i+1][0]; g = t1 - t0; u = (ph - t0) / g
    def m(k, c):
        if k in (0, len(p) - 1): return v if c == 1 else 0
        d0, d1 = (p[k][c] - p[k-1][c]) / (p[k][0] - p[k-1][0]), (p[k+1][c] - p[k][c]) / (p[k+1][0] - p[k][0]); return (d0 + d1) / 2
    z, h = [(2*u**3 - 3*u*u + 1) * p[i][c] + (u**3 - 2*u*u + u) * g * m(i, c) + (3*u*u - 2*u**3) * p[i+1][c] + (u**3 - u*u) * g * m(i+1, c) for c in (1, 2)]
    return z, max(0, h)

def step(ph, duty, a, b, sw, x, yaw): z, h = foot(ph, duty, a, b, sw); return ('s', x, z, h, yaw)

def andar(ph):
    sw = [(.51, -9.2, 1.0), (.60, -7.4, 1.9), (.72, -.6, 1.2), (.86, 6.3, .7), (.94, 8.2, .8)]
    c = cos(ph); a = cos(ph, .03)
    return dict(root=(0, 7 * c, 1.4 * cos(ph, .22)), pos=(.7 * cos(ph, .22), -.42 - .55 * cos(ph, .02, 2), .2),
                chest=(4 + 1.3 * cos(ph, .1, 2), -14 * cos(ph, .02), -2.6 * cos(ph, .24)), head=(1.2 * cos(ph, .15, 2), -1.5 * c, .6 * cos(ph, .3)),
                ra=(3 - 25 * a, 5, 6 + cos(ph, .3, 2), 21 - 13 * cos(ph, .09), 12), la=(3 + 25 * a, -5, -6 - cos(ph, .3, 2), 21 + 13 * cos(ph, .09), -12),
                rl=step(ph, .44, 7.4, -7.4, sw, 1.7, -5), ll=step(ph + .5, .44, 7.4, -7.4, sw, -1.7, 5))

def correr(ph):
    sw = [(.39, -11.4, 2.4), (.50, -9.0, 5.0), (.63, -.4, 4.0), (.78, 8.0, 3.2), (.90, 9.8, 1.6)]
    c = cos(ph); a = cos(ph, .02)
    return dict(root=(-7 - 1.2 * cos(ph, .1, 2), 10 * c, 1.6 * cos(ph, .16)), pos=(.5 * cos(ph, .16), -.75 - .65 * cos(ph, .13, 2), 1.4),
                chest=(13 + 2.6 * cos(ph, .19, 2), -24 * cos(ph, .02), -3 * cos(ph, .2)), head=(1.8 * cos(ph, .24, 2) - 1, -2 * c, .8 * cos(ph, .25)),
                ra=(4 - 47 * a, 10 - 6 * a, 8, 90 - 16 * cos(ph, .07), 18), la=(4 + 47 * a, -10 - 6 * a, -8, 90 + 16 * cos(ph, .07), -18),
                rl=step(ph, .32, 6.2, -8.8, sw, 1.5, -2), ll=step(ph + .5, .32, 6.2, -8.8, sw, -1.5, 2))

def andar_tras(ph):
    sw = [(.52, 7.6, 1.0), (.64, 3.6, 1.7), (.78, -3.8, 1.4), (.92, -8.2, .7)]
    c = cos(ph)
    return dict(root=(1.5, -6 * c, 1.4 * cos(ph, .22)), pos=(.7 * cos(ph, .22), -.6 - .5 * cos(ph, .02, 2), -.2), chest=(7, 11 * c, -2.2 * cos(ph, .24)), head=(1, 0, 0),
                ra=(6 + 15 * c, 4, 11 + 1.5 * cos(ph, .2, 2), 34 + 7 * c, 15), la=(6 - 15 * c, -4, -11 - 1.5 * cos(ph, .2, 2), 34 - 7 * c, -15),
                rl=step(ph, .44, -7.0, 7.0, sw, 1.9, -7), ll=step(ph + .5, .44, -7.0, 7.0, sw, -1.9, 7))

def andar_lado(d):                     # mesma fase do andar: misturados viram a diagonal
    def f(ph):
        sw = [(.56, -1, 1.8), (.74, 0, 2.8), (.9, 1, 1.4)]
        def x(q, a, b, fz):
            v, h = foot(q, .44, a, b, [(.55, b * 1.12, 1.6), (.74, (a + b) / 2, 2.9), (.92, a * 1.1, 1.2)]); return v * d, fz * sin(q, .47), h
        rx, rz, rh = x(ph, 7.2, -4.2, 2.0) if d > 0 else x(ph, 4.2, -7.2, 2.0)
        lx, lz, lh = x(ph + .5, 4.2, -7.2, -2.0) if d > 0 else x(ph + .5, 7.2, -4.2, -2.0)
        return dict(root=(0, 5 * d * cos(ph), -2.5 * d), pos=(0, -.25 - .3 * cos(ph, .02, 2), 0), chest=(5, -9 * d * cos(ph), 3.4 * d), head=(0, 0, 0),
                    ra=(5 + 9 * cos(ph, .5), 4, 12 + 5 * cos(ph, .1), 32, 12), la=(5 - 9 * cos(ph, .5), -4, -12 + 5 * cos(ph, .1), 32, -12),
                    rl=('s', rx, rz, rh, -4), ll=('s', lx, lz, lh, 4))
    return f

def andar_agachado(ph):
    sw = [(.66, -6.6, 1.2), (.78, -1.0, 1.5), (.92, 6.2, .8)]
    c = cos(ph)
    return dict(root=(0, 8 * c, 2 * cos(ph, .29)), pos=(1.0 * cos(ph, .29), -3.7 - .3 * cos(ph, .04, 2), 2.6), chest=(34 + 1.8 * cos(ph, .1, 2), -14 * c, -3 * cos(ph, .3)), head=(-2, 0, 0),
                ra=(26 - 15 * cos(ph, .05), 8, 13, 52 - 8 * cos(ph, .1), 20), la=(26 + 15 * cos(ph, .05), -8, -13, 52 + 8 * cos(ph, .1), -20),
                rl=step(ph, .58, 5.7, -5.7, sw, 2.4, -9), ll=step(ph + .5, .58, 5.7, -5.7, sw, -2.4, 9))

def sway(ph, k=2.4): return math.tanh(k * sin(ph)) / math.tanh(k)
def parado(ph):                        # peso numa perna, a outra solta o joelho; troca devagar e os pes nao saem do lugar
    s, l = sway(ph), sway(ph - .04)
    return dict(root=(0, 2.5 * s, 2.2 * s), pos=(1.1 * s, .3 - .08 * cos(ph, 0, 2), .1), chest=(3, -4 * s, -4.6 * s), head=(cos(ph, .1, 3), 4 * sin(ph, -.1), 1.2 * l),
                ra=(1 + 2.5 * l, 6, 5 + 2.2 * l, 13 + 2 * sin(ph, .1, 2), 16), la=(1 - 2.5 * l, -6, -5 + 2.2 * l, 13 - 2 * sin(ph, .1, 2), -16),
                rl=('s', 2.6, -.7, 0, -11), ll=('s', -2.6, .9, 0, 13))

def agachado(ph):
    b, l = sin(ph), sin(ph, .08)
    return dict(root=(0, -10, 0), pos=(.4 * b, -4.4 + .22 * cos(ph, 0, 2), 2.6), chest=(33 + 1.6 * b, 8 + 3 * l, -1.5 * b), head=(-1, 4 * l, 0),
                ra=(12 + 3 * l, 2, 14, 48 + 4 * b, 10), la=(34 - 3 * l, -14, -9, 66 - 4 * b, -30), rl=('s', 3.4, -4.2, 0, -18), ll=('s', -2.7, 4.6, 0, 10))

def girar(ph):
    hr, hl = max(0, sin(ph)), max(0, -sin(ph)); c = cos(ph, .25)
    return dict(root=(0, 0, -1.8 * c), pos=(-.7 * c, -.1 - .1 * cos(ph, 0, 2), 0), chest=(4, 6 * cos(ph), 2.2 * c), head=(0, 0, 0),
                ra=(3 + 7 * c, 5, 9, 24, 14), la=(3 - 7 * c, -5, -9, 24, -14), rl=('s', 2.6, .6 * hr, 2.2 * hr, -10), ll=('s', -2.6, .6 * hl, 2.2 * hl, 10))

def queda(ph):
    s, c = sin(ph), cos(ph)
    return dict(root=(-4, 2 * s, 3 * s), chest=(13 + 3 * c, 7 * c, -4 * s), head=(-8 + 3 * c, 3 * s, 2 * s),
                ra=(20 + 18 * c, 10, 84 + 15 * s, 34 + 14 * c, 40), la=(20 - 18 * c, -10, -84 + 15 * s, 34 - 14 * c, -40),
                rl=('f', 24 + 26 * s, 6, 46 + 22 * c, -6), ll=('f', 24 - 26 * s, -6, 46 - 22 * c, 6))

def queda_longa(ph):
    s, c = sin(ph), cos(ph)
    return dict(root=(-14 + 3 * cos(ph, 0, 2), 6 * s, 8 * c), chest=(18 + 6 * s, 12 * c, -8 * s), head=(-10 + 7 * s, 8 * c, 6 * s),
                ra=(105 + 66 * c, 0, 38 + 34 * s, 42 + 30 * s, 25), la=(105 - 66 * c, 0, -38 + 34 * s, 42 - 30 * s, -25),
                rl=('f', 26 + 46 * s, 8, 58 + 34 * c, -8), ll=('f', 26 - 46 * s, -8, 58 - 34 * c, 8))

def boiar(ph):                         # bracos varrem a agua; pernas em batedeira
    s, c = sin(ph), cos(ph)
    return dict(root=(-4, 0, 1.5 * s), pos=(0, .7 * cos(ph, .1, 2), 0), chest=(9 + 2.5 * cos(ph, .1, 2), 5 * s, -2 * s), head=(-1, 0, 0),
                ra=(34 + 8 * cos(ph, 0, 2), 24 * cos(ph, .1), 46 + 13 * s, 42 + 14 * cos(ph, .2), 55), la=(34 + 8 * cos(ph, 0, 2), 24 * cos(ph, .1), -46 + 13 * s, 42 - 14 * cos(ph, .2), -55),
                rl=('f', 34 + 20 * s, 12 + 9 * c, 58 + 26 * cos(ph, .1), -12), ll=('f', 34 - 20 * s, -12 + 9 * c, 58 - 26 * cos(ph, .1), 12))

def nadar(ph):                         # nado de peito (o jogo ja deita o corpo): puxa, recolhe junto do peito, chuta e desliza
    x = curve(ph, [(0, 172), (.12, 172), (.40, 150), (.56, 62), (.68, 95), (.84, 172)]); z = curve(ph, [(0, 5), (.12, 12), (.36, 78), (.52, 40), (.66, 6), (.84, 5)])
    e = curve(ph, [(0, 4), (.14, 8), (.38, 48), (.56, 128), (.70, 95), (.84, 6)]); k = curve(ph, [(0, 0), (.42, .05), (.66, 1), (.78, .45), (.88, 0)])
    o = curve(ph, [(0, 2), (.42, 3), (.66, 24), (.78, 30), (.90, 3)]); ch = curve(ph, [(0, 4), (.2, -3), (.48, -18), (.74, 6), (.88, 9)])
    return dict(chest=(ch, 0, 0), head=(-ch * .5, 0, 0), ra=(x, 0, -z, e, 20), la=(x, 0, z, e, -20), rl=('f', 52 * k - 3, o, 118 * k + 4, -18 * k), ll=('f', 52 * k - 3, -o, 118 * k + 4, 18 * k))

def nadar_superficie(ph):              # crawl: braco sai dobrado da agua, corpo rola, pernas batem
    def x(q): return curve(q, [(0, 176), (.18, 160), (.40, 80), (.55, 8), (.66, -38), (.80, 60), (.92, 150)])
    def e(q): return curve(q, [(0, 6), (.2, 34), (.40, 62), (.55, 18), (.68, 60), (.80, 98), (.93, 30)])
    def z(q): return curve(q, [(0, 2), (.4, -8), (.6, 6), (.78, 46), (.93, 14)])
    k = sin(ph, 0, 3); r = sin(ph, .12)
    return dict(chest=(-6, 16 * r, 2 * r), head=(6, -10 * max(0, r), 0), ra=(x(ph), 0, z(ph), e(ph), 15), la=(x(ph + .5), 0, -z(ph + .5), e(ph + .5), -15),
                rl=('f', 2 + 17 * k, 2, 12 - 9 * sin(ph, .05, 3), 0), ll=('f', 2 - 17 * k, -2, 12 + 9 * sin(ph, .05, 3), 0))

def rastejar(ph):                      # (corpo deitado pelo jogo) cotovelo e joelho opostos
    c, s = cos(ph), sin(ph)
    return dict(chest=(-10, 9 * s, 7 * c), head=(6, -6 * s, 0), ra=(132 + 26 * c, 0, 26 - 8 * s, 74 - 26 * c, 30), la=(132 - 26 * c, 0, -26 - 8 * s, 74 + 26 * c, -30),
                rl=('f', 14 - 20 * c, 20 - 8 * c, 44 - 34 * c, -34), ll=('f', 14 + 20 * c, -20 - 8 * c, 44 + 34 * c, 34))

def escada(ph):                        # uma mao puxa, a perna do outro lado empurra; joelhos dobram para fora
    def hand(q): return curve(q, [(0, 31.0), (.5, 23.4), (.62, 24.6), (.80, 29.8), (.92, 31.6)]), curve(q, [(0, 6.0), (.5, 6.0), (.68, 3.9), (.88, 5.0)])
    def sole(q): return curve(q, [(0, 5.4), (.5, .2), (.62, .8), (.82, 5.0), (.93, 6.0)]), curve(q, [(0, 4.2), (.5, 4.2), (.70, 1.6), (.9, 3.6)])
    c = cos(ph); (ry, rz), (ly, lz), (rh, rf), (lh, lf) = hand(ph), hand(ph + .5), sole(ph + .5), sole(ph)
    return dict(root=(0, 0, 2.6 * c), pos=(-.6 * c, .35 * cos(ph, .1, 2), 1.2), chest=(6, -9 * c, -6 * c), head=(12, 4 * c, 0),
                ra=('i', 3.6, ry, -rz, (1, -.6, .4)), la=('i', -3.6, ly, -lz, (-1, -.6, .4)), rl=('s', 2.8, rf, rh, -24), ll=('s', -2.8, lf, lh, 24))

def flutuar(ph):
    s, c = sin(ph), cos(ph)
    return dict(root=(-2, 0, 1.4 * s), pos=(0, .8 * c, 0), chest=(5 - 2 * c, 3 * s, -1.4 * s), head=(1, 0, 0), ra=(-6 + 5 * cos(ph, .12), 0, 22 + 5 * cos(ph, .1), 24 + 5 * c, 20), la=(-6 + 5 * cos(ph, .16), 0, -22 - 5 * cos(ph, .1), 24 + 5 * c, -20),
                rl=('f', 4 + 4 * cos(ph, .2), 3, 16 + 4 * cos(ph, .3), -5), ll=('f', 34 + 4 * cos(ph, .3), -3, 68 + 5 * cos(ph, .2), 5))
def voar(ph):                          # criativo em movimento: braco da frente esticado
    s, c = sin(ph), cos(ph)
    return dict(root=(-10, 0, 2 * s), pos=(0, .5 * c, 2), chest=(8, 10, 0), head=(4, 0, 0), ra=(152 + 3 * c, 0, 4, 8, 0), la=(-24 + 3 * s, 0, -16, 26, -20), rl=('f', -20 + 4 * s, 3, 10 + 4 * c, 0), ll=('f', -4 - 4 * s, -3, 40 - 4 * c, 0))
def elytra(ph):
    s, c = sin(ph), cos(ph)
    return dict(chest=(-8 + 1.5 * c, 0, 0), head=(4, 0, 0), ra=(-12 + 4 * s, 0, 64 + 4 * c, 16 + 4 * s, 60), la=(-12 + 4 * s, 0, -64 - 4 * c, 16 + 4 * s, -60), rl=('f', -7 + 4 * s, 5, 14 + 5 * c, 0), ll=('f', -7 - 4 * s, -5, 14 - 5 * c, 0))
def elytra_rapido(ph):                 # flecha: bracos colados, corpo reto
    s, c = sin(ph, 0, 2), cos(ph, 0, 2)
    return dict(chest=(-4, 2 * s, 0), head=(6, 0, 0), ra=(-20 + 1.5 * s, 0, 11 + c, 6, 0), la=(-20 - 1.5 * s, 0, -11 + c, 6, 0), rl=('f', -3 + 1.5 * s, 1.5, 4, 0), ll=('f', -3 - 1.5 * s, -1.5, 4, 0))
def correnteza(ph):                    # tridente com Correnteza: corpo reto girando
    return dict(chest=(-5, 0, 0), ra=(176, 0, 4, 4, 0), la=(174, 0, 4, 14, 0), rl=('f', -4 + 3 * sin(ph), 2, 6, 0), ll=('f', -4 - 3 * sin(ph), -2, 6, 0))
def mergulho(ph):                      # de cabeca, bracos esticados na frente
    s = sin(ph)
    return dict(tum=(-148, 0, 3 * s), pos=(0, 2, 0), chest=(-6, 0, 0), head=(12, 0, 0), ra=(172, 0, -8, 4, 0), la=(172, 0, 8, 4, 0), rl=('f', -5 + 3 * s, 2, 8, 0), ll=('f', -5 - 3 * s, -2, 8, 0))
def bomba(ph):                         # agachado no ar: abraca os joelhos
    s = sin(ph)
    return dict(tum=(8 * s, 0, 5 * s), pos=(0, 2, 0), chest=(40, 0, 0), head=(-26, 0, 0), ra=(34, 24, 4, 74, 40), la=(34, -24, -4, 74, -40), rl=('f', 112 + 3 * s, 5, 128, 0), ll=('f', 112 - 3 * s, -5, 128, 0))
def sentado(ph):
    b = sin(ph)
    return dict(chest=(2 + 1.5 * b, 2 * b, 0), head=(0, 3 * sin(ph, .1), 0), ra=(20 + b, 10, 4, 38, 30), la=(20 - b, -10, -4, 38, -30), rl=('f', 84, 9, 74, -9), ll=('f', 84, -9, 74, 9))
def montado(ph):
    b = sin(ph)
    return dict(chest=(4 + 1.5 * b, 0, 0), head=(-1, 0, 0), ra=(26 + 1.5 * b, 12, 3, 58, 22), la=(26 + 1.5 * b, -12, -3, 58, -22), rl=('f', 66, 30, 72, -16), ll=('f', 66, -30, 72, 16))
def montado_galope(ph):                # levanta da sela e absorve o galope
    s, c = sin(ph), cos(ph)
    return dict(pos=(0, 1.0 + .9 * c, 0), chest=(27 + 5 * s, 0, 0), head=(-4 - 4 * s, 0, 0), ra=(30 + 9 * s, 14, 4, 50 - 12 * s, 24), la=(30 + 9 * s, -14, -4, 50 - 12 * s, -24), rl=('f', 62 - 5 * c, 27, 84 - 7 * c, -14), ll=('f', 62 - 5 * c, -27, 84 - 7 * c, 14))
def remar(ph):                         # cada braco segue o remo do seu lado (fase 0 = remo entra na agua la na frente)
    f, h = cos(ph), sin(ph)
    return dict(chest=(12 + 15 * f, 0, 0), head=(-5 - 6 * f, 0, 0), ra=('i', 6.0, 18.4 + 1.6 * h, -5.6 - 3.0 * f, (1, -.5, .8)), la=('i', -6.0, 18.4 + 1.6 * h, -5.6 - 3.0 * f, (-1, -.5, .8)),
                rl=('f', 80, 8, 42 + 6 * f, -5), ll=('f', 80, -8, 42 + 6 * f, 5))
def dancar(ph):                        # perto da jukebox: dois passos por volta
    s, c = sin(ph), cos(ph); b = abs(s)
    return dict(root=(0, 10 * s, 3 * s), pos=(1.4 * s, -.5 - .5 * cos(ph, 0, 2), .3), chest=(6 + 4 * cos(ph, .1, 2), -20 * s, -9 * s), head=(4 * cos(ph, .15, 2), 6 * s, 7 * s),
                ra=(48 + 26 * s, 10, 16, 96 - 14 * cos(ph, 0, 2), 24), la=(48 - 26 * s, -10, -16, 96 - 14 * cos(ph, 0, 2), -24),
                rl=('s', 3.0, .4, 2.2 * max(0, -s), -14), ll=('s', -3.0, .4, 2.2 * max(0, s), 14))
def equilibrio(ph):                    # em cima de cerca ou muro
    s, c = sin(ph), cos(ph)
    return dict(root=(0, 0, 3.5 * s), pos=(-.6 * s, -.5, 0), chest=(7 + 2 * c, 4 * s, -8 * s), head=(-2, 0, 4 * s), ra=(8 + 6 * c, 0, 80 + 13 * s, 16 + 8 * c, 60), la=(8 - 6 * c, 0, -80 + 13 * s, 16 - 8 * c, -60),
                rl=('s', .9, -2.6, 0, -4), ll=('s', -.9, 2.8, 0, 4))

LOOPS = {  # nome: (funcao, segundos, chaves)
    'parado': (parado, 6.4, 16), 'andar': (andar, 1.0, 20), 'correr': (correr, .7, 20), 'agachado': (agachado, 3.0, 8), 'andar_agachado': (andar_agachado, 1.2, 16), 'andar_tras': (andar_tras, 1.0, 16),
    'andar_lado_d': (andar_lado(1), 1.0, 16), 'andar_lado_e': (andar_lado(-1), 1.0, 16), 'girar': (girar, .8, 10), 'queda': (queda, .9, 8), 'queda_longa': (queda_longa, .6, 8), 'boiar': (boiar, 1.6, 10),
    'nadar': (nadar, 1.2, 20), 'nadar_superficie': (nadar_superficie, 1.2, 20), 'rastejar': (rastejar, 1.1, 12), 'escada': (escada, 1.0, 16), 'flutuar': (flutuar, 3.2, 8), 'voar': (voar, 1.4, 8),
    'elytra': (elytra, 2.2, 8), 'elytra_rapido': (elytra_rapido, .7, 8), 'correnteza': (correnteza, .5, 6), 'mergulho': (mergulho, .8, 6), 'bomba': (bomba, .9, 6), 'sentado': (sentado, 3.6, 8),
    'montado': (montado, 3.2, 8), 'montado_galope': (montado_galope, .6, 10), 'remar': (remar, .8, 12), 'dancar': (dancar, .96, 12), 'equilibrio': (equilibrio, 1.7, 10)}

# ================================================================ uma vez so, corpo inteiro (tempo, pose)
def T(rx=2.6, rf=-.7, lx=-2.6, lf=.9, rh=0, lh=0): return dict(rl=('s', rx, rf, rh, -11), ll=('s', lx, lf, lh, 13))
REST = dict(pos=(0, .25, .1), chest=(3, 0, 0), ra=(1, 6, 5, 13, 16), la=(1, -6, -5, 13, -16), head=(0, 0, 0), **T())
def P(**k): return {**REST, **k}
F = lambda a, b, knee, y=0: ('f', a, b, knee, y)
SHOTS = {
    # o jogo tira o jogador do chao no tempo 0: o agachar acontece subindo, sem atrasar o comando
    'pulo': [
        (0, P(pos=(0, -2.6, 1.2), chest=(24, 0, 0), head=(-3, 0, 0), ra=(-26, 0, 10, 26), la=(-26, 0, -10, 26))), (.05, P(pos=(0, -4.2, 2.0), chest=(36, 0, 0), head=(-6, 0, 0), ra=(-38, 0, 14, 38), la=(-38, 0, -14, 38))),
        (.12, dict(root=(-3, 0, 0), pos=(0, -.4, .6), chest=(9, 0, 0), head=(-3, 0, 0), ra=(66, 0, 12, 62, 10), la=(58, 0, -12, 66, -10), rl=F(4, 2, 16), ll=F(-4, -2, 12))),
        (.20, dict(root=(1, 0, 0), pos=(0, .6, 0), chest=(-7, 4, 0), head=(-4, 0, 0), ra=(140, 0, 8, 40, 10), la=(122, 0, -12, 52, -10), rl=F(-2, 2, 10), ll=F(-14, -2, 14))),
        (.33, dict(root=(-3, 0, 0), pos=(0, .6, 0), chest=(13, 6, 0), head=(-2, 0, 0), ra=(84, 0, 28, 62, 25), la=(60, 0, -36, 58, -30), rl=F(66, 5, 96), ll=F(14, -4, 66))),
        (.47, dict(root=(-3, 0, 0), chest=(11, 3, 0), head=(-6, 0, 0), ra=(46, 0, 46, 44, 35), la=(34, 0, -50, 42, -35), rl=F(40, 5, 56), ll=F(12, -5, 40))),
        (.60, dict(root=(-2, 0, 0), chest=(9, 0, 0), head=(-7, 0, 0), ra=(24, 0, 56, 34, 35), la=(18, 0, -58, 34, -35), rl=F(24, 5, 32), ll=F(8, -5, 24)))],
    'pulo_correndo': [                 # passada larga (esquerda na frente; o jogo espelha conforme o pe que empurrou)
        (0, dict(root=(-9, -7, 0), pos=(0, -1.6, 1.4), chest=(18, 14, 0), head=(0, 0, 0), ra=(34, 8, 8, 84, 15), la=(-40, -4, -10, 78, -15), rl=F(-34, 1, 14), ll=F(46, -2, 82))),
        (.07, dict(root=(-6, -8, 0), pos=(0, -.4, 1), chest=(8, 19, 0), head=(-1, 0, 0), ra=(70, 10, 8, 72, 15), la=(-58, -4, -14, 64, -15), rl=F(-46, 2, 18), ll=F(82, -2, 88))),
        (.20, dict(root=(-6, -9, 0), pos=(0, .6, .8), chest=(8, 21, 0), head=(-2, 0, 0), ra=(86, 10, 14, 54, 20), la=(-60, 0, -26, 50, -20), rl=F(-46, 3, 44), ll=F(76, -3, 46))),
        (.36, dict(root=(-8, -7, 0), pos=(0, .5, .8), chest=(14, 16, 0), head=(-4, 0, 0), ra=(66, 6, 26, 56, 25), la=(-40, 0, -40, 48, -25), rl=F(-30, 4, 72), ll=F(62, -3, 28))),
        (.60, dict(root=(-7, 2, 0), pos=(0, 0, .8), chest=(13, -4, 0), head=(-6, 0, 0), ra=(20, 0, 38, 58, 30), la=(16, 0, -42, 58, -30), rl=F(16, 3, 84), ll=F(36, -3, 18)))],
    'aterrissar': [
        (0, P(pos=(0, -1.8, .8), chest=(14, 0, 0), ra=(10, 0, 32, 30, 20), la=(10, 0, -32, 30, -20))), (.06, P(pos=(0, -3.6, 1.6), chest=(25, 0, 0), head=(2, 0, 0), ra=(-6, 0, 22, 36, 20), la=(-6, 0, -22, 36, -20))),
        (.15, P(pos=(0, -1.9, .9), chest=(14, 0, 0), ra=(12, 0, 13, 32, 16), la=(12, 0, -13, 32, -16))), (.27, P(pos=(0, -.1, .1), chest=(1, 0, 0), head=(-2, 0, 0), ra=(8, 4, 8, 20, 16), la=(8, -4, -8, 20, -16))), (.42, REST)],
    'aterrissar_medio': [              # agacha fundo, as duas maos quase no chao
        (0, P(pos=(0, -2.8, 1.2), chest=(22, 0, 0), head=(-4, 0, 0), ra=(24, 0, 44, 36, 20), la=(24, 0, -44, 36, -20), **T(3.2, -.5, -3.2, .8))),
        (.08, P(pos=(0, -6.4, 3.6), chest=(52, 0, 0), head=(4, 0, 0), ra=(38, 0, 26, 18, 20), la=(42, 0, -24, 18, -20), **T(3.4, -.6, -3.4, .9))),
        (.20, P(pos=(0, -5.7, 3.2), chest=(46, 2, 0), head=(-4, 0, 0), ra=(34, 0, 22, 24, 20), la=(38, 0, -20, 24, -20), **T(3.4, -.6, -3.4, .9))),
        (.40, P(pos=(0, -2.0, 1.0), chest=(18, 0, 0), head=(-2, 0, 0), ra=(16, 2, 12, 34, 16), la=(16, -2, -12, 34, -16), **T(3.0, -.6, -3.0, .9))), (.54, P(pos=(0, -.1, .1), chest=(1, 0, 0), ra=(4, 4, 8, 18, 16), la=(4, -4, -8, 18, -16))), (.68, REST)],
    # aterrissagem de heroi: joelho e punho esquerdos no chao, braco da arma para tras; levanta apoiado no joelho
    'aterrissar_pesado': [
        (0, P(pos=(0, -3.0, 1.2), chest=(26, 4, 0), head=(-6, 0, 0), ra=(-10, 0, 48, 30, 20), la=(40, 0, -40, 40, -20), **T(3.4, 4.0, -3.0, -4.0))),
        (.07, dict(root=(0, 8, 0), pos=(0, -6.7, 3.6), chest=(70, 14, 4), head=(8, 0, 0), ra=(-18, 0, 50, 24, 30), la=('w', -5.2, 1.8, -7.0, (-1, 0, .6)), rl=('s', 3.6, 5.2, 0, -12), ll=('s', -3.0, -7.4, 0, 6))),
        (.16, dict(root=(0, 8, 0), pos=(0, -6.4, 3.2), chest=(69, 13, 3), head=(4, 0, 0), ra=(-28, 0, 44, 18, 30), la=('w', -5.2, 1.8, -7.0, (-1, 0, .6)), rl=('s', 3.6, 5.2, 0, -12), ll=('s', -3.0, -7.4, 0, 6))),
        (.40, dict(root=(0, 8, 0), pos=(0, -6.5, 3.3), chest=(69, 12, 3), head=(-14, 0, 0), ra=(-20, 0, 38, 22, 30), la=('w', -5.2, 1.8, -7.0, (-1, 0, .6)), rl=('s', 3.6, 5.2, 0, -12), ll=('s', -3.0, -7.4, 0, 6))),
        (.62, dict(root=(0, 5, 0), pos=(0, -4.0, 2.0), chest=(36, 8, 1), head=(-5, 0, 0), ra=(16, 6, 14, 52, 25), la=(14, 0, -14, 40, -20), rl=('s', 3.4, 4.6, 0, -12), ll=('s', -2.9, -5.0, .4, 8))),
        (.84, P(pos=(0, -.4, .2), chest=(6, 0, 0), ra=(5, 4, 9, 22, 16), la=(5, -4, -9, 22, -16), **T(3.0, 1.0, -2.8, -.6, 0, .5))), (1.05, REST)],
    'freada': [                        # derrapa de lado, corpo para tras, pe da frente cravado; passa do ponto e assenta
        (0, dict(root=(5, 12, 0), pos=(0, -1.6, 0), chest=(10, -8, 0), head=(0, 0, 0), ra=(24, 0, 20, 62, 20), la=(18, 0, -22, 60, -20), rl=('s', 2.4, 5.4, 0, -8), ll=('s', -2.2, -3.0, 0, 8))),
        (.10, dict(root=(12, 34, 0), pos=(0, -3.9, 1.8), chest=(26, -16, 5), head=(2, 0, 0), ra=(56, 0, 32, 38, 30), la=(-22, 0, -56, 30, -30), rl=('s', 3.2, 7.4, 0, -14), ll=('s', -3.4, -3.8, 0, 26))),
        (.27, dict(root=(9, 28, 0), pos=(0, -3.3, 1.5), chest=(23, -14, 4), head=(2, 0, 0), ra=(44, 0, 28, 44, 30), la=(-12, 0, -46, 34, -30), rl=('s', 3.2, 7.0, 0, -14), ll=('s', -3.4, -3.6, 0, 24))),
        (.44, P(root=(-3, 7, 0), pos=(0, -1.0, .2), chest=(10, -3, 0), ra=(-10, 2, 10, 20, 16), la=(-6, -2, -12, 22, -16), **T(2.8, 1.8, -2.8, -1.0))), (.64, REST)],
    # ---------- parado ha um tempo (o jogo escolhe pelo clima, hora e bioma)
    'parado_olhar': [
        (0, REST), (.35, P(head=(-2, 30, 1), chest=(3, 5, 0))), (.6, P(root=(0, 4, 1.8), pos=(1.1, -0.17, .2), head=(1, 44, 2), chest=(3, 14, -3))), (1.35, P(root=(0, 4, 1.8), pos=(1.1, -0.17, .2), head=(-3, 41, 3), chest=(3, 14, -3))),
        (1.75, P(pos=(0, -0.28, .2), head=(6, -6, 0), chest=(5, 2, 0))), (2.05, P(root=(0, -4, -1.8), pos=(-1.1, -0.17, .2), head=(1, -42, -2), chest=(3, -13, 3))), (2.75, P(root=(0, -4, -1.8), pos=(-1.1, -0.17, .2), head=(-5, -38, -1), chest=(3, -13, 3))), (3.3, REST)],
    'espreguicar': [                   # dedos entrelacados la em cima, ponta dos pes, um lado, o outro, e solta
        (0, REST), (.35, P(pos=(0, -0.83, .6), chest=(14, 0, 0), head=(4, 0, 0), ra=('i', 1.0, 17, -5.5), la=('i', -1.0, 17, -5.5))), (.7, P(pos=(0, -0.07, 0), chest=(0, 0, 0), head=(6, 0, 0), ra=('i', .8, 26, -7, (1, 0, 0)), la=('i', -.8, 26, -7, (-1, 0, 0)))),
        (1.05, P(pos=(0, .4, -.2), chest=(-12, 0, 0), curl=.7, head=(14, 0, 0), ra=('i', .8, 31.4, .8, (1, 0, -.4)), la=('i', -.8, 31.4, .8, (-1, 0, -.4)), **T(2.2, -.2, -2.2, .3, .9, .9))),
        (1.5, P(pos=(-.8, .5, -.2), chest=(-12, 3, 13), curl=.7, head=(14, 0, 8), ra=('i', -1.4, 31.2, .8, (1, 0, -.4)), la=('i', -3.0, 30.6, .8, (-1, 0, -.4)), **T(2.2, -.2, -2.2, .3, 1, 1))),
        (2.1, P(pos=(.8, .5, -.2), chest=(-12, -3, -13), curl=.7, head=(14, 0, -8), ra=('i', 3.0, 30.6, .8, (1, 0, -.4)), la=('i', 1.4, 31.2, .8, (-1, 0, -.4)), **T(2.2, -.2, -2.2, .3, 1, 1))),
        (2.5, P(pos=(0, .1, 0), chest=(-6, 0, 0), head=(8, 0, 0), ra=(120, 0, 62, 20, 60), la=(120, 0, -62, 20, -60), **T(2.4, -.4, -2.4, .5, .4, .4))),
        (2.85, P(pos=(0, -0.83, .5), chest=(12, 0, 0), head=(3, 0, 0), ra=(14, 0, 22, 28, 16), la=(14, 0, -22, 28, -16))), (3.1, P(pos=(0, -0.24, .2), chest=(5, 0, 0), ra=(-7, 2, 9, 10, 16), la=(-7, -2, -9, 10, -16))), (3.5, REST)],
    'bocejo': [
        (0, REST), (.4, P(chest=(0, 4, 0), head=(6, 0, 0), ra=('i', 2.4, 21, -6))), (.75, P(pos=(0, -0.1, .1), chest=(-6, 6, 2), head=(14, 4, 3), ra=('i', .6, 26.0, -5.6))), (1.5, P(pos=(0, -0.07, .1), chest=(-8, 6, 2), head=(18, 4, 4), ra=('i', .6, 26.6, -5.2))),
        (1.95, P(pos=(0, -0.35, .4), chest=(12, 2, 0), head=(-6, 0, 0), ra=('i', 3, 19, -5))), (2.3, P(pos=(0, -0.24, .3), chest=(7, 0, 0), head=(-3, -5, 0))), (2.45, P(head=(-1, 6, 0))), (2.6, P(head=(-1, -5, 0))), (2.9, REST)],
    'cocar': [                         # coca a nuca
        (0, REST), (.35, P(chest=(4, 6, -3), head=(-6, -8, -6), ra=('i', 5, 27.0, -.8, (1, .2, -.4))))] + [(.5 + i * .13, P(chest=(5, 6, -3), head=(-9, -8 + i % 2, -8), ra=('i', 3.6 - .2 * (i % 2), 28.6 + 1.3 * (i % 2), 3.0, (1, .4, -.5)))) for i in range(7)] +
        [(1.65, P(chest=(4, 3, 0), head=(-2, 6, 0), ra=('i', 6.5, 24, -3)))] + [(2.1, REST)],
    'conferir_maos': [                 # olha para as proprias maos, vira e fecha
        (0, REST), (.4, P(chest=(9, 0, 0), head=(-20, 0, 0), ra=('i', 2.4, 19.5, -7.0, (1, -1, 1)), la=('i', -2.4, 19.0, -6.6, (-1, -1, 1)))), (.95, P(chest=(10, 3, 0), head=(-24, 6, 0), ra=('i', 1.8, 20.5, -6.8, (1, -.2, .4)), la=('i', -2.6, 18.6, -6.6, (-1, -1, 1)))),
        (1.5, P(chest=(10, -3, 0), head=(-24, -6, 0), ra=('i', 2.6, 18.6, -6.6, (1, -1, 1)), la=('i', -1.8, 20.5, -6.8, (-1, -.2, .4)))), (1.95, P(chest=(6, 0, 0), head=(-6, 0, 0), ra=('i', 5, 16.5, -5), la=('i', -5, 16.5, -5))), (2.4, REST)],
    'frio': [                          # abraca o corpo e esfrega os bracos, tremendo
        (0, REST), (.35, P(pos=(0, -0.83, .5), chest=(17, 0, 0), head=(-10, 0, 0), ra=('i', -3.4, 19.6, -4.2, (.6, -1, -.6)), la=('i', 3.4, 18.4, -4.6, (-.6, -1, -.6))))] +
        [(.5 + i * .11, P(pos=(.25 * (-1) ** i, -0.88, .5), chest=(18, 1.2 * (-1) ** i, 0), head=(-12, 1.5 * (-1) ** i, 0), ra=('i', -3.4, 19.4 + 1.5 * (i % 4 in (1, 2)), -4.3, (.6, -1, -.6)), la=('i', 3.4, 20.0 - 1.5 * (i % 4 in (1, 2)), -4.7, (-.6, -1, -.6)))) for i in range(17)] +
        [(2.6, P(pos=(0, -0.35, .4), chest=(9, 0, 0), head=(-4, 0, 0), ra=('i', 3.5, 17, -5), la=('i', -3.5, 17, -5))), (3.0, REST)],
    'calor': [                         # limpa a testa e sacode a mao
        (0, REST), (.35, P(pos=(0, -0.28, .2), chest=(6, 0, 0), head=(-4, 8, 0), ra=('i', -2.4, 27.4, -5.6, (1, .3, -.3)))), (.85, P(pos=(0, -0.24, .2), chest=(2, -6, 0), head=(6, -8, 0), ra=('i', 5.4, 28.4, -4.4, (1, .5, -.2)))),
        (1.05, P(chest=(4, -4, 0), head=(2, -6, 0), ra=('i', 9.6, 17, -3.8))), (1.15, P(chest=(4, -4, 0), head=(2, -6, 0), ra=('i', 9.6, 20, -4.6))), (1.27, P(chest=(4, -3, 0), ra=('i', 9.4, 15.6, -3.4))), (1.6, P(pos=(0, -0.66, .4), chest=(11, 0, 0), head=(-6, 0, 0))), (2.1, REST)],
    'chuva': [                         # braco por cima da cabeca, olha para o ceu
        (0, REST), (.35, P(pos=(0, -0.35, .3), chest=(9, 0, 0), head=(-8, 0, 0), la=('i', -2.5, 28, -5.6, (-1, .2, 0)))), (.8, P(pos=(0, -0.72, .4), chest=(13, 4, 0), head=(-10, 0, 0), la=('i', -.6, 32.0, -2.8, (-1, .5, -.4)))),
        (1.5, P(pos=(0, -0.61, .4), chest=(8, 8, 0), head=(16, 14, 0), la=('i', -1.0, 32.0, -3.8, (-1, .5, -.4)))), (2.2, P(pos=(0, -0.77, .4), chest=(14, -4, 0), head=(-8, -12, 0), la=('i', -.6, 32.0, -2.8, (-1, .5, -.4)))), (2.6, P(chest=(6, 0, 0), la=('i', -5.5, 22, -6))), (3.0, REST)],
    'sacudir': [                       # saiu da agua: sacode o corpo da cabeca aos pes
        (0, REST), (.2, P(pos=(0, -0.88, .6), chest=(20, 0, 0), head=(-10, 0, 0), ra=(4, 0, 14, 26, 16), la=(4, 0, -14, 26, -16)))] +
        [(.3 + i * .09, P(root=(0, 5 * (-1) ** i, 0), pos=(0, -0.88, .6), chest=(20 - i, -22 * (-1) ** i, 0), head=(-10, 34 * (-1) ** i, 6 * (-1) ** i), ra=(6, 0, 30 + 8 * (i % 2), 30, 20), la=(6, 0, -30 - 8 * ((i + 1) % 2), 30, -20))) for i in range(8)] + [(1.15, P(pos=(0, -0.14, .2), chest=(1, 0, 0))), (1.5, REST)],
}

# ================================================================ acoes dos bracos (por cima da locomocao, mao direita age)
# maos no mundo: ombro direito (5, 22), boca (0, 25.5, -4.5), peito z -2. item = tomba o item (menos = aponta com o braco)
def I(*a): return ('i',) + a
SIDE_R, SIDE_L, UPR, UPL = (1, -.1, .2), (-1, -.1, .2), (1, .5, .4), (-1, .5, .4)
def two(x, y, z, **k): return dict(ra=I(x, y, z), la=I(x - 3.2, y - 2.0, z + .8, (-1, -.8, .3)), **k)    # as duas maos no cabo
ACTS = {
    'golpe_1': [(0, dict(chest=(-2, -20, 0), ra=I(9.5, 27, 2, UPR), la=I(-5.5, 17, -5), d=(0.3, 0.8, -0.5))), (.045, dict(chest=(-5, -32, 3), ra=I(10, 29.5, 3.5, UPR), la=I(-4.5, 18, -6), d=(0.5, 0.6, -0.6))),
                (.12, dict(chest=(12, 24, -4), ra=I(2.5, 19.5, -9, SIDE_R), la=I(-7, 16, 1), d=(0.35, 0, 0.93))), (.19, dict(chest=(16, 38, -6), ra=I(-5, 14.5, -6.5, SIDE_R), la=I(-7.5, 15, 3), d=(-0.8, -0.2, 0.5))), (.30, dict(chest=(12, 28, -4), ra=I(-3.5, 14.5, -6, SIDE_R), la=I(-7, 15, 2), d=(-0.6, 0, 0.7))), (.50, dict(chest=(3, 4, 0), ra=I(6, 13.5, -3.5), la=I(-6, 13, -1), d=(0, 0.15, 1)))],
    'golpe_2': [(0, dict(chest=(9, 28, 0), ra=I(-3, 16, -6.5, SIDE_R), la=I(-7, 15, 2), d=(-0.8, 0.2, 0.5))), (.04, dict(chest=(10, 36, 0), ra=I(-5, 17, -5.5, SIDE_R), la=I(-7.5, 16, 3), d=(-0.9, 0.3, 0.1))),
                (.12, dict(chest=(4, -18, 3), ra=I(8, 22, -8, SIDE_R), la=I(-6, 17, -3), d=(0.1, 0.1, 1))), (.19, dict(chest=(-2, -36, 5), ra=I(13, 25, -2, SIDE_R), la=I(-5, 18, -5), d=(0.9, 0.3, 0.3))), (.31, dict(chest=(0, -26, 3), ra=I(12, 23, -2, SIDE_R), la=I(-5.5, 17, -4), d=(0.7, 0.3, 0.6))), (.52, dict(chest=(3, -3, 0), ra=I(6.5, 13.5, -3.5), la=I(-6, 13, -1), d=(0, 0.15, 1)))],
    'golpe_3': [(0, two(3, 28, -2, chest=(-8, -4, 0), d=(0, 0.9, -0.4))), (.06, two(3, 30.5, 1.5, chest=(-15, -8, 0), head=(5, 0, 0), d=(0, 0.5, -0.9))), (.14, two(1.5, 19, -9.5, chest=(28, 6, 0), head=(-6, 0, 0), d=(0, 0.3, 0.95))), (.20, two(1.0, 11.5, -9, chest=(40, 9, 0), head=(-8, 0, 0), d=(0, -0.6, 0.8))),
                (.34, two(1.2, 12.5, -9, chest=(36, 8, 0), head=(-6, 0, 0), d=(0, -0.5, 0.85))), (.58, dict(chest=(5, 0, 0), ra=I(6, 13.5, -4), la=I(-5, 14, -4), d=(0, 0.15, 1)))],
    'soco': [(0, dict(chest=(4, -14, 0), ra=I(5.5, 20, -2.5), la=I(-3.5, 21, -6))), (.035, dict(chest=(4, -22, 0), ra=I(6.5, 20, -1), la=I(-3, 21.5, -6.5))), (.10, dict(chest=(9, 30, -2), ra=I(1, 22, -11, SIDE_R), la=I(-4.5, 20.5, -3))), (.15, dict(chest=(10, 33, -2), ra=I(.6, 22, -11.2, SIDE_R), la=I(-4.8, 20.5, -2.6))),
             (.25, dict(chest=(6, 10, 0), ra=I(4, 20.5, -6), la=I(-3.8, 20.5, -5))), (.42, dict(chest=(4, 0, 0), ra=I(5.5, 17, -5), la=I(-5, 17, -5)))],
    'colocar': [(0, dict(chest=(4, -6, 0), ra=I(5.5, 18, -4.5), d=(0, 0.6, 0.8))), (.09, dict(chest=(12, 14, 0), ra=I(3, 18.5, -10, SIDE_R), la=I(-6.5, 15, 0), d=(0, 0.7, 0.7))), (.16, dict(chest=(13, 15, 0), ra=I(3, 17.6, -9.8, SIDE_R), la=I(-6.5, 15, 0), d=(0, 0.6, 0.8))), (.36, dict(chest=(3, 0, 0), ra=I(6, 14, -3.5), la=I(-6, 13, -1), d=(0, 0.15, 1)))],
    'usar': [(0, dict(chest=(4, -3, 0), ra=I(5.5, 18, -5))), (.10, dict(chest=(9, 10, 0), ra=I(3.5, 21, -10, SIDE_R))), (.18, dict(chest=(10, 11, 0), ra=I(3.0, 20, -10, UPR))), (.40, dict(chest=(3, 0, 0), ra=I(6, 14, -3.5)))],
    'arremessar': [(0, dict(chest=(-4, -20, 2), ra=I(8.5, 27, 1.5, UPR), la=I(-3, 20, -7.5))), (.05, dict(chest=(-10, -34, 5), ra=I(9.5, 29, 4, UPR), la=I(-2, 22, -9))), (.13, dict(chest=(14, 24, -4), ra=I(2.5, 26, -9.5, UPR), la=I(-6.5, 16, 0))),
                   (.22, dict(chest=(28, 38, -7), ra=I(-3, 13.5, -8, SIDE_R), la=I(-7.5, 15, 4))), (.34, dict(chest=(22, 28, -5), ra=I(-2, 13, -6.5, SIDE_R), la=I(-7, 14, 3))), (.55, dict(chest=(3, 0, 0), ra=I(6, 14, -3), la=I(-6, 13, -1)))],
    'vara_lancar': [(0, dict(chest=(-2, -8, 0), ra=I(6, 26, -3, UPR), la=I(-5, 16, -4), d=(0, 0.9, 0.3))), (.09, dict(chest=(-12, -16, 0), ra=I(6.5, 30, 2.5, UPR), la=I(-4, 17, -6), d=(0, 0.4, -0.9))), (.19, dict(chest=(14, 10, 0), ra=I(4, 21, -10, SIDE_R), la=I(-6, 15, -1), d=(0, 0.35, 0.95))), (.30, dict(chest=(11, 8, 0), ra=I(4.2, 19, -9.6), la=I(-6, 15, -2), d=(0, 0.45, 0.9))), (.60, dict(chest=(5, 2, 0), ra=I(4.5, 17.5, -8), d=(0, 0.6, 0.8)))],
    'vara_puxar': [(0, dict(chest=(8, 4, 0), ra=I(4.5, 17, -8.5), la=I(1.5, 16.5, -7.5), d=(0, 0.6, 0.8))), (.10, dict(chest=(-14, -10, 0), head=(4, 0, 0), ra=I(5, 26, -3, UPR), la=I(1.0, 21, -5.5), d=(0, 1, -0.1))), (.24, dict(chest=(-10, -8, 0), ra=I(5, 24.5, -3.4, UPR), la=I(0, 20, -5.5), d=(0, 0.95, 0.2))), (.50, dict(chest=(3, 0, 0), ra=I(6, 14, -3.5), la=I(-5, 14, -3), d=(0, 0.3, 0.95)))],
    'arco_soltar': [(0, dict(chest=(0, 50, 0), ra=I(2.6, 22.6, -13), la=I(.6, 22.8, -2.6, SIDE_L), d=(0, 1, 0))), (.05, dict(chest=(-4, 55, 0), ra=I(2.6, 23.4, -12.6), la=I(-5.0, 23.5, 4.0, SIDE_L), d=(0, 1, 0))), (.18, dict(chest=(0, 46, 0), ra=I(2.8, 22, -12), la=I(-5.5, 21, 3.5, SIDE_L), d=(0, 1, 0))), (.42, dict(chest=(3, 6, 0), ra=I(5, 16, -6), la=I(-6.5, 14, -1), d=(0, 0.4, 0.9)))],
    'besta_atirar': [(0, dict(chest=(3, 0, 0), ra=(64, 17, 0, 20), la=I(1.2, 19.8, -8.4))), (.04, dict(chest=(-9, -8, 0), ra=(76, 17, 0, 32), la=I(1.0, 22.8, -6.6))), (.16, dict(chest=(4, 0, 0), ra=(62, 17, 0, 19), la=I(1.2, 19.4, -8.4))), (.36, dict(chest=(3, 0, 0), ra=(50, 14, 0, 26), la=I(.4, 17.5, -8)))],
    'tridente_lancar': [(0, dict(chest=(-9, -33, 3), ra=(152, 33, 0, 28), la=I(-2, 22, -8.8))), (.08, dict(chest=(18, 26, -4), ra=I(2.5, 25, -10, UPR), la=I(-7, 16, 1))), (.18, dict(chest=(34, 40, -8), ra=I(-3.5, 12.5, -8, SIDE_R), la=I(-7.5, 15, 4))), (.32, dict(chest=(28, 30, -6), ra=I(-2.5, 12, -7, SIDE_R), la=I(-7, 14, 3))), (.60, dict(chest=(3, 0, 0), ra=I(6, 14, -3), la=I(-6, 13, -1)))],
    'equipar': [(0, dict(chest=(4, -16, 3), head=(-3, -10, 0), ra=I(7, 13, 3.5, (.6, 0, 1)), d=(0.2, -0.3, 0.9))), (.10, dict(chest=(2, -10, 2), ra=I(8.5, 17, -2), d=(0.3, 0.3, 0.9))), (.22, dict(chest=(0, 8, -2), ra=I(5, 21.5, -7.5), d=(-0.2, 0.95, 0.2))), (.34, dict(chest=(3, 3, 0), ra=I(5.5, 17.5, -6.5), d=(0, 0.6, 0.8))), (.52, dict(chest=(3, 0, 0), ra=I(6, 14, -4), d=(0, 0.15, 1)))],
    'inspecionar': [(0, dict(chest=(3, 0, 0), ra=I(6, 14, -4), d=(0, 0.15, 1))), (.3, dict(chest=(7, 4, 0), head=(-14, 6, 0), ra=I(2.5, 21, -7.5, SIDE_R), la=I(-3, 17, -5.5), d=(-0.4, 0.8, 0.4))), (.8, dict(chest=(7, 6, 0), head=(-12, 10, 0), ra=I(1.5, 22.5, -7.2, UPR), la=I(-1, 19.5, -8), d=(-0.9, 0.35, 0.1))),
                    (1.4, dict(chest=(6, -4, 0), head=(-10, -10, 0), ra=I(4.5, 22, -7, (1, -1, .4)), la=I(1, 19.5, -8), d=(0.5, 0.85, 0.1))), (1.9, dict(chest=(4, 0, 0), head=(-6, -4, 0), ra=I(5, 20, -7), la=I(-4, 15, -4), d=(0, 0.6, 0.8))), (2.3, dict(chest=(3, 0, 0), ra=I(6, 14, -4), d=(0, 0.15, 1)))],
    'dano_frente': [(0, dict(chest=(0, 0, 0))), (.05, dict(chest=(-15, 8, 3), head=(10, -6, 4))), (.13, dict(chest=(12, 3, 0), head=(-10, 0, 0))), (.38, dict(chest=(0, 0, 0)))],
    'dano_tras': [(0, dict(chest=(0, 0, 0))), (.05, dict(chest=(24, -8, -3), head=(12, 0, -4))), (.15, dict(chest=(10, -3, 0), head=(-6, 0, 0))), (.40, dict(chest=(0, 0, 0)))],
    # seguram no fim (o tempo e' o da puxada)
    'arco': [(0, dict(chest=(3, 12, 0), ra=I(3.5, 18.5, -8), la=I(1.5, 18.5, -7.5), d=(0, 1, 0.2))), (.2, dict(chest=(2, 32, 0), ra=I(3.0, 22.2, -11.5), la=I(2.0, 22.2, -9, SIDE_L), d=(0, 1, 0))), (1.0, dict(chest=(0, 50, 0), head=(0, 0, -3), ra=I(2.6, 22.6, -13), la=I(.6, 22.8, -2.6, SIDE_L), d=(0, 1, 0)))],
    'besta_carregar': [(0, dict(chest=(8, 0, 0), head=(-10, 0, 0), ra=(20, 40, 0, 35), la=I(0, 14.6, -6.6))), (.15, dict(chest=(14, 4, 0), head=(-14, 0, 0), ra=(14, 46, 0, 40), la=I(.4, 14, -6.8))), (.85, dict(chest=(5, -8, 0), head=(-10, 4, 0), ra=(18, 44, 0, 38), la=I(-2.6, 18.2, -3.4, UPL))), (1.0, dict(chest=(6, -4, 0), head=(-8, 0, 0), ra=(22, 40, 0, 36), la=I(-1.6, 17, -5)))],
    'tridente': [(0, dict(chest=(2, -8, 0), ra=(60, 10, 0, 60), la=I(-5, 16, -4))), (.25, dict(chest=(-6, -26, 2), ra=(135, 26, 0, 40), la=I(-2.5, 21, -8.5))), (.5, dict(chest=(-9, -33, 3), ra=(152, 33, 0, 28), la=I(-2, 22, -8.8)))],
}
def ease(u): return u * u * (3 - 2 * u)
def mine(hi, lo, hc, lc, hit=.42, hold=.12):    # sobe devagar, desce rapido, o golpe trava e quica
    def f(ph):
        k = curve(ph, [(0, .1), (hit - .14, 1.0), (hit - .07, .92), (hit, 0), (hit + .05, .10), (hit + hold, .04)])
        L = lambda a, b: tuple(np.array(b) + (np.array(a) - np.array(b)) * k)
        r = L(hi[:3], lo[:3])
        return dict(chest=L(hc, lc), head=(3 * k - 2, 0, 0), ra=I(*r), la=I(r[0] - 3.0, r[1] - 2.2, r[2] + .6, (-1, -.8, .3)), d=dir(*L(hi[3:], lo[3:])))
    return f
def dir(e, az=0): e, az = e * D2R, az * D2R; return (math.cos(e) * math.sin(az), math.sin(e), math.cos(e) * math.cos(az))
def comer(ph):
    b = max(0, sin(ph)) ** 2           # morde: a mao sobe, a cabeca desce
    return dict(chest=(6 + 2 * b, 4, 0), head=(-5 - 7 * b, 0, 2 * sin(ph)), ra=I(1.2, 23.4 + 1.3 * b, -6.6 + .6 * b, (1, -.8, 0)), la=I(-2.6, 18.5, -5.4), item=20)
def beber(ph):
    b = .5 - .5 * cos(ph, 0, 2)
    return dict(chest=(-7, 0, 0), head=(15 + 2 * b, 0, 0), ra=I(1.0, 26.2 + .3 * b, -6.0, (1, .1, -.2)), item=52 + 4 * b)
def escudo(ph): b = sin(ph); return dict(chest=(9 + b, 16, 0), ra=(14 + b, 14, 0, 40), la=I(-5.6, 16.5, -3.4), item=0)
def luneta(ph): b = sin(ph); return dict(chest=(3 + b, 6, 0), ra=I(2.0, 27.8 + .15 * b, -6.6, (1, -.3, 0)), la=I(-1.0, 27.0 + .15 * b, -8.6, (-1, -.6, 0)))
def besta_mirar(ph): b = sin(ph); return dict(chest=(3, 0, 0), ra=(64 + b, 17, 0, 20), la=I(1.2, 19.8 + .15 * b, -8.4))
def berrante(ph): b = sin(ph, 0, 2); return dict(chest=(-7 + b, 0, 0), head=(10, 0, 0), ra=(62, 30, 0, 30), la=I(-.6, 22.4, -8, (-1, -.6, 0)))
def escovar(ph): s = sin(ph); return dict(chest=(12, 6 * s, 0), head=(-6, 0, 0), ra=I(2.6 + 3.4 * s, 19.6 + .6 * abs(s), -8.6), d=(0, .3, .95))
def pescar(ph): b = sin(ph); return dict(chest=(5 + b, 2, 0), ra=I(4.6, 17.4 + .3 * b, -7.6), la=I(1.6, 16.4 + .3 * b, -6.6), d=(0, .6, .8))
def luz(ph): b = sin(ph); return dict(chest=(0, 0, 0), ra=I(6.0, 19.4 + .25 * b, -7.2, (.3, -1, .2)), d=(0, 1, .15))
def apagar(ph):                        # pegando fogo: bate no peito, no ombro e na perna
    def h(q, s): return (s * curve(q, [(0, 2), (.25, 5), (.5, -1), (.75, 5)]), curve(q, [(0, 19), (.25, 16), (.5, 14.5), (.75, 20)]), curve(q, [(0, -3.4), (.25, -8), (.5, -4.2), (.75, -8)]))
    s = sin(ph); return dict(chest=(16 + 6 * cos(ph, 0, 2), 20 * s, 8 * s), head=(-6, 26 * s, 0), ra=I(*h(ph, 1)), la=I(*h(ph + .5, -1)))
def ferido(ph): b = sin(ph); return dict(chest=(13 + 3 * b, 7, -5), head=(-5 - 2 * b, 0, 3), la=I(1.6, 16.4 + .4 * b, -4.6, (-1, -.4, -.4)))
def cansado(ph): b = sin(ph); return dict(chest=(12 + 3 * b, 3 * sin(ph, .1), 0), head=(-15 + 3 * b, 0, 3 * b))
def tremer(ph): s = sin(ph, 0, 2); return dict(chest=(14, 2 * s, 1.2 * s), head=(-6, 2 * s, 0), ra=I(-3.2, 19.6 + .3 * s, -4.4, (.6, -1, -.6)), la=I(3.2, 18.4 - .3 * s, -4.8, (-.6, -1, -.6)))
def tonto(ph): s, c = sin(ph), cos(ph); return dict(chest=(6 * c, 5 * s, 9 * s), head=(9 * c, 6 * s, 13 * sin(ph, .12)))
def abrir_bracos(ph): s, c = sin(ph), cos(ph); return dict(chest=(4 + 2 * c, 4 * s, -7 * s), ra=(10 + 6 * c, 0, 78 + 13 * s, 18, 60), la=(10 - 6 * c, 0, -78 + 13 * s, 18, -60))
ACT_LOOPS = {
    'minerar_picareta': (mine((4, 29.5, .5, 150, 0), (2.6, 17, -9.2, -8, 0), (-9, -8, 0), (24, 8, 0)), .58, 24), 'minerar_machado': (mine((8.2, 25.5, -2, 55, 120), (1.2, 18.6, -8.4, -5, -15), (-2, -34, 4), (12, 26, -4)), .58, 24),
    'minerar_pa': (mine((4.5, 19.5, -4, 10, 0), (2.8, 14.5, -8.2, -45, 0), (6, -12, 0), (28, 6, 0), .40, .2), .62, 24), 'minerar_mao': (lambda ph: dict(chest=(7, 22 * sin(ph), 0), ra=I(3.4, 20.5, -7.4 - 3 * sin(ph)), la=I(-3.4, 20.5, -7.4 + 3 * sin(ph))), .5, 8),
    'comer': (comer, .4, 8), 'beber': (beber, .8, 8), 'escudo': (escudo, 2.4, 6), 'luneta': (luneta, 3, 6), 'besta_mirar': (besta_mirar, 2.4, 6), 'berrante': (berrante, .8, 6), 'escovar': (escovar, .5, 8), 'pescar': (pescar, 3.0, 6), 'segurar_luz': (luz, 2.8, 6),
    'apagar_fogo': (apagar, .56, 12), 'ferido': (ferido, 1.5, 8), 'cansado': (cansado, 1.8, 8), 'tremer': (tremer, .22, 6), 'tonto': (tonto, 2.2, 8), 'abrir_bracos': (abrir_bracos, 1.7, 8)}

# ================================================================ mao com item em primeira pessoa: tempo, posicao (px: direita, cima, tras) e giro
FP = {
    'equipar': [(0, 3, -11, 2, -50, 20, 35), (.10, 1.5, -4, 1, -28, 10, 22), (.21, -.5, 1.3, -.6, 14, -6, -10), (.32, .2, -.4, .2, -4, 2, 3), (.46, 0, 0, 0, 0, 0, 0)],
    'golpe_1': [(0, 1, 2, 1, 22, -14, -10), (.045, 2.6, 3.6, 2.4, 42, -30, -24), (.12, -5, -.5, -5.5, -52, 38, 44), (.19, -12.5, -5.5, -3, -66, 66, 72), (.29, -11, -6.5, -1, -52, 58, 62), (.50, 0, 0, 0, 0, 0, 0)],
    'golpe_2': [(0, -6, -2, -1, -28, 50, 46), (.04, -8.5, -1, 0, -20, 66, 56), (.12, -1, 1, -6, -58, -14, -50), (.19, 6, 3.5, -3, -50, -52, -86), (.30, 5, 2, -1, -36, -42, -64), (.52, 0, 0, 0, 0, 0, 0)],
    'golpe_3': [(0, -2, 4, 1, 34, 0, 0), (.06, -3, 7, 3, 66, -4, 6), (.14, -5, -1, -7, -66, 6, 6), (.20, -5.5, -7, -5, -88, 8, 8), (.33, -5, -6, -4, -74, 8, 8), (.58, 0, 0, 0, 0, 0, 0)],
    'colocar': [(0, 0, 0, 0, 0, 0, 0), (.08, -3.5, 1.2, -6, -26, 12, 4), (.14, -3.6, -.6, -5.6, -34, 12, 4), (.36, 0, 0, 0, 0, 0, 0)],
    'usar': [(0, 0, 0, 0, 0, 0, 0), (.09, -3, 1.6, -4.5, -14, 18, 16), (.17, -3.2, .8, -4.6, -22, 20, 24), (.40, 0, 0, 0, 0, 0, 0)],
    'arremessar': [(0, 1.5, 3, 3, 30, -10, -12), (.05, 2.5, 5, 5, 52, -16, -20), (.13, -4, 2, -8, -48, 14, 16), (.22, -7, -8, -5, -84, 24, 30), (.34, -5, -9, -2, -66, 18, 22), (.55, 0, 0, 0, 0, 0, 0)],
    'vara_lancar': [(0, 0, 2, 1, 20, 0, 0), (.09, 1, 5, 4, 58, 0, -8), (.19, -3, -.5, -6, -50, 6, 6), (.30, -2.4, -1.4, -4, -30, 5, 4), (.60, 0, 0, 0, 0, 0, 0)],
    'vara_puxar': [(0, -1, -2, -2, -16, 0, 0), (.10, .5, 4.5, 3, 48, -4, -10), (.24, .3, 2.6, 2, 26, -2, -6), (.50, 0, 0, 0, 0, 0, 0)],
    'arco_soltar': [(0, -4, 1, -2, 0, 8, 0), (.05, -4.5, 2.2, -4, 16, 10, -6), (.16, -3.5, .4, -1.6, -5, 7, 2), (.42, 0, 0, 0, 0, 0, 0)],
    'besta_atirar': [(0, 0, 0, 0, 0, 0, 0), (.04, .4, 1.8, 4.2, 22, 0, -4), (.14, 0, -.6, -.6, -6, 0, 1), (.36, 0, 0, 0, 0, 0, 0)],
    'tridente_lancar': [(0, 1, 4, 3, 24, -6, 0), (.08, -3, 2, -9, -40, 8, 8), (.18, -6, -9, -5, -80, 18, 20), (.60, 0, 0, 0, 0, 0, 0)],
    'inspecionar': [(0, 0, 0, 0, 0, 0, 0), (.3, -5, 3.4, -.6, 10, 46, -14), (.8, -6, 4.2, -1, 18, 92, -26), (1.05, -6, 4.0, -1, 14, 84, -22), (1.45, -5.4, 4.4, -.6, -12, -34, 38), (1.85, -5, 4.0, -.6, -6, -22, 30), (2.1, -1.6, 1.2, 0, 8, 4, -6), (2.3, 0, 0, 0, 0, 0, 0)],
}
def fpmine(hi, lo, hit=.42, hold=.12):
    f = mine((0, 0, 0, 0), (0, 0, 0, 0), (0, 0, 0), (0, 0, 0))
    def g(ph):
        k = curve(ph, [(0, .1), (hit - .14, 1.0), (hit - .07, .92), (hit, 0), (hit + .05, .10), (hit + hold, .04)]); return [b + (a - b) * k for a, b in zip(hi, lo)]
    return g
FP_LOOPS = {'minerar_picareta': (fpmine((.5, 5.5, 2.5, 56, -6, -6), (-4.5, -1.5, -5.5, -46, 10, 8)), .58, 24), 'minerar_machado': (fpmine((5, 3, 2, 14, -44, -34), (-5, -.5, -5, -34, 34, 66)), .58, 24),
            'minerar_pa': (fpmine((0, 1.5, 2.5, 12, 0, 0), (-3.5, -4.5, -7, -58, 8, 6), .40, .2), .62, 24), 'minerar_mao': (fpmine((.5, 1.5, 1, 14, 0, -4), (-4, .5, -5, -26, 14, 14)), .42, 12)}

# ================================================================ chaves (bezier com a inclinacao certa: sem tranco)
def keys(times, vals, loop):
    n = len(times); V = np.array(vals, float); m = np.zeros_like(V)
    for i in range(n):
        if loop:
            a, b = (i - 1 if i else n - 2), (i + 1 if i < n - 1 else 1)
            m[i] = (V[b] - V[a]) / (times[b] + (times[-1] if i == n - 1 else 0) - times[a] + (0 if i else times[-1]))
        elif 0 < i < n - 1:            # poses soltas: nao passa do valor da chave nos picos
            d0, d1 = (V[i] - V[i-1]) / (times[i] - times[i-1]), (V[i+1] - V[i]) / (times[i+1] - times[i])
            m[i] = np.where(d0 * d1 > 0, 2 * d0 * d1 / np.where(d0 + d1 == 0, 1, d0 + d1), 0)
    out = []
    for i in range(n):
        l = (times[i] - times[i-1] if i else times[1]) / 3; r = (times[i+1] - times[i] if i < n - 1 else times[-1] - times[-2]) / 3
        out.append((times[i], V[i], -m[i] * l, m[i] * r, l, r))
    return out

BONES = ('root', 'tumble', 'body', 'waist', 'head', 'right_arm', 'right_forearm', 'left_arm', 'left_forearm', 'right_leg', 'right_shin', 'left_leg', 'left_shin', 'item')
def fill(poses):                       # braco/item que so aparece em algumas poses: fica como na pose mais perto
    out = [dict(p) for p in poses]
    for k in ('ra', 'la', 'item', 'd', 'tum'):
        have = [i for i, p in enumerate(out) if k in p]
        if have:
            for i, p in enumerate(out):
                if k not in p: p[k] = poses[min(have, key=lambda j: abs(j - i))][k]
    return out

def bend_error(a, b):                  # graus entre o meio do caminho das chaves (angulo a angulo) e o meio do giro de verdade
    out = 0
    for k in ('right_arm', 'left_arm', 'right_leg', 'left_leg'):
        if k not in a or k not in b: continue
        x, y = a[k]['rotation'], b[k]['rotation']; A, B, M = rot(*x), rot(*y), rot(*((x + y) / 2)); g = lambda P, Q: math.acos(max(-1, min(1, (np.trace(P.T @ Q) - 1) / 2))) * R2D
        out = max(out, max(g(A, M), g(M, B)) - g(A, B) / 2)
    return out
def between(a, b, u):
    if isinstance(a, str): return a
    if isinstance(a, tuple): return tuple(between(x, y, u) for x, y in zip(a, b))
    return a + (b - a) * u
def blend(a, b, u): return {k: between(a[k], b[k], u) if type(a[k]) == type(b[k]) and not (isinstance(a[k], tuple) and (len(a[k]) != len(b[k]) or isinstance(a[k][0], str) != isinstance(b[k][0], str))) else a[k] for k in a if k in b}

def build(name):
    loop = name in LOOPS or name in ACT_LOOPS
    if loop:
        f, length, n = (LOOPS.get(name) or ACT_LOOPS[name]); times = [length * i / n for i in range(n + 1)]; poses = [f(i / n % 1) for i in range(n + 1)]
    else:
        times, poses = zip(*(SHOTS.get(name) or ACTS[name])); poses = fill(poses)
    sol = []
    for p in poses: sol.append(solve(p, sol[-1] if sol else None))
    if not loop:                       # braco que gira muito entre duas poses: poses no meio, para a mao ir reta e nao dar volta
        for _ in range(3):
            ts, ps = [times[0]], [poses[0]]
            for i in range(1, len(poses)):
                if bend_error(sol[i-1], sol[i]) > 12:
                    ts.append((times[i-1] + times[i]) / 2); q = blend(poses[i-1], poses[i], .5)
                    for s in 'rl':
                        if '_i' + s in sol[i]: q[s + 'a'] = between(sol[i-1]['_i' + s], sol[i]['_i' + s], .5)
                    ps.append(q)
                ts.append(times[i]); ps.append(poses[i])
            times, poses, sol = ts, ps, []
            for p in poses: sol.append(solve(p, sol[-1] if sol else None))
    act = name in ACTS or name in ACT_LOOPS; chans = {}
    for b in BONES:
        for ch in ('rotation', 'position'):
            if act and b == 'root' or b not in sol[0] or ch not in sol[0][b]: continue
            v = [np.array(s[b][ch], float) for s in sol]
            must = act and b in ('right_arm', 'left_arm') and ch == 'rotation'       # o jogo ve por aqui quais bracos a acao usa
            if must or max(np.abs(x).max() for x in v) > .005: chans[(b, ch)] = keys(times, v, loop)
    return times[-1], loop, chans, sol

def report(name, length, chans, sol):
    msg = ''
    if name in STRIDE:                 # o pe de apoio acompanha o chao
        (s, duty), n = STRIDE[name], len(sol) - 1; k = int(duty * n); ax = 0 if 'lado' in name else 2
        got = abs(sol[k]['_fr'][ax] - sol[0]['_fr'][ax]); msg = f'pe {got:.1f}px chao {k / n * s / PX:.1f}px'
    if name in LOOPS or name in SHOTS:
        low = min(s.get('_low', 9) for s in sol)
        if name not in ('nadar', 'nadar_superficie', 'rastejar', 'elytra', 'elytra_rapido', 'mergulho', 'correnteza', 'flutuar', 'voar', 'boiar', 'queda', 'queda_longa', 'escada', 'pulo', 'pulo_correndo'):
            assert low > -1.5, (name, 'pe afundado', low)
    kn = min(s.get('_knee', 9) for s in sol)
    if kn < 1.6 and (name in LOOPS or name in SHOTS): msg += f' JOELHO {kn:.1f}'
    big = max(bend_error(a, b) for a, b in zip(sol, sol[1:]))
    if name[:3] in ('gol', 'min', 'arc', 'tri', 'bes', 'esc', 'seg', 'pes', 'var') and '_blade_r' in sol[0]: msg += 'item ' + ' '.join('(%+.1f %+.1f %+.1f)' % tuple(v['_blade_r'] * (1, 1, -1)) for v in sol[::max(1, len(sol) // 7)])
    print(f'{name:18} {length:5.2f}s {msg}', ('GIRO %.0f' % big) if big > 25 else '', ('ALCANCE +%s' % max(warn)) if warn else ''); warn.clear()

uid = lambda *a: str(uuid.uuid5(uuid.NAMESPACE_OID, 'movement+/' + '/'.join(map(str, a))))
def bb_anim(name, length, loop, chans, groups):
    an = {}; f = lambda a: [round(float(x), 4) for x in a]
    for (b, ch), ks in chans.items():
        e = an.setdefault(groups[b]['uuid'], {'name': b, 'type': 'bone', 'rotation_global': False, 'quaternion_interpolation': False, 'keyframes': []})
        for t, v, lv, rv, l, r in ks:
            e['keyframes'].append({'channel': ch, 'data_points': [dict(zip('xyz', (str(round(float(x), 3)) for x in v)))], 'uuid': uid(name, b, ch, t), 'time': round(t, 4), 'color': -1, 'interpolation': 'bezier', 'bezier_linked': True,
                                   'bezier_left_time': f([-l] * 3), 'bezier_left_value': f(lv), 'bezier_right_time': f([r] * 3), 'bezier_right_value': f(rv)})
    return {'uuid': uid(name), 'name': name, 'loop': 'loop' if loop else 'once', 'override': False, 'length': length, 'snapping': 100, 'selected': False, 'saved': False, 'scope': 0,
            'anim_time_update': '', 'blend_weight': '', 'start_delay': '', 'loop_delay': '', 'animators': an}
def put(m, a):
    i = next((i for i, x in enumerate(m['animations']) if x['name'] == a['name']), None)
    if i is None: m['animations'].append(a)
    else: m['animations'][i] = a

def rig(m):                            # cotovelos, joelhos e cintura: cada caixa vira duas, com a textura no lugar certo
    g = {x['name']: x for x in m['groups']}
    if 'waist' in g: return g
    o = g['right_leg']['origin']; g['root']['origin'] = [0, o[1] - 12, o[2]]       # nos pes, como no jogo
    el = {x['name']: x for x in m['elements']}
    tree = {}
    def walk(ns):
        for n in ns:
            if isinstance(n, dict): tree[n['uuid']] = n; walk(n['children'])
    walk(m['outliner'])
    for bone, low in (('right_arm', 'right_forearm'), ('left_arm', 'left_forearm'), ('right_leg', 'right_shin'), ('left_leg', 'left_shin'), ('body', 'waist')):
        top = el[bone]; bot = copy.deepcopy(top); mid = (top['from'][1] + top['to'][1]) / 2
        u, v = top['uv_offset']; w, d = top['to'][0] - top['from'][0], 4
        for c, a, b, half in ((top, mid, top['to'][1], 0), (bot, top['from'][1], mid, 6)):
            c['box_uv'] = False; c['from'][1], c['to'][1] = a, b; y0 = v + d + half; y1 = y0 + 6
            c['faces'] = {k: {'uv': q, 'texture': 0} for k, q in {'east': [u, y0, u + d, y1], 'north': [u + d, y0, u + d + w, y1], 'west': [u + d + w, y0, u + 2*d + w, y1], 'south': [u + 2*d + w, y0, u + 2*d + 2*w, y1],
                          'up': [u + d + w, v + d, u + d, v], 'down': [u + d + 2*w, v, u + d + w, v + d]}.items()}
        bot['name'], bot['uuid'] = low, uid('cube', low); m['elements'].append(bot)
        x = copy.deepcopy(g[bone]); x.update(name=low, uuid=uid('group', low), origin=[top['origin'][0], mid, top['origin'][2]], children=[]); m['groups'].append(x); g[low] = x
        node = tree[g[bone]['uuid']]; kids = [k for k in node['children'] if isinstance(k, dict)]
        node['children'] = [k for k in node['children'] if not isinstance(k, dict)] + [{'uuid': x['uuid'], 'isOpen': True, 'children': [bot['uuid']] + kids}]
    return g

def hands_model(base):                 # um braco e uma espada de referencia; so o osso "mao" vale
    m = {k: copy.deepcopy(v) for k, v in base.items() if k not in ('elements', 'groups', 'outliner', 'animations')}; m['name'] = 'maos'
    b = {x['name']: x for x in base['elements']}; g0 = next(x for x in base['groups'] if x['name'] == 'item')
    g = copy.deepcopy(g0); g.update(name='mao', uuid=uid('group', 'mao'), origin=[9, 7.7, -11.5], children=[])
    els = []
    for n in ('lamina', 'guarda', 'cabo'):
        c = copy.deepcopy(b[n]); off = np.array([3, -5.6, -8.5]); c['uuid'] = uid('mao', n); c['from'], c['to'], c['origin'] = [list(np.array(c[k]) + off) for k in ('from', 'to', 'origin')]; els.append(c)
    m.update(elements=els, groups=[g], outliner=[{'uuid': g['uuid'], 'isOpen': True, 'children': [c['uuid'] for c in els]}], animations=[]); return m

def main():
    want = sys.argv[1:]; m = json.load(open(FILE)); g = rig(m)
    for name in [*LOOPS, *SHOTS, *ACTS, *ACT_LOOPS]:
        if want and name not in want: continue
        length, loop, chans, sol = build(name); report(name, length, chans, sol); put(m, bb_anim(name, length, loop, chans, g))
    json.dump(m, open(FILE, 'w'), separators=(',', ':'))
    h = json.load(open(HANDS)) if os.path.exists(HANDS) else hands_model(m); gm = {x['name']: x for x in h['groups']}
    for name in [*FP, *FP_LOOPS]:
        if want and name not in want: continue
        if name in FP: rows = FP[name]; loop = False
        else: f, length, n = FP_LOOPS[name]; rows = [[length * i / n] + list(f(i / n % 1)) for i in range(n + 1)]; loop = True
        ts = [r[0] for r in rows]
        put(h, bb_anim(name, ts[-1], loop, {('mao', 'position'): keys(ts, [r[1:4] for r in rows], loop), ('mao', 'rotation'): keys(ts, [r[4:7] for r in rows], loop)}, gm))
    json.dump(h, open(HANDS, 'w'), separators=(',', ':'))

if __name__ == '__main__': main()
