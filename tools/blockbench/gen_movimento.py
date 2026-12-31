# Gera as animacoes do Movement+ dentro do movimento.bbmodel (o jogo le depois do importar_animacoes.py).
#   python3 gen_movimento.py            -> todas        python3 gen_movimento.py andar correr -> so essas
# CUIDADO: refaz por cima. Depois de mexer numa animacao no Blockbench, nao rode este script para ela.
#
# As poses sao descritas pelo corpo (quadril, tronco, pes no chao) e as contas acham os ossos:
#  - o tronco inclina pelo QUADRIL, e cabeca e bracos vao junto (nada descola)
#  - o pe de apoio fica no chao; como a perna nao tem joelho, "dobrar" = a perna entra um pouco no tronco
#  - o ciclo de passada tem a distancia certa (STRIDE, a mesma de Locomotion.java): o pe nao desliza
# Eixos do Blockbench: Y para cima, boneco olhando para -Z, direita dele = +X. Perna/braco: x+ = para a frente.
import json, math, os, sys, uuid
import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
FILE = os.path.join(HERE, 'movimento.bbmodel')
PX = 0.9375 / 16                      # um pixel do modelo em blocos
STRIDE = {'andar': 2.0, 'andar_tras': 2.0, 'andar_lado_d': 2.0, 'andar_lado_e': 2.0, 'correr': 2.75, 'andar_agachado': 1.15}
NECK, HIP = np.array([0, 24., 0]), np.array([0, 12., 0])
SHOULDER = {'r': np.array([5., 22, 0]), 'l': np.array([-5., 22, 0])}
LEG = {'r': np.array([1.9, 12, 0]), 'l': np.array([-1.9, 12, 0])}
GAP = 0.9                             # quanto a perna pode descer do quadril sem abrir buraco (pixels)
R2D, D2R = 180 / math.pi, math.pi / 180

def rot(x, y, z):
    cx, sx, cy, sy, cz, sz = [f(a * D2R) for a in (x, y, z) for f in (math.cos, math.sin)]
    return (np.array([[cz, -sz, 0], [sz, cz, 0], [0, 0, 1]]) @ np.array([[cy, 0, sy], [0, 1, 0], [-sy, 0, cy]])
            @ np.array([[1, 0, 0], [0, cx, -sx], [0, sx, cx]]))

def euler(m, near):                   # angulos (ordem ZYX) de uma matriz, na volta mais perto de "near"
    y = math.asin(max(-1, min(1, -m[2, 0]))) * R2D
    x, z = math.atan2(m[2, 1], m[2, 2]) * R2D, math.atan2(m[1, 0], m[0, 0]) * R2D
    best = None
    for c in ((x, y, z), (x + 180, 180 - y, z + 180)):
        c = [a - 360 * round((a - n) / 360) for a, n in zip(c, near)]
        d = sum(abs(a - n) for a, n in zip(c, near))
        if best is None or d < best[0]: best = (d, c)
    return best[1]

# Pose: root = giro do corpo todo (pelos pes), pos = quadril, chest = (inclina para a frente, torce, lado),
# head = para onde a cabeca fica no mundo, ra/la = bracos em relacao ao tronco.
# Pernas: ('g', a, h, b, y) angulo a (frente), lado b, sola a h pixels do chao | ('t', x, z, h, y) pe parado naquele ponto
#         ('f', a, b, sobe, y) solta no ar
def solve(p):
    r = list(p.get('root', (0, 0, 0))); pos = np.array(p.get('pos', (0, 0, 0)), float)
    lean, tw, side = p.get('chest', (0, 0, 0)); hd = p.get('head', (0, 0, 0))
    R, C = rot(*r), rot(-lean, tw, side)
    out = {'root': {'rotation': r, 'position': pos}}
    neck = HIP + C @ (NECK - HIP)
    out['body'] = {'rotation': [-lean, tw, side], 'position': neck - NECK}
    out['head'] = {'rotation': [hd[0] - r[0], hd[1] - r[1], hd[2] - r[2]], 'position': neck - NECK}
    for s, bone in (('r', 'right_arm'), ('l', 'left_arm')):
        a = p.get(s + 'a', (0, 0, 0))
        off = np.array(p.get(s + 'o', (0, 0, 0)), float)      # ombro sobe / vai para tras
        out[bone] = {'rotation': euler(C @ rot(*a), a), 'position': neck + C @ (SHOULDER[s] - NECK) + off - SHOULDER[s]}
    up = C @ np.array([0, 1., 0])                              # a perna "dobra" entrando no tronco, no eixo dele
    low = 1e9
    for s, bone in (('r', 'right_leg'), ('l', 'left_leg')):
        k = p[s + 'l']; mode = k[0]; hip = LEG[s]
        if mode == 'f':
            _, a, b, lift, y = k; ang = [a - r[0], y, b]
        elif mode == 'g':
            _, a, h, b, y = k; ang = [a - r[0], y, b - r[2]]; L = rot(*ang)
            foot = min((R @ (hip + L @ np.array([cx, -12, cz])) + pos)[1] for cx in (-2, 2) for cz in (-2, 2))
            lift = max(-GAP, (h - foot) / (R @ up)[1])
        else:
            _, fx, fz, h, y = k; ang = [0., y, 0.]; lift = 0.
            for _ in range(12):       # sola no ponto (fx, h, fz): alterna direcao da perna e quanto ela entra
                roll = 2 * abs(math.sin((ang[0] + r[0]) * D2R)) + 2 * abs(math.sin((ang[2] + r[2]) * D2R))
                T = R.T @ (np.array([fx, h + roll * .8, fz]) - pos)
                q = hip - T; b_ = up @ q; c_ = q @ q - 144
                disc = b_ * b_ - c_
                lift = max(-GAP, -b_ + math.sqrt(disc)) if disc > 0 else -GAP
                d = T - (hip + lift * up); d /= np.linalg.norm(d)
                cy, sy = math.cos(y * D2R), math.sin(y * D2R)
                x = math.asin(max(-1, min(1, -(d[2] / max(.2, cy)))))
                ang = [x * R2D, y, math.atan2(d[0] + math.sin(x) * sy, -d[1]) * R2D]
        o = lift * up if lift > 0 else np.array([0, lift, 0.])
        if abs(lift) > .05: o = o + np.array([0, 0, .12])      # evita piscar com a face do tronco
        out[bone] = {'rotation': ang, 'position': o}
        L = rot(*ang)
        sole = [R @ (hip + o + L @ np.array([cx, -12, cz])) + pos for cx in (-2, 2) for cz in (-2, 2)]
        low = min(low, min(v[1] for v in sole))
        out.setdefault('_foot', {})[s] = R @ (hip + o + L @ np.array([0, -12., 0])) + pos
    out['_low'] = low
    return out

# ---------------------------------------------------------------- ciclos (fase 0 = pe direito toca o chao)
def cos(ph, at=0., n=1): return math.cos(2 * math.pi * n * (ph - at))
def curve(ph, pts):                    # curva fechada passando pelos pontos (fase, valor)
    ph %= 1; n = len(pts)
    for i in range(n):
        t0, v0 = pts[i]; t1, v1 = pts[(i + 1) % n]; t1 += (i == n - 1)
        q = ph if ph >= t0 else ph + 1
        if t0 <= q <= t1 and t1 > t0:
            tp, vp = pts[i - 1]; tn, vn = pts[(i + 2) % n]
            tp -= (i == 0); tn += (i + 2 >= n)
            m0, m1 = (v1 - vp) / (t1 - tp), (vn - v0) / (tn - t0)
            if (v1 - v0) * (v0 - vp) <= 0: m0 = 0
            if (vn - v1) * (v1 - v0) <= 0: m1 = 0
            g = t1 - t0; u = (q - t0) / g
            return ((2*u**3 - 3*u*u + 1) * v0 + (u**3 - 2*u*u + u) * g * m0 + (3*u*u - 2*u**3) * v1 + (u**3 - u*u) * g * m1)
    return pts[-1][1]

def stance(ph, duty, a0, a1):          # apoio: o pe anda para tras na velocidade do chao (seno do angulo linear)
    s0, s1 = math.sin(a0 * D2R), math.sin(a1 * D2R)
    return math.asin(s0 + (s1 - s0) * ph / duty) * R2D

def leg(ph, duty, a0, a1, swing, lift, y):
    ph %= 1
    if ph <= duty: return ('g', stance(ph, duty, a0, a1), 0, 0, y)
    return ('g', curve(ph, [(duty, a1)] + swing + [(.9999, a0)]), max(0, curve(ph, [(0, 0), (duty, 0)] + lift)), 0, y)

def andar(ph):
    sw, li = [(.53, -43), (.74, 6), (.93, 42)], [(.62, 3.0), (.78, 1.9), (.93, 1.2)]
    c = cos(ph)
    return dict(root=(0, 6 * c, 1.3 * cos(ph, .23)), pos=(.5 * cos(ph, .23), -.8 - .5 * cos(ph, .02, 2), 0),
                chest=(4 + 1.2 * cos(ph, .08, 2), -15 * cos(ph, .02), -2.2 * cos(ph, .25)), head=(1.5 * cos(ph, .12, 2) + 3, -1.5 * c, 0),
                ra=(5 - 27 * cos(ph, .04), 4, 6 + 1.5 * cos(ph, .3, 2)), la=(5 + 27 * cos(ph, .04), -4, -6 - 1.5 * cos(ph, .3, 2)),
                rl=leg(ph, .46, 38, -38, sw, li, -4), ll=leg(ph + .5, .46, 38, -38, sw, li, 4))

def correr(ph):
    sw, li = [(.40, -56), (.60, -8), (.80, 60), (.92, 48)], [(.42, 2.2), (.56, 5.2), (.72, 4.2), (.86, 3.0)]
    c = cos(ph)
    return dict(root=(-9 - 1.5 * cos(ph, .1, 2), 9 * c, 1.8 * cos(ph, .165)), pos=(.35 * cos(ph, .165), -1.1 - 1.15 * cos(ph, .165, 2), 0),
                chest=(9 + 2.2 * cos(ph, .2, 2), -24 * cos(ph, .02), -2.5 * cos(ph, .2)), head=(2.5 * cos(ph, .25, 2) + 2, -2 * c, 0),
                ra=(12 - 56 * cos(ph, .03), 12, 9 + 3 * cos(ph, 0)), la=(12 + 56 * cos(ph, .03), -12, -9 + 3 * cos(ph, 0)),
                rl=leg(ph, .33, 30, -46, sw, li, -1), ll=leg(ph + .5, .33, 30, -46, sw, li, 1))

def andar_tras(ph):
    sw, li = [(.55, 33), (.76, -4), (.93, -36)], [(.62, 1.8), (.8, 2.8), (.93, 1.2)]
    c = cos(ph)
    return dict(root=(1.5, -5 * c, 1.2 * cos(ph, .23)), pos=(.5 * cos(ph, .23), -.9 - .4 * cos(ph, .02, 2), 0),
                chest=(5, 9 * c, -1.8 * cos(ph, .25)), head=(2, 0, 0),
                ra=(6 + 15 * c, 2, 12 + 2 * cos(ph, .2, 2)), la=(6 - 15 * c, -2, -12 - 2 * cos(ph, .2, 2)),
                rl=leg(ph, .46, -32, 31, sw, li, -5), ll=leg(ph + .5, .46, -32, 31, sw, li, 5))

def andar_lado(d):                     # d = +1 para a direita dele. Mesma fase do andar: a mistura dos dois vira diagonal
    def f(ph):
        def side(q, out, inn):         # o pe de fora abre, o de dentro cruza
            q %= 1
            b = stance(q, .46, out, inn) if q <= .46 else curve(q, [(.46, inn), (.56, inn * 1.1), (.9, out * 1.1), (.9999, out)])
            h = 0 if q <= .46 else 2.4 * math.sin(math.pi * (q - .46) / .54) ** 1.3
            return b * d, h
        rb, rh = side(ph, 24, -13) if d > 0 else side(ph, 13, -24)
        lb, lh = side(ph + .5, 13, -24) if d > 0 else side(ph + .5, 24, -13)
        ra = 7 * cos(ph, .5)           # as pernas passam uma na frente da outra
        return dict(root=(0, 4 * d * cos(ph), -2.5 * d), pos=(0, -.9 - .5 * cos(ph, .02, 2), 0),
                    chest=(4, -7 * d * cos(ph), 2.5 * d), head=(1, 0, 0),
                    ra=(6 + 9 * cos(ph, .5), 3, 12 + 5 * cos(ph, .1)), la=(6 - 9 * cos(ph, .5), -3, -12 + 5 * cos(ph, .1)),
                    rl=('g', ra, rh, rb, -3), ll=('g', -ra, lh, lb, 3))
    return f

def andar_agachado(ph):
    sw, li = [(.64, -31), (.82, 8), (.95, 31)], [(.70, 2.0), (.84, 2.4), (.95, 1.0)]
    c = cos(ph)
    return dict(root=(0, 7 * c, 1.8 * cos(ph, .29)), pos=(.8 * cos(ph, .29), -4.6 - .35 * cos(ph, .04, 2), 2.6),
                chest=(29 + 1.5 * cos(ph, .1, 2), -13 * c, -3 * cos(ph, .3)), head=(4, 0, 0),
                ra=(42 - 13 * cos(ph, .05), 8, 14), la=(42 + 13 * cos(ph, .05), -8, -14),
                rl=leg(ph, .58, 28, -28, sw, li, -9), ll=leg(ph + .5, .58, 28, -28, sw, li, 9))

def parado(ph):                        # troca o peso de uma perna para a outra; os pes nao saem do lugar
    s = math.tanh(2.4 * math.sin(2 * math.pi * ph)) / math.tanh(2.4)
    l = math.tanh(2.4 * math.sin(2 * math.pi * (ph - .035))) / math.tanh(2.4)     # bracos chegam depois
    dip = .28 * cos(ph, 0, 2)          # afunda um tiquinho no meio da troca
    return dict(root=(0, 1.5 * s, 1.6 * s), pos=(1.0 * s, -.35 - dip, 0), chest=(1.5, -2.5 * s, -3.4 * s),
                head=(1 + 1.2 * cos(ph, .1, 3), 5 * math.sin(2 * math.pi * (ph + .1)), .8 * l),
                ra=(4 + 2 * l, 3, 6 + 1.6 * l), la=(3 - 2 * l, -3, -6 + 1.6 * l),
                rl=('t', 2.5, .9, 0, -9), ll=('t', -2.5, -.7, 0, 11))

def agachado(ph):
    b = math.sin(2 * math.pi * ph); l = math.sin(2 * math.pi * (ph - .08))
    return dict(root=(0, -9, 0), pos=(.35 * b, -4.7 + .2 * cos(ph, 0, 2), 2.4), chest=(30 + 1.2 * b, 6 + 3 * l, -1.5 * b), head=(3, 5 * l, 0),
                ra=(26 + 4 * l, -4, 17 + 2 * l), la=(50 - 4 * l, -12, -13 + 2 * l),
                rl=('t', 3.2, 6.8, 0, -16), ll=('t', -2.9, -2.6, 0, 10))

def girar(ph):                         # girar no lugar: passinhos
    c = cos(ph, .25)
    hr, hl = max(0, math.sin(2 * math.pi * ph)), max(0, -math.sin(2 * math.pi * ph))
    return dict(root=(0, 0, -1.6 * c), pos=(-.7 * c, -.5 - .25 * cos(ph, 0, 2), 0), chest=(3, 5 * cos(ph), 1.8 * c), head=(1, 0, 0),
                ra=(5 + 6 * c, 3, 10), la=(5 - 6 * c, -3, -10),
                rl=('g', 7 * hr, 1.9 * hr, 3, -8), ll=('g', 7 * hl, 1.9 * hl, -3, 8))

def queda(ph):                         # tenta se equilibrar: bracos abertos em circulos, pernas pedalando
    s, c = math.sin(2 * math.pi * ph), cos(ph)
    return dict(root=(-3, 2 * s, 3 * s), chest=(9 + 2 * c, 5 * c, -3 * s), head=(-16 + 3 * c, 3 * s, 2 * s),
                ra=(10 + 16 * c, 0, 98 + 17 * s), la=(10 - 16 * c, 0, -98 + 17 * s),
                rl=('f', 8 + 24 * s, 7, 1.6 + 1.2 * c, -6), ll=('f', 8 - 24 * s, -7, 1.6 - 1.2 * c, 6))

def queda_longa(ph):                   # desespero: bracos remando, pernas chutando
    s, c = math.sin(2 * math.pi * ph), cos(ph)
    return dict(root=(-13 + 3 * cos(ph, 0, 2), 5 * s, 7 * c), chest=(14 + 4 * s, 9 * c, -6 * s), head=(-14 + 6 * s, 7 * c, 5 * s),
                ra=(108 + 62 * c, 0, 34 + 42 * s), la=(108 - 62 * c, 0, -34 + 42 * s),
                rl=('f', 6 + 42 * s, 9 + 4 * c, 2.2 + 1.6 * c, -8), ll=('f', 6 - 42 * s, -9 + 4 * c, 2.2 - 1.6 * c, 8))

def boiar(ph):                         # em pe na agua: maos varrendo, pernas girando
    s, c = math.sin(2 * math.pi * ph), cos(ph)
    return dict(root=(-3, 0, 1.5 * s), pos=(0, .6 * cos(ph, .1, 2), 0), chest=(7 + 2 * cos(ph, .1, 2), 4 * s, -1.5 * s), head=(4, 0, 0),
                ra=(38 + 9 * cos(ph, 0, 2), 26 * cos(ph, .1), 48 + 12 * s), la=(38 + 9 * cos(ph, 0, 2), 26 * cos(ph, .1), -48 + 12 * s),
                rl=('f', 10 + 20 * s, 9 + 6 * c, 1.8 + 1.4 * c, -10), ll=('f', 10 - 20 * s, -9 + 6 * c, 1.8 - 1.4 * c, 10))

def nadar(ph):                         # nado de peito (o jogo ja deita o corpo): puxa, recolhe, chuta e desliza
    x = curve(ph, [(0, 174), (.12, 174), (.42, 160), (.60, 88), (.72, 105), (.86, 174)])
    z = curve(ph, [(0, 6), (.12, 12), (.28, 62), (.44, 128), (.60, 40), (.74, 8), (.88, 5)])
    k = curve(ph, [(0, 0), (.45, 0), (.68, 1), (.80, .55), (.90, 0)])                   # pernas recolhidas
    o = curve(ph, [(0, 2), (.45, 2), (.68, 14), (.79, 27), (.90, 4)])                   # abertas no chute
    ch = curve(ph, [(0, 5), (.2, -2), (.48, -13), (.74, 4), (.88, 8)])
    return dict(chest=(ch, 0, 0), head=(-ch * .6, 0, 0), ra=(x, 0, -z), la=(x, 0, z),
                rl=('f', 40 * k - 3, o, 3.4 * k, -14 * k), ll=('f', 40 * k - 3, -o, 3.4 * k, 14 * k))

def escada(ph):                        # mao direita puxa enquanto a perna esquerda empurra
    def hand(q): return curve(q, [(0, 160), (.25, 133), (.5, 102), (.62, 104), (.82, 158), (.93, 166)])
    def push(q): return curve(q, [(0, 1), (.5, 0), (.62, .15), (.88, 1.12)])
    s = math.sin(2 * math.pi * ph); c = cos(ph)
    def off(a): t = max(0, 1 - (a - 100) / 60); return t * 3.4
    rh, lh = hand(ph), hand(ph + .5); rf, lf = push(ph + .5), push(ph)
    return dict(root=(0, 0, 2.5 * c), pos=(-.4 * c, .3 * cos(ph, .1, 2), 1.0), chest=(3, -8 * c, -5 * c), head=(9, 4 * c, 0),
                ra=(rh, 4, 0), la=(lh, -4, 0), ro=(0, 1.1 * c, off(rh)), lo=(0, -1.1 * c, off(lh)),
                rl=('f', 11 + 19 * rf, 5, 4.4 * rf, -9), ll=('f', 11 + 19 * lf, -5, 4.4 * lf, 9))

def flutuar(ph):                       # voo do criativo
    s, c = math.sin(2 * math.pi * ph), cos(ph)
    return dict(root=(-2, 0, 1.2 * s), pos=(0, .8 * c, 0), chest=(4 - 1.5 * c, 2 * s, -1.2 * s), head=(2, 0, 0),
                ra=(-4 + 5 * cos(ph, .12), 0, 20 + 5 * cos(ph, .1)), la=(-4 + 5 * cos(ph, .16), 0, -20 - 5 * cos(ph, .1)),
                rl=('f', -12 + 5 * cos(ph, .2), 3, 0, -5), ll=('f', 9 + 4 * cos(ph, .3), -3, 2.2, 5))

LOOPS = {  # nome: (funcao, segundos, chaves)
    'parado': (parado, 6.0, 12), 'andar': (andar, 1.0, 16), 'correr': (correr, .7, 16), 'agachado': (agachado, 2.8, 8),
    'andar_agachado': (andar_agachado, 1.2, 14), 'andar_tras': (andar_tras, 1.0, 14), 'andar_lado_d': (andar_lado(1), 1.0, 14),
    'andar_lado_e': (andar_lado(-1), 1.0, 14), 'girar': (girar, .8, 8), 'queda': (queda, .9, 8), 'queda_longa': (queda_longa, .62, 8),
    'boiar': (boiar, 1.7, 8), 'nadar': (nadar, 1.2, 16), 'escada': (escada, 1.0, 14), 'flutuar': (flutuar, 3.2, 8)}

# ---------------------------------------------------------------- uma vez so (tempo, pose)
F = lambda a, b, up, y=0: ('f', a, b, up, y)
def T(rx=2.5, rz=.9, lx=-2.5, lz=-.7, rh=0, lh=0): return dict(rl=('t', rx, rz, rh, -9), ll=('t', lx, lz, lh, 11))
REST = dict(pos=(0, -.35, 0), chest=(1.5, 0, 0), ra=(4, 3, 6), la=(3, -3, -6), head=(1, 0, 0), **T())
def P(base=REST, **k): return {**base, **k}

SHOTS = {
    # o jogo ja tira o jogador do chao no tempo 0: o agachar acontece subindo, sem atrasar o comando
    'pulo': [
        (0, dict(pos=(0, -2.4, 1), chest=(20, 0, 0), head=(4, 0, 0), ra=(-22, 0, 12), la=(-22, 0, -12), **T(2.4, .5, -2.4, -.5))),
        (.05, dict(pos=(0, -3.6, 1.6), chest=(29, 0, 0), head=(2, 0, 0), ra=(-32, 0, 16), la=(-32, 0, -16), **T(2.4, .5, -2.4, -.5))),
        (.12, dict(root=(-2, 0, 0), pos=(0, -.4, .4), chest=(8, 0, 0), head=(-4, 0, 0), ra=(62, 0, 14), la=(56, 0, -14), rl=F(-4, 2, 0, -4), ll=F(-9, -2, 0, 4))),
        (.20, dict(root=(1, 0, 0), pos=(0, .8, 0), chest=(-6, 3, 0), head=(-6, 0, 0), ra=(148, 0, 6), la=(128, 0, -10), rl=F(-6, 2, -.5, -4), ll=F(-17, -2, -.5, 4))),
        (.34, dict(root=(-2, 0, 0), pos=(0, .6, 0), chest=(9, 5, 0), head=(-3, 0, 0), ra=(92, 0, 26), la=(66, 0, -34), rl=F(40, 5, 3.4, -6), ll=F(-14, -4, 1.8, 6))),
        (.48, dict(root=(-2, 0, 0), chest=(8, 2, 0), head=(-8, 0, 0), ra=(48, 0, 46), la=(34, 0, -50), rl=F(24, 5, 1.6, -6), ll=F(-6, -5, .8, 6))),
        (.60, dict(root=(-1, 0, 0), chest=(6, 0, 0), head=(-10, 0, 0), ra=(22, 0, 58), la=(14, 0, -60), rl=F(13, 5, .4, -6), ll=F(-4, -5, .4, 6)))],
    # correndo: passada larga no ar (perna esquerda na frente; o jogo espelha conforme o pe que empurrou)
    'pulo_correndo': [
        (0, dict(root=(-9, -6, 0), pos=(0, -1.8, 0), chest=(15, 12, 0), head=(2, 0, 0), ra=(34, 8, 10), la=(-42, -4, -12), rl=('g', -34, 0, 1, -2), ll=F(28, -2, 3, 2))),
        (.07, dict(root=(-6, -7, 0), pos=(0, -.6, 0), chest=(6, 17, 0), head=(0, 0, 0), ra=(76, 10, 10), la=(-60, -4, -16), rl=('g', -50, 1, 2, -2), ll=F(56, -2, 3.4, 2))),
        (.20, dict(root=(-5, -8, 0), pos=(0, .6, 0), chest=(5, 18, 0), head=(-4, 0, 0), ra=(94, 10, 14), la=(-66, 0, -26), rl=F(-58, 3, .4, -4), ll=F(66, -3, 2.4, 4))),
        (.36, dict(root=(-7, -6, 0), pos=(0, .5, 0), chest=(10, 14, 0), head=(-6, 0, 0), ra=(72, 6, 24), la=(-44, 0, -40), rl=F(-50, 4, 1.4, -4), ll=F(56, -3, 1.8, 4))),
        (.60, dict(root=(-6, 2, 0), pos=(0, 0, 0), chest=(9, -4, 0), head=(-8, 0, 0), ra=(16, 0, 42), la=(10, 0, -46), rl=F(-18, 3, 1.6, -4), ll=F(30, -3, .4, 4)))],
    'aterrissar': [
        (0, P(pos=(0, -1.9, .6), chest=(11, 0, 0), head=(5, 0, 0), ra=(4, 0, 34), la=(4, 0, -34), **T(3, .8, -3, -.8))),
        (.06, P(pos=(0, -3.6, 1.3), chest=(21, 0, 0), head=(9, 0, 0), ra=(-14, 0, 24), la=(-14, 0, -24), **T(3, .8, -3, -.8))),
        (.15, P(pos=(0, -1.8, .7), chest=(12, 0, 0), head=(4, 0, 0), ra=(14, 0, 15), la=(14, 0, -15), **T(3, .8, -3, -.8))),
        (.26, P(pos=(0, .15, 0), chest=(-1.5, 0, 0), head=(-2, 0, 0), ra=(11, 2, 9), la=(10, -2, -9))),
        (.40, REST)],
    # aterrissagem de heroi: afunda, a mao esquerda no chao e o braco da arma para tras; levanta olhando para a frente
    'aterrissar_pesado': [
        (0, dict(root=(-3, 0, 0), pos=(0, -2.8, 1), chest=(24, 4, 0), head=(-4, 0, 0), ra=(-20, 0, 50), la=(30, 0, -44), rl=('g', 38, 0, 6, -8), ll=('g', -38, 0, -5, 6))),
        (.07, dict(root=(-3, 6, 0), pos=(0, -6.0, 3.4), chest=(60, 14, 4), head=(-26, 0, 0), ra=(-22, 0, 46), la=(62, 0, -10), rl=('g', 57, 0, 9, -10), ll=('g', -60, 0, -6, 6))),
        (.15, dict(root=(-3, 6, 0), pos=(0, -5.3, 3.0), chest=(55, 13, 3), head=(-20, 0, 0), ra=(-30, 0, 40), la=(58, 0, -9), rl=('g', 55, 0, 9, -10), ll=('g', -57, 0, -6, 6))),
        (.36, dict(root=(-3, 6, 0), pos=(0, -5.5, 3.1), chest=(54, 12, 3), head=(6, 0, 0), ra=(-22, 0, 36), la=(57, 0, -9), rl=('g', 55, 0, 9, -10), ll=('g', -57, 0, -6, 6))),
        (.58, dict(root=(-2, 4, 0), pos=(0, -2.8, 1.5), chest=(27, 5, 1), head=(4, 0, 0), ra=(-10, 0, 20), la=(36, 0, -12), rl=('g', 34, 0, 6, -9), ll=('g', -32, 0, -4, 8))),
        (.76, P(pos=(0, 0, 0), chest=(-2.5, -1, 0), head=(-2, 0, 0), ra=(9, 2, 9), la=(9, -2, -9))),
        (.95, REST)],
    # parou de correr: derrapa de lado com o corpo para tras, passa um pouco do ponto e assenta
    'freada': [
        (0, dict(root=(4, 10, 0), pos=(0, -1.4, 0), chest=(8, -6, 0), head=(0, 0, 0), ra=(26, 0, 22), la=(20, 0, -24), rl=('g', 30, 0, 3, -6), ll=('g', -10, 0, -3, 6))),
        (.10, dict(root=(13, 26, 0), pos=(0, -2.7, 1.0), chest=(18, -12, 3), head=(2, 0, 0), ra=(58, 0, 34), la=(-24, 0, -52), rl=('g', 43, 0, 6, -10), ll=('g', 2, 0, -6, 12))),
        (.26, dict(root=(10, 22, 0), pos=(0, -2.3, .8), chest=(16, -10, 2), head=(3, 0, 0), ra=(44, 0, 28), la=(-12, 0, -42), rl=('g', 38, 0, 5, -10), ll=('g', 0, 0, -5, 12))),
        (.42, dict(root=(-4, 5, 0), pos=(0, -.7, 0), chest=(7, -3, 0), head=(3, 0, 0), ra=(-12, 2, 12), la=(-8, -2, -14), **T(2.6, -.6, -2.6, .4))),
        (.60, REST)],
    'parado_olhar': [                  # olha em volta, o tronco vai atras da cabeca
        (0, REST), (.35, P(head=(-2, 30, 1), chest=(1.5, 5, 0))), (.6, P(root=(0, 3, 1.2), pos=(.8, -.4, 0), head=(0, 44, 2), chest=(1, 12, -2))),
        (1.35, P(root=(0, 3, 1.2), pos=(.8, -.4, 0), head=(-3, 41, 2), chest=(1, 12, -2))), (1.75, P(pos=(0, -.6, 0), head=(6, -6, 0), chest=(2, 2, 0))),
        (2.05, P(root=(0, -3, -1.2), pos=(-.8, -.4, 0), head=(1, -42, -2), chest=(1, -11, 2))), (2.75, P(root=(0, -3, -1.2), pos=(-.8, -.4, 0), head=(-5, -38, -1), chest=(1, -11, 2))),
        (3.3, REST)],
    'espreguicar': [                   # ponta dos pes, bracos la em cima, um lado, o outro, e solta
        (0, REST), (.35, P(pos=(0, -1.2, .4), chest=(9, 0, 0), head=(8, 0, 0), ra=(38, 8, 4), la=(38, -8, -4))),
        (.95, P(pos=(0, .5, 0), chest=(-7, 0, 0), head=(14, 0, 0), ra=(168, 0, 7), la=(168, 0, -7), **T(2.2, .4, -2.2, -.4, .7, .7))),
        (1.45, P(pos=(-.5, .7, 0), chest=(-9, 2, 9), head=(16, 0, 5), ra=(174, 0, 9), la=(174, 0, -9), **T(2.2, .4, -2.2, -.4, .8, .8))),
        (2.0, P(pos=(.5, .7, 0), chest=(-9, -2, -9), head=(16, 0, -5), ra=(174, 0, 9), la=(174, 0, -9), **T(2.2, .4, -2.2, -.4, .8, .8))),
        (2.4, P(pos=(0, .3, 0), chest=(-5, 0, 0), head=(8, 0, 0), ra=(150, 0, -34), la=(150, 0, 34), **T(2.2, .4, -2.2, -.4, .3, .3))),
        (2.75, P(pos=(0, -1.0, .2), chest=(7, 0, 0), head=(5, 0, 0), ra=(20, 0, 26), la=(20, 0, -26))),
        (3.0, P(pos=(0, -.5, 0), chest=(3, 0, 0), ra=(-6, 0, 10), la=(-6, 0, -10))), (3.4, REST)],
}

# ---------------------------------------------------------------- chaves (bezier com a inclinacao certa: sem tranco)
def keys(times, vals, loop):
    n = len(times); V = np.array(vals, float); m = np.zeros_like(V)
    for i in range(n):
        if loop:
            a, b = (i - 1 if i else n - 2), (i + 1 if i < n - 1 else 1)
            ta, tb = times[a] - (times[-1] if not i else 0), times[b] + (times[-1] if i == n - 1 else 0)
            m[i] = (V[b] - V[a]) / (tb - ta)
        elif 0 < i < n - 1:            # poses soltas: nao passa do valor da chave nos picos
            d0, d1 = (V[i] - V[i-1]) / (times[i] - times[i-1]), (V[i+1] - V[i]) / (times[i+1] - times[i])
            m[i] = np.where(d0 * d1 > 0, 2 * d0 * d1 / np.where(d0 + d1 == 0, 1, d0 + d1), 0)
    out = []
    for i in range(n):
        l = (times[i] - times[i-1] if i else times[1]) / 3; r = (times[i+1] - times[i] if i < n - 1 else times[-1] - times[-2]) / 3
        out.append((times[i], V[i], [-l] * 3, -m[i] * l, [r] * 3, m[i] * r))
    return out

BONES = ('root', 'body', 'head', 'right_arm', 'left_arm', 'right_leg', 'left_leg')
def build(name):
    if name in LOOPS:
        f, length, n = LOOPS[name]; ts = [i / n for i in range(n + 1)]
        sol, times, loop = [solve(f(t % 1)) for t in ts], [t * length for t in ts], True
    else:
        sol, times, loop = [solve(p) for _, p in SHOTS[name]], [t for t, _ in SHOTS[name]], False
    chans = {}
    for b in BONES:
        for ch in ('rotation', 'position'):
            v = [np.array(s[b][ch], float) for s in sol]
            if ch == 'rotation':
                for i in range(1, len(v)): v[i] = v[i] - 360 * np.round((v[i] - v[i-1]) / 360)
            if max(np.abs(x).max() for x in v) > .005: chans[(b, ch)] = keys(times, v, loop)
    return times[-1], loop, chans, sol

def check(name, sol):                  # o pe de apoio acompanha o chao e ninguem afunda
    assert name in ('nadar', 'escada', 'flutuar', 'boiar', 'queda', 'queda_longa') or min(s['_low'] for s in sol) > -1.0, (name, 'pe afundado', min(s['_low'] for s in sol))
    if name in STRIDE:
        n = len(sol) - 1; px = STRIDE[name] / PX; axis, d = (0, -1 if name.endswith('_d') else 1) if 'lado' in name else (2, -1 if name == 'andar_tras' else 1)
        duty = {'correr': .33, 'andar_agachado': .58}.get(name, .46); k = int(duty * n)
        got = d * (sol[k]['_foot']['r'][axis] - sol[0]['_foot']['r'][axis]); return got, k / n * px

def main():
    m = json.load(open(FILE)); names = sys.argv[1:] or list(LOOPS) + list(SHOTS)
    groups = {g['name']: g for g in m['groups']}
    groups['root']['origin'] = [0, groups['right_leg']['origin'][1] - 12, groups['right_leg']['origin'][2]]   # nos pes, como no jogo
    uid = lambda *a: str(uuid.uuid5(uuid.NAMESPACE_OID, 'movement+/' + '/'.join(map(str, a))))
    for name in names:
        length, loop, chans, sol = build(name); r = check(name, sol)
        an = {}
        for (b, ch), ks in chans.items():
            e = an.setdefault(groups[b]['uuid'], {'name': b, 'type': 'bone', 'rotation_global': False, 'quaternion_interpolation': False, 'keyframes': []})
            for t, v, lt, lv, rt, rv in ks:
                f = lambda a: [round(float(x), 4) for x in a]
                e['keyframes'].append({'channel': ch, 'data_points': [dict(zip('xyz', (str(round(float(x), 3)) for x in v)))], 'uuid': uid(name, b, ch, t),
                                       'time': round(t, 4), 'color': -1, 'interpolation': 'bezier', 'bezier_linked': True,
                                       'bezier_left_time': f(lt), 'bezier_left_value': f(lv), 'bezier_right_time': f(rt), 'bezier_right_value': f(rv)})
        a = {'uuid': uid(name), 'name': name, 'loop': 'loop' if loop else 'once', 'override': False, 'length': length, 'snapping': 100, 'selected': False,
             'saved': False, 'scope': 0, 'anim_time_update': '', 'blend_weight': '', 'start_delay': '', 'loop_delay': '', 'animators': an}
        old = [i for i, x in enumerate(m['animations']) if x['name'] == name]
        if old: m['animations'][old[0]] = a
        else: m['animations'].append(a)
        jump = max(np.abs(np.diff([k[1] for k in ks], axis=0)).max() for (b, ch), ks in chans.items() if ch == 'rotation')
        print(f'{name:18} {length:4}s  chao {min(s["_low"] for s in sol):5.2f}  maior passo {jump:5.1f} graus', ('  pe anda %.1f px, chao %.1f px' % r) if r else '')
    json.dump(m, open(FILE, 'w'), separators=(',', ':'))

main()
