# (23/12) Animacoes da rena, feitas a partir do movimento de renas de verdade, para o Bino editar no Blockbench.
#   - passo: walk (4 tempos, quase sempre 3 patas no chao), trot (diagonais, o andar preferido da rena), run (galope com os
#     4 cascos no ar encolhidos). O casco no chao anda para tras em velocidade constante, entao nao escorrega: o jogo liga o
#     tempo da animacao a distancia andada usando STRIDE (os mesmos numeros estao em ReindeerModel.java);
#   - as pernas sao resolvidas por IK: aqui se diz onde o casco esta e o que o corpo faz, e saem os angulos de leg_* e shin_*.
#     O canal de posicao de leg_* e a escapula/quadril deslizando;
#   - escreve so as animacoes que faltam em reindeer.bbmodel e reindeer_male.bbmodel. Para REFAZER uma (perde o que foi editado
#     nela no Blockbench), passe o nome; "todas" refaz tudo.
# Uso: python3 tools/blockbench/christmas/reindeer_anims.py [todas | walk trot ...]
import json, math, os, sys, uuid
from math import sin, cos, pi

HERE = os.path.dirname(os.path.abspath(__file__))
FILES = ["reindeer.bbmodel", "reindeer_male.bbmodel"]
STRIDE = {"walk": 24, "trot": 38, "run": 58, "swim": 22}   # px andados em um ciclo

# ---------------------------------------------------------------- esqueleto (px do Blockbench; -z = frente)
BODY = (0, 17.7, 0)
NECK, HEAD, MUZZLE = (0, 19.7, -8), (0, 28.2, -8), (0, 25.2, -14.6)
#        quadril/ombro       joelho/jarrete      casco (centro da sola)
LEGS = {"fl": ((2.8, 15.2, -6), (2.93, 8.33, -5.66), (2.8, 0, -6)),
        "fr": ((-2.8, 15.2, -6), (-2.93, 8.33, -5.66), (-2.8, 0, -6)),
        "bl": ((3.4, 15.7, 6.5), (3.8, 9.8, 10.4), (3.73, -0.4, 8.2)),
        "br": ((-3.4, 15.7, 6.5), (-3.8, 9.8, 10.4), (-3.73, -0.4, 8.2))}
GLIDE = 2.6   # quanto o ombro/quadril pode deslizar para o casco alcancar o chao (escapula)

def rot(v, r):   # graus, ordem ZYX (Blockbench e Minecraft)
    x, y, z = v
    a, b, c = (math.radians(k) for k in r)
    y, z = y * cos(a) - z * sin(a), y * sin(a) + z * cos(a)
    x, z = x * cos(b) + z * sin(b), -x * sin(b) + z * cos(b)
    x, y = x * cos(c) - y * sin(c), x * sin(c) + y * cos(c)
    return (x, y, z)

def irot(v, r):   # o inverso de rot
    v = rot(v, (0, 0, -r[2])); v = rot(v, (0, -r[1], 0)); return rot(v, (-r[0], 0, 0))

add = lambda a, b: tuple(p + q for p, q in zip(a, b))
sub = lambda a, b: tuple(p - q for p, q in zip(a, b))
wrap = lambda a: (a + pi) % (2 * pi) - pi

def ik(leg, hip, hoof, stiff=1, lift=0):
    """angulos (leg_x, leg_z, shin_x) e o quanto o quadril precisou deslizar"""
    h0, k0, f0 = LEGS[leg]
    a, b, x0 = sub(k0, h0), sub(f0, k0), f0[0] - h0[0]
    la, lb = math.hypot(a[1], a[2]), math.hypot(b[1], b[2])
    d = sub(hoof, hip)
    D = math.hypot(d[1], d[2])
    # a dianteira apoiada e um pilar reto: quem absorve o sobe e desce e a escapula, nao o joelho
    R = (la + lb) * (1 if leg[0] == "f" else 0.985)
    over = D - R
    if over < 0: over = GLIDE * math.tanh(over / GLIDE) * stiff if leg[0] == "f" else -0.35 * min(lift, 3)   # traseira no ar: o joelho (escondido na coxa) dobra e encurta a perna
    k = min(GLIDE, over) / D
    slip = (0, d[1] * k, d[2] * k)
    d = sub(d, slip)
    h = math.sqrt(max(0.01, d[0] ** 2 + d[1] ** 2 - x0 ** 2))
    rz = math.atan2(d[0], -d[1]) - math.atan2(x0, h)
    D = max(abs(la - lb) + 0.05, min(la + lb, math.hypot(h, d[2])))
    to = math.atan2(d[2], -h)
    A = math.acos(max(-1, min(1, (la * la + D * D - lb * lb) / (2 * la * D))))
    s = 1 if leg[0] == "f" else -1   # joelho da frente dobra para a frente; jarrete, para tras
    pa = to + s * A
    kz, ky = la * sin(pa), la * cos(pa)
    pb = math.atan2(D * sin(to) - kz, D * cos(to) - ky)
    t1 = wrap(pa - math.atan2(a[2], a[1]))
    t2 = wrap(pb - math.atan2(b[2], b[1]) - t1)
    return math.degrees(t1) - ZERO.get(leg, (0, 0))[0], math.degrees(rz), math.degrees(t2) - ZERO.get(leg, (0, 0))[1], slip

ZERO = {}   # o modelo parado tem o joelho 2 graus para tras do reto: parada = angulo zero
ZERO.update({k: ik(k, v[0], v[2])[::2] for k, v in LEGS.items()})

REST = dict(body=(0, 0, 0), rot=(0, 0, 0), neck=(0, 0, 0), npos=(0, 0, 0), gaze=0, hy=0, hr=0, el=(0, 0, 0), er=(0, 0, 0), tail=(0, 0, 0),
            fl=(0, 0, 0), fr=(0, 0, 0), bl=(0, 0, 0), br=(0, 0, 0), fold={})

def solve(p):
    """pose -> {(osso, canal): (x, y, z)}. gaze = inclinacao da cabeca em relacao ao mundo (o pescoco e o corpo sao descontados)"""
    p = {**REST, **p}
    out = {("body", "position"): p["body"], ("body", "rotation"): p["rot"], ("neck", "rotation"): p["neck"], ("neck", "position"): p["npos"],
           ("head", "rotation"): (p["gaze"] - p["neck"][0] - p["rot"][0], p["hy"], p["hr"]),
           ("ear_l", "rotation"): p["el"], ("ear_r", "rotation"): p["er"], ("tail", "rotation"): p["tail"]}
    for leg, (h0, k0, f0) in LEGS.items():   # as pernas sao filhas do body: tudo e resolvido no espaco dele
        local = lambda v: add(irot(sub(v, add(BODY, p["body"])), p["rot"]), BODY)
        lift = 0
        for _ in range(3):   # a quina do casco inclinado nao entra no chao
            t1, rz, t2, slip = ik(leg, h0, local(add(add(f0, p[leg]), (0, lift, 0))), K(p[leg][1], (0, 1), (2, 0)), p[leg][1])
            lift = 1.2 * abs(sin(math.radians(t1 + t2 + p["rot"][0])))
        w, *f = p["fold"].get(leg, (0, 0, 0, 0, (0, 0, 0)))   # perna dobrada: (peso, leg_x em relacao ao chao, leg_z, shin_x, desvio do quadril)
        mix = lambda a, b: a + (b - a) * w
        out["leg_" + leg, "rotation"] = (mix(t1, f[0] - p["rot"][0]), 0, mix(rz, f[1]))
        out["shin_" + leg, "rotation"] = (mix(t2, f[2]), 0, 0)
        out["leg_" + leg, "position"] = tuple(mix(a, b) for a, b in zip(slip, f[3]))
    return out

def hoof_at(o, leg):   # onde a sola fica no mundo com os canais "o" (o caminho inverso do solve)
    h0, k0, f0 = LEGS[leg]
    g = lambda b, c: o.get((b, c), (0, 0, 0))
    v = add(rot(sub(f0, k0), g("shin_" + leg, "rotation")), sub(k0, h0))
    v = add(add(rot(v, g("leg_" + leg, "rotation")), h0), g("leg_" + leg, "position"))
    return add(add(rot(sub(v, BODY), g("body", "rotation")), BODY), g("body", "position"))

def check():
    """casco apoiado fica no lugar pedido, ja com as chaves reduzidas (ate 1 px)"""
    worst = {}
    for n in STRIDE:
        T, (fn, L, *_) = tracks(n), ANIMS[n]
        for i in range(60):
            p, o = fn(i / 60), {k: sample(ks, L * i / 60) for k, ks in T.items()}
            for leg in LEGS:
                if n != "swim" and p[leg][1] == 0:
                    h = sub(hoof_at(o, leg), add(LEGS[leg][2], p[leg]))
                    worst[n] = max(worst.get(n, 0), abs(h[2]), abs(h[0]), -h[1])
    print("erro maximo do casco no chao (px):", {k: round(v, 2) for k, v in worst.items()})
    assert max(worst.values()) < 1

def muzzle(p):   # ponta do focinho no mundo, para conferir a altura
    p = {**REST, **p}
    v = add(rot(sub(MUZZLE, HEAD), (40 + p["gaze"] - p["neck"][0] - p["rot"][0], p["hy"], p["hr"])), sub(HEAD, NECK))
    v = add(add(rot(v, add((-40, 0, 0), p["neck"])), sub(NECK, BODY)), p["npos"])
    return add(add(rot(v, p["rot"]), BODY), p["body"])

# ---------------------------------------------------------------- curvas
def K(t, *keys):
    """passa pelos valores de keys = (tempo, valor) sem ultrapassar nenhum (cubica monotona); valor pode ser numero ou tupla"""
    if isinstance(keys[0][1], tuple): return tuple(K(t, *[(k, v[i]) for k, v in keys]) for i in range(len(keys[0][1])))
    if t <= keys[0][0]: return keys[0][1]
    if t >= keys[-1][0]: return keys[-1][1]
    X, Y = [k[0] for k in keys], [k[1] for k in keys]
    s = [(Y[i + 1] - Y[i]) / (X[i + 1] - X[i]) for i in range(len(X) - 1)]
    m = [0] + [0 if s[i - 1] * s[i] <= 0 else 2 * s[i - 1] * s[i] / (s[i - 1] + s[i]) for i in range(1, len(s))] + [0]
    i = max(j for j in range(len(s)) if X[j] <= t)
    h = X[i + 1] - X[i]; u = (t - X[i]) / h
    return ((2 * u ** 3 - 3 * u * u + 1) * Y[i] + (u ** 3 - 2 * u * u + u) * h * m[i] + (3 * u * u - 2 * u ** 3) * Y[i + 1] + (u ** 3 - u * u) * h * m[i + 1])

wave = lambda t, peak=0.0: cos(2 * pi * (t - peak))   # t em ciclos; maximo em "peak"
def flick(t, at, v, d=0.22):   # tremida rapida de orelha/cauda: vai em 1/3 do tempo, volta com um rebote
    return K(t, (at, 0), (at + d * 0.3, v), (at + d * 0.65, -v * 0.25), (at + d, 0))

def hoof(c, duty, sweep, lift, center=0.0, reach=0.6, peak=0.42):
    """casco num passo; c = 0 quando ele toca o chao. No chao: reto e em velocidade constante"""
    c %= 1
    if c < duty: return (0, 0, center - sweep / 2 + sweep * c / duty)
    u = (c - duty) / (1 - duty)
    v = sweep / duty * (1 - duty) * reach   # sai e chega com a velocidade do chao: o casco recua antes de tocar
    z = (2 * u ** 3 - 3 * u * u + 1) * sweep / 2 + (u ** 3 - 2 * u * u + u) * v - (3 * u * u - 2 * u ** 3) * sweep / 2 + (u ** 3 - u * u) * v
    return (0, lift * K(u, (0, 0), (peak, 1), (1, 0)), center + z)

# ---------------------------------------------------------------- passos (t de 0 a 1 = um ciclo)
def walk(t):
    # sequencia traseira -> dianteira do mesmo lado, em 4 tempos
    s, d = STRIDE["walk"], 0.63
    ph = {"bl": 0, "fl": 0.29, "br": 0.5, "fr": 0.79}
    f = {k: hoof(t - v, d, s * d, 3.2 if k[0] == "f" else 2.4, 0.6 if k[0] == "f" else -0.6) for k, v in ph.items()}
    nod = wave(2 * t, 0.05)   # a cabeca desce quando cada dianteira recebe o peso
    return dict(f, body=(0.45 * wave(t, 0.3), -0.75 + 0.3 * wave(2 * t, 0.62), 0), rot=(0.9 * wave(2 * t, 0.2), 1.6 * wave(t, 0.02), 1.5 * wave(t, 0.06)),
                neck=(-13 + 3.2 * nod, -1.4 * wave(t, 0.02), -1.0 * wave(t, 0.06)), gaze=-3 + 1.2 * nod, hy=-0.6 * wave(t, 0.02), hr=-0.6 * wave(t, 0.06),
                el=(0, 0, -4 + 2.5 * nod), er=(0, 0, 4 - 2.5 * nod), tail=(2 * wave(2 * t, 0.3), 6 * wave(t, 0.1), 0))

def trot(t):
    # diagonais juntas, com um instante no ar entre elas; cabeca firme, nariz a frente e galhada para tras
    s, d = STRIDE["trot"], 0.42
    ph = {"bl": 0, "fr": 0.03, "br": 0.5, "fl": 0.53}
    f = {k: hoof(t - v, d, s * d, 5.2 if k[0] == "f" else 4.0, 0.2 if k[0] == "f" else -1.2, 0.45) for k, v in ph.items()}
    b = wave(2 * t, 0.94)   # mais alto no ar, mais baixo no meio do apoio
    return dict(f, body=(0, -0.7 + 0.95 * b, 0), rot=(1 + 0.8 * wave(2 * t, 0.7), 1.2 * wave(t, 0.0), 1.2 * wave(t, 0.23)),
                neck=(-6 - 2.2 * wave(2 * t, 0.02), -1.1 * wave(t), 0), gaze=5 - 0.8 * b, hr=-1.0 * wave(t, 0.23),
                el=(0, 0, -9 - 3 * wave(2 * t, 0.05)), er=(0, 0, 9 + 3 * wave(2 * t, 0.05)), tail=(-22 + 7 * wave(2 * t, 0.12), 4 * wave(t), 0))

def run(t):
    # galope: traseiras, depois dianteiras, e um voo com as pernas recolhidas embaixo do corpo
    s, d = STRIDE["run"], 0.27
    ph = {"bl": 0, "br": 0.11, "fr": 0.42, "fl": 0.54}
    f = {k: hoof(t - v, d, s * d, 6.0 if k[0] == "f" else 5.0, 1.0 if k[0] == "f" else -3.6, 0.4, 0.45) for k, v in ph.items()}
    p = wave(t, 0.3)
    return dict(f, body=(0, -0.6 + 1.5 * wave(t, 0.93), 0.7 * wave(t, 0.62)), rot=(6.5 * p, 1.2 * wave(t, 0.05), 1.6 * wave(t, 0.05)),
                neck=(-17 - 8 * wave(t, 0.36), 0, 0), gaze=2 + 3.5 * wave(t, 0.4), hr=-1.6 * wave(t, 0.05),
                el=(0, 0, -20 - 4 * wave(t, 0.4)), er=(0, 0, 20 + 4 * wave(t, 0.4)), tail=(-34 + 12 * wave(t, 0.55), 0, 0))

def swim(t):
    # nado: trote dentro da agua, patas remando fundo, so as costas, o pescoco e a cabeca para fora
    ph = {"bl": 0, "fr": 0.05, "br": 0.5, "fl": 0.55}
    f = {}
    for k, v in ph.items():
        x, y, z = hoof(t - v, 0.5, 15, 7.5 if k[0] == "f" else 6, -1, 0.5)
        f[k] = (0, y + 0.8, z)
    return dict(f, body=(0, 0.35 * wave(2 * t, 0.2), 0), rot=(5 + 1.2 * wave(2 * t, 0.4), 1.5 * wave(t), 2.2 * wave(t, 0.2)),
                neck=(4 + 2 * wave(2 * t, 0.3), -1.5 * wave(t), -1.5 * wave(t, 0.2)), gaze=10, hr=-0.7 * wave(t, 0.2),
                el=(0, 0, -14), er=(0, 0, 14), tail=(-26 + 4 * wave(2 * t), 0, 0))

# ---------------------------------------------------------------- parada (t em segundos daqui para baixo)
def idle(t):
    # respira, troca o peso de lado, descansa uma traseira na ponta do casco, olha em volta em golpes curtos, orelhas soltas
    br = wave(t / 3, 0.4)
    sh = K(t, (0, 0), (1.6, 0), (3.0, 1), (7.2, 1), (8.4, 0), (12, 0))   # peso vai para a esquerda e a traseira direita descansa
    look = K(t, (0, 0), (2.2, 0), (2.55, 13), (4.6, 12), (4.95, -4), (6.6, -5), (7.0, 0), (9.6, 0), (9.9, -9), (11.0, -9), (11.5, 0), (12, 0))
    low = K(t, (0, 0), (4.8, 0), (5.6, 1), (6.8, 1), (7.6, 0), (12, 0))
    ys, zs = sum(flick(t, a, v) for a, v in ((1.0, 18), (1.25, 14), (8.7, 20))), sum(flick(t, a, v) for a, v in ((3.4, 18), (10.3, 16), (10.55, 14)))
    wag = sum(flick(t, a, 22, 0.18) for a in (3.9, 4.08, 4.26, 9.0, 9.18))
    return dict(body=(0.75 * sh, -0.18 - 0.22 * sh + 0.14 * br, 0), rot=(0.25 * br, 0, -1.7 * sh), br=(0.3 * sh, 1.1 * sh, -1.6 * sh),
                neck=(-3 - 11 * low + 0.8 * br, look * 0.45, 1.0 * sh), gaze=-1 - 5 * low + 0.5 * br, hy=look * 0.55, hr=0.7 * sh - look * 0.12,
                el=(0, look * 0.8, 2 + ys), er=(0, look * 0.8, -2 - zs), tail=(-6 * (abs(wag) > 0.5), wag, 0))

GRAZE = dict(body=(0, -1.5, -0.7), rot=(-7.5, 0, 0), neck=(-112, 0, 0), npos=(0, -1.1, -0.6), gaze=-62, fl=(0.4, 0, -4.2), fr=(-0.4, 0, 1.6),
             el=(0, 0, -6), er=(0, 0, 6), tail=(4, 0, 0))

def blend(a, b, w):
    a, b = {**REST, **a}, {**REST, **b}
    f = lambda p, q: tuple(x + (y - x) * w for x, y in zip(p, q)) if isinstance(p, tuple) else p + (q - p) * w
    return {k: f(a[k], b[k]) for k in REST if k != "fold"}

def head_down(t):
    # abre as dianteiras para alcancar: a da frente da um passo curto, o pescoco desce e o focinho chega por ultimo
    p = blend({}, GRAZE, K(t, (0, 0), (0.8, 1)))
    st = K(t, (0.05, 0), (0.5, 1))
    p.update(fl=(0.4 * st, 1.8 * sin(pi * st), -4.2 * st), neck=(K(t, (0, 0), (0.7, -115), (0.8, -112)), 0, 0), gaze=K(t, (0, 0), (0.25, -10), (0.8, -62)))
    return p

def head_up(t):
    p = blend(GRAZE, {}, K(t, (0, 0), (0.7, 1)))
    st = K(t, (0.2, 1), (0.6, 0))
    p.update(fl=(0.4 * st, 1.5 * sin(pi * st), -4.2 * st), neck=(K(t, (0, -112), (0.5, 3), (0.7, 0)), 0, 0), gaze=K(t, (0, -62), (0.45, 3), (0.7, 0)))
    return p

def chew(t):
    # soma por cima do head_down: morde e arranca puxando para o lado e para tras, depois mastiga em circulo
    pull = lambda a, s: (K(t, (a, 0), (a + 0.14, -2.5), (a + 0.3, 6), (a + 0.55, 0)), s * K(t, (a + 0.1, 0), (a + 0.3, 1), (a + 0.6, 0)))
    b = [pull(0.0, 1), pull(0.75, -1), pull(1.5, 1)]
    up, side = sum(x[0] for x in b), sum(x[1] for x in b)
    ch = K(t, (2.05, 0), (2.25, 1), (3.35, 1), (3.6, 0))
    c = 2 * pi * (t - 2.05) / 0.42
    return dict(neck=(up * 0.8, 4 * side + K(t, (0, 0), (0.6, 0), (1.4, 7), (2.2, 7), (3.4, 0)), 0), gaze=up * 1.3 + ch * (2.2 + 1.6 * sin(c)),
                hy=5 * side, hr=5 * side + ch * 3.0 * cos(c), el=(0, 0, flick(t, 1.1, 20) + 2 * ch * sin(c)), er=(0, 0, -flick(t, 2.9, 22) - 2 * ch * sin(c)),
                tail=(0, flick(t, 0.5, 20, 0.2) + flick(t, 0.7, 18, 0.2), 0))

STROKE = 0.6
def paw(t):
    # cavar a neve (soma por cima do head_down): 3 patadas com uma dianteira, 3 com a outra; a cabeca sobe e olha o buraco
    p = dict(blend(GRAZE, {}, 0)); half = 2.1
    leg, other, s = ("fl", "fr", 1) if t < half else ("fr", "fl", -1)
    u = t % half
    on = K(u, (0, 0), (0.18, 1), (3 * STROKE - 0.12, 1), (half - 0.1, 0))
    c = u / STROKE if u < 3 * STROKE else 0
    c -= int(c)
    # patada: sobe dobrada, estica a frente, crava e puxa a neve para tras rente ao chao
    dig = (0, K(c, (0, 0), (0.3, 5.6), (0.52, 2.2), (0.62, 0), (0.88, 0), (1, 0)), K(c, (0, 0), (0.3, -2.5), (0.55, -5.8), (0.62, -5.4), (0.92, 1.2), (1, 0)))
    y = K(t, (0, 0), (0.5, 1), (3.8, 1), (4.2, 0))
    p[leg] = add(p[leg], dig)
    hit = K(c, (0, 0), (0.3, -0.35), (0.7, 0.5), (1, 0)) * on
    p.update(body=(-0.9 * s * on, -1.5 + 0.3 * y - 0.3 * hit, -0.7 + 0.8 * y + 0.7 * hit), rot=(-7.5 + 3 * y - 1.0 * hit, 0, 1.6 * s * on),
             neck=(-112 + 40 * y - 4 * hit, 3 * s * on, 0), npos=(0, -1.1 * (1 - y), -0.6 * (1 - y)), gaze=-62 + 24 * y - 3 * hit, hy=3 * s * on,
             el=(0, 0, -6 + 20 * y), er=(0, 0, 6 - 20 * y))
    return p

# deitada como todo ruminante: ajoelha na frente, a garupa desce depois; as patas ficam dobradas embaixo do corpo
def fall(k):
    """k de 0 (em pe) a 1 (deitada); em 0.46 esta de joelhos, com a garupa ainda no alto"""
    hk, side = K(k, (0.46, 0), (0.92, 1)), K(k, (0.6, 0), (0.95, 1))
    yf = K(k, (0.05, 0), (0.46, -6.6), (0.6, -6.9), (0.97, -10.4))   # altura na linha dos ombros e do quadril
    yb = K(k, (0.1, 0), (0.42, -0.6), (0.92, -10.4))
    pitch = math.degrees(math.atan2(yf - yb, 14))
    def F(s, d):   # dianteira: joelho no chao com a canela para tras; no fim, dobrada embaixo do peito
        return (K(k, (0.06 + d, 0), (0.42 + d, 1)), K(k, (0.1, 24), (0.46, 12), (0.6, 14), (0.97, 80)), -3 * s, K(k, (0.1, -60), (0.46, -100), (0.6, -102), (0.97, -164)), (0.9 * s * hk, 0.4 * hk, 0.8 * hk))
    H = lambda s, lz: (hk, -36, lz, 114, (1.2 * s, 0, -3.2))   # traseira: coxa ao lado do corpo, casco apontando para a frente
    return dict(body=(0.5 * side, (yf + yb) / 2, K(k, (0, 0), (0.4, -1.0), (1, 0))), rot=(pitch, 0, -2.5 * side),
                fold={"fl": F(1, 0), "fr": F(-1, 0.06), "bl": H(1, 7), "br": H(-1, -3)},
                neck=(K(k, (0, 0), (0.3, -24), (0.6, -12), (0.85, 6), (1, -6)) - pitch * 0.4, 0, 0), gaze=K(k, (0, 0), (0.3, -18), (0.7, 2), (1, -4)),
                el=(0, 0, K(k, (0, 0), (0.4, 12), (1, -8))), er=(0, 0, -K(k, (0, 0), (0.4, 12), (1, -8))), tail=(K(k, (0, 0), (0.7, -14), (1, 10)), 0, 0))

lie_down = lambda t: fall(K(t, (0, 0), (0.95, 0.46), (1.25, 0.5), (2.2, 1)))
def stand_up(t):
    # o contrario: garupa primeiro, um instante de joelhos, depois as dianteiras; termina erguendo a cabeca
    p = fall(K(t, (0, 1), (0.6, 0.47), (0.78, 0.43), (1.25, 0.03), (1.4, 0)))
    up = K(t, (0.8, 0), (1.15, 1), (1.4, 0))
    p["neck"] = (p["neck"][0] + 7 * up, 0, 0)
    return p

def breathe(t):
    # deitada (soma por cima do lie_down): respira fundo, rumina e vira a cabeca de vez em quando
    br = wave(t / 4, 0.4)
    ch = K(t, (0.4, 0), (0.8, 1), (5.6, 1), (6.2, 0), (7.4, 0), (7.8, 1), (11.2, 1), (11.8, 0))
    gulp = K(t, (6.2, 0), (6.5, 1), (6.8, 0.2), (7.2, 0))
    c = 2 * pi * t / 0.75
    look = K(t, (0, 0), (3, 0), (3.6, 16), (6.2, 15), (6.9, 0), (8.6, 0), (9.2, -9), (11.0, -8), (12, 0))
    return dict(body=(0, 0.28 * br + 0.28 * wave(0, 0.4) * -1, 0), rot=(0.4 * (br - wave(0, 0.4)), 0, 0), neck=(1.4 * (br - wave(0, 0.4)) + 5 * gulp, look * 0.4, 0),
                gaze=ch * (1.4 + 1.4 * sin(c)) + 3 * gulp, hy=look * 0.6 + ch * 1.2 * cos(c), hr=ch * 2.6 * cos(c),
                el=(0, 0, flick(t, 2.4, 18) + flick(t, 8.0, 20)), er=(0, 0, -flick(t, 5.0, 18) - flick(t, 8.3, 16)), only=("body", "neck", "head", "ear_l", "ear_r"))

# ---------------------------------------------------------------- alerta
ALERT = dict(body=(0, 0.0, 0.7), rot=(1.6, 0, 0), neck=(17, 0, 0), gaze=3, el=(-10, 14, 36), er=(-10, -14, -36), tail=(-48, 0, 0))
def alert_in(t):
    p = blend({}, ALERT, K(t, (0, 0), (0.3, 1)))
    p.update(neck=(K(t, (0, 0), (0.2, 21), (0.35, 17)), 0, 0), body=(0, K(t, (0, 0), (0.12, -0.7), (0.3, 0)), K(t, (0, 0), (0.25, 0.7))))
    return p
def alert_out(t):
    p = blend(ALERT, {}, K(t, (0, 0), (0.6, 1)))
    p["el"] = tuple(K(t, (0, v), (0.15, v), (0.6, 0)) for v in ALERT["el"])
    return p
def alert_look(t):
    # soma por cima do alert_in: congelada, vira a cabeca em golpes secos, orelhas giram cada uma para um lado, bate a pata
    look = K(t, (0, 0), (0.6, 0), (0.78, 15), (1.7, 16), (1.95, -13), (3.0, -12), (3.2, 0), (4, 0))
    st = (0, K(t, (1.1, 0), (1.35, 4.6), (1.42, 4.6), (1.52, 0)), K(t, (1.1, 0), (1.35, -1.6), (1.52, -0.6), (1.9, 0)))
    imp = K(t, (1.5, 0), (1.56, 1), (1.8, 0))
    return dict(ALERT, fl=st, body=(-0.35 * K(t, (1.0, 0), (1.2, 1), (1.6, 0)), -0.2 * imp, 0.7), neck=(17 - 1.5 * imp, look * 0.3, 0), hy=look * 0.7, gaze=3 + 0.6 * wave(t / 2, 0),
                el=(-10, 14 + K(t, (0, 0), (0.4, 0), (0.55, -40), (1.3, -40), (1.5, 0), (4, 0)), 36), er=(-10, -14 + K(t, (0, 0), (2.2, 0), (2.35, 45), (3.3, 45), (3.5, 0)), -36 ))

def shake(t):
    # chacoalha: comeca na cabeca, desce pelo pescoco e chega na garupa; patas abertas
    amp = lambda d: K(t, (d, 0), (d + 0.14, 1), (0.62 + d, 0.8), (0.85 + d * 0.6, 0))
    w = lambda d: sin(2 * pi * 5.5 * (t - d)) * amp(d)
    br = K(t, (0, 0), (0.12, 1), (0.8, 1), (1, 0))
    return dict(body=(0.5 * w(0.1), -0.9 * br, 0), rot=(0, 2.5 * w(0.13), 10 * w(0.1)), neck=(-16 * br, 9 * w(0.03), 12 * w(0.04)), gaze=-12 * br, hy=-6 * w(0), hr=17 * w(0),
                el=(0, 0, -10 * br + 26 * w(0.05)), er=(0, 0, 10 * br + 26 * w(0.05)), tail=(-15 * br, 30 * w(0.14), 0), fl=(0.9 * br, 0, 0), fr=(-0.9 * br, 0, 0), bl=(0.8 * br, 0, 0), br=(-0.8 * br, 0, 0))

def nuzzle(t):
    # estica o pescoco, cheira, e esfrega o focinho subindo e descendo
    on = K(t, (0, 0), (0.5, 1), (1.5, 1), (2, 0))
    rub = K(t, (0.5, 0), (0.75, 1), (1.02, -1), (1.3, 1), (1.6, 0))
    return dict(body=(0, -0.35 * on, -1.5 * on), rot=(-2 * on, 0, 0), neck=(-34 * on + 6 * rub, 5 * rub, 0), npos=(0, 0, -0.5 * on), gaze=6 * on + 9 * rub, hy=5 * on, hr=16 * on + 7 * rub,
                el=(0, 0, -16 * on), er=(0, 0, 16 * on + flick(t, 1.0, 10)), tail=(-8 * on, flick(t, 0.6, 18) + flick(t, 0.82, 18) + flick(t, 1.04, 16), 0), fr=(0, 1.2 * sin(pi * K(t, (0.1, 0), (0.4, 1), (1.6, 1), (1.9, 0))), -2.4 * on))

def spar(t):
    # briga de machos, 4 s: encara de cabeca baixa e cava o chao, recua, da o bote (batida em 1,3 s), empurra torcendo,
    # se solta, empina e bate de novo mais forte (2,75 s), arranca a galhada (3,2 s) e termina de cabeca erguida, bufando.
    # Os tempos das batidas sao os mesmos de ReindeerEntity.sparTick (ticks 26, 55 e 64)
    on = K(t, (0, 0), (0.3, 1), (2.2, 1), (2.45, 0.55), (2.7, 1), (3.3, 1), (3.55, 0))
    z = K(t, (0, 0), (0.3, 0.8), (0.9, 1.5), (1.14, 4.6), (1.3, -2.6), (1.42, -0.8), (1.6, -2.8), (1.85, -0.6), (2.1, -2.8), (2.3, 1.5), (2.56, 4.8), (2.75, -3.6), (2.88, -1.2), (3.1, -3.4), (3.35, 2.2), (3.7, 1), (4, 0))
    a = K(t, (0, 0), (0.3, -4), (1.0, -5), (1.14, -8), (1.22, 7), (1.32, -8), (2.2, -6), (2.34, -3), (2.58, 19), (2.75, -10), (3.2, -6), (3.45, 3), (3.8, 2), (4, 0))
    hit = K(t, (1.28, 0), (1.33, 1), (1.5, 0)) + 1.4 * K(t, (2.73, 0), (2.78, 1), (3.0, 0)) + 0.6 * K(t, (3.18, 0), (3.22, 1), (3.35, 0))
    tw = K(t, (1.32, 0), (1.5, 1), (1.72, -1), (1.92, 0.9), (2.12, -0.7), (2.25, 0), (2.77, 0), (2.88, 1.5), (3.02, -1.5), (3.16, 1.2), (3.3, 0))
    sway = K(t, (0.2, 0), (0.45, 1), (0.75, -1), (1.05, 0))
    proud = K(t, (3.35, 0), (3.6, 1), (3.8, 0.9), (4, 0))
    huff = proud * sin(2 * pi * (t - 3.4) / 0.2)
    low = 1.4 * on * (1 - K(t, (1.14, 0), (1.22, 1), (1.32, 0))) + 0.9 * hit
    r = (a, 3 * tw, 3.5 * tw)
    c = max(0, t - 0.28) / 0.42   # duas patadas no chao, com raiva
    c = c - int(c) if c < 2 else 0
    leap = K(t, (1.12, 0), (1.2, 1), (1.3, 0))
    F = lambda s, x: (s * 1.0 * on, 2.4 * leap, x * on - 2.5 * leap)
    p = dict(fl=F(1, -2.2), fr=F(-1, 1.0), bl=(0.9 * on, 0, 2.6 * on), br=(-0.9 * on, 0, 0.8 * on))
    p["fl"] = add(p["fl"], (0, K(c, (0, 0), (0.36, 4.4), (0.6, 0), (1, 0)), K(c, (0, 0), (0.36, -2), (0.6, -3), (0.86, 2.2), (1, 0))))
    rear = K(t, (2.36, 0), (2.5, 1), (2.66, 1), (2.75, 0))   # empinada curta antes da segunda batida
    fold = {k: (rear, ang, 0, shin, (0, 0, 0)) for k, ang, shin in (("fl", 52, -78), ("fr", 40, -92))}
    return dict(p, body=add(pivot((0, 15.7, 6.5), (a * rear, 0, 0)), (0.8 * tw - 0.4 * sway, -low, z)), rot=r, fold=fold,
                neck=(-66 * on + 13 * proud + 8 * hit - 4 * abs(tw) + huff, 7 * tw + 6 * sway, 4 * tw), gaze=-66 * on + 8 * proud - 8 * hit + 2 * huff, hy=8 * tw + 6 * sway, hr=19 * tw + 7 * sway,
                el=(0, 0, -34 * on - 10 * proud), er=(0, 0, 34 * on + 10 * proud), tail=(-46 * K(t, (0, 0), (0.3, 1), (3.7, 1), (4, 0)), 14 * tw, 0))

def pivot(p, r):   # gira o corpo em volta do ponto p (e nao do meio dele)
    return sub(sub(p, BODY), rot(sub(p, BODY), r))

def discovery(t):
    # Rudolph: empina apoiado nas traseiras, rema com as dianteiras, desce amortecendo e termina de peito aberto
    a = K(t, (0, 0), (0.22, -5), (0.7, 36), (1.02, 34), (1.36, -4), (1.6, 0))
    air = K(t, (0.24, 0), (0.42, 1), (1.1, 1), (1.34, 0))
    sq = K(t, (0, 0), (0.22, 1), (0.5, 0), (1.05, 0.1), (1.3, 0), (1.42, 1), (1.75, 0))
    r = (a, 0, 0)
    c = 2 * pi * (t - 0.4) / 0.5
    F = lambda s: (air, 36 + a * 0.35 + 13 * sin(c + s), 0, -72 - 22 * cos(c + s), (0, 0, 0))
    proud = K(t, (1.4, 0), (1.85, 1), (2.6, 1), (3, 0))
    nod = K(t, (1.8, 0), (1.98, 1), (2.14, 0), (2.32, 1), (2.5, 0))
    return dict(body=add(pivot((0, 15.7, 6.5), r), (0, -2.2 * sq, -0.8 * K(t, (0.2, 0), (0.7, 1), (1.3, 0)))), rot=r, fold={"fl": F(0), "fr": F(pi)},
                neck=(K(t, (0, 0), (0.22, -14), (0.7, 6), (1.36, -10), (1.85, 12), (2.6, 12), (3, 0)) - 13 * nod, 0, 0), gaze=K(t, (0, 0), (0.22, -8), (0.7, 14), (1.36, -8), (1.85, 7), (2.6, 7), (3, 0)) - 14 * nod,
                hr=4 * sin(c) * air, el=(0, 0, K(t, (0, 0), (0.5, 30), (1.3, 10), (1.8, 34), (2.6, 34), (3, 0))), er=(0, 0, -K(t, (0, 0), (0.5, 30), (1.3, 10), (1.8, 34), (2.6, 34), (3, 0))),
                tail=(-46 * K(t, (0.2, 0), (0.6, 1), (2.6, 0.8), (3, 0)), 0, 0))

# ---------------------------------------------------------------- atrelada ao treno
def head_toss(t):
    n = K(t, (0, 0), (0.14, -9), (0.34, 19), (0.52, -13), (0.72, 5), (1, 0))
    r = K(t, (0.1, 0), (0.3, 1), (0.48, -1), (0.66, 0.5), (0.9, 0))
    return dict(body=(0, 0.02 * n, -0.03 * n), rot=(0.06 * n, 0, 0), neck=(n, 5 * r, 0), gaze=1.1 * n, hy=6 * r, hr=13 * r, el=(0, 0, 0.9 * n - 12 * r), er=(0, 0, -0.9 * n - 12 * r), tail=(0, flick(t, 0.4, 20), 0))

def stomp(t):
    y = K(t, (0, 0), (0.26, 5.4), (0.33, 5.4), (0.42, 0), (0.8, 0))
    imp = K(t, (0.4, 0), (0.46, 1), (0.7, 0)); w = K(t, (0, 0), (0.22, 1), (0.45, 0.2), (0.8, 0))
    return dict(fl=(0, y, K(t, (0, 0), (0.28, -2.4), (0.42, -1.4), (0.8, 0))), body=(-0.7 * w, 0.15 * w - 0.45 * imp, 0.4 * w), rot=(0.8 * w - 0.8 * imp, 0, 1.4 * w), neck=(4 * w - 5 * imp, 0, 0), gaze=2 * w - 4 * imp,
                el=(0, 0, 12 * w), er=(0, 0, -12 * w), tail=(-14 * w, 0, 0))

def look(t):
    y = K(t, (0, 0), (0.12, 0), (0.5, 34), (1.6, 33), (2.0, -13), (2.55, -12), (3, 0)); e = K(t, (0, 0), (0.3, 1), (2.5, 1), (3, 0))
    return dict(rot=(0, 0.04 * y, 0), neck=(5 * e, y * 0.6, 0), gaze=3 * e, hy=y * 0.4, hr=-0.12 * y, el=(0, 12 * e, 18 * e + flick(t, 1.1, 16)), er=(0, -12 * e, -18 * e))

def fly(t):   # t em ciclos
    # galope no ar: estica tudo, recolhe tudo, com o corpo subindo quando as traseiras empurram
    F = lambda p: (1, 24 + 32 * wave(t, p), 0, -58 + 42 * wave(t, p - 0.12), (0, 0, -0.5))
    H = lambda p: (1, -14 - 32 * wave(t, p), 0, 26 - 24 * wave(t, p + 0.1), (0, 0, 0))
    return dict(fold={"fl": F(0.0), "fr": F(0.1), "bl": H(0.02), "br": H(0.1)}, body=(0, 0.8 * wave(t, 0.2), 0), rot=(4 + 4.5 * wave(t, 0.92), 0, 0.8 * wave(t)),
                neck=(-13 - 6 * wave(t, 0.02), 0, 0), gaze=4 + 2.5 * wave(t, 0.98), hr=-0.8 * wave(t), el=(0, 0, -20 - 4 * wave(t, 0.1)), er=(0, 0, 20 + 4 * wave(t, 0.1)), tail=(-32 + 9 * wave(t, 0.3), 0, 0))

def hover(t):   # t em ciclos
    F = lambda p: (1, 24 + 13 * wave(t, p), 0, -46 + 24 * wave(t, p - 0.16), (0, 0, 0))
    H = lambda p: (1, -8 + 10 * wave(t, p), 0, 22 + 13 * wave(t, p + 0.18), (0, 0, 0))
    return dict(fold={"fl": F(0), "fr": F(0.5), "bl": H(0.55), "br": H(0.05)}, body=(0.3 * wave(t, 0.1), 0.75 * wave(t, 0.45), 0), rot=(3 + 1.3 * wave(t, 0.3), 0, 1.6 * wave(t, 0.1)),
                neck=(-2 - 2.2 * wave(t, 0.5), 3 * wave(t, 0.2), 0), gaze=-3 + 1.2 * wave(t, 0.6), hy=4 * wave(t, 0.25), hr=-1.3 * wave(t, 0.1), el=(0, 0, 6 * wave(2 * t)), er=(0, 0, -6 * wave(2 * t, 0.3)), tail=(-18 + 6 * wave(t, 0.6), 5 * wave(t), 0))

def takeoff(t):
    # agacha, a frente sobe primeiro, as traseiras empurram o chao e o corpo estica; o voo (fly) entra por cima no fim
    sq = K(t, (0, 0), (0.24, 1), (0.44, 0), (1, 0))
    r = (K(t, (0, 0), (0.22, -5), (0.5, 20), (1, 7)), 0, 0)
    fa, ha = K(t, (0.24, 0), (0.42, 1), (1, 1)), K(t, (0.4, 0), (0.6, 1), (1, 1))
    up = K(t, (0.24, 0), (0.55, 3.2), (1, 0.4))
    F = lambda d: (fa, K(t, (0.24, 10), (0.5 + d, 48), (1, 38)), 0, K(t, (0.24, -20), (0.45 + d, -88), (1, -62)), (0, 0, 0))
    H = lambda d: (ha, K(t, (0.4, -20), (0.6 + d, -44), (1, -24)), 0, K(t, (0.4, 0), (0.6 + d, 4), (1, 30)), (0, 0, 0))
    return dict(body=(0, -3.2 * sq + up, 0.8 * sq - 1.2 * (fa - K(t, (0.5, 0), (1, 1)))), rot=r, fold={"fl": F(0), "fr": F(0.06), "bl": H(0), "br": H(0.05)},
                neck=(K(t, (0, 0), (0.22, -18), (0.5, 8), (1, -10)), 0, 0), gaze=K(t, (0, 0), (0.22, -6), (0.5, 14), (1, 4)), el=(0, 0, K(t, (0, 0), (0.3, 10), (0.6, -22), (1, -18))),
                er=(0, 0, -K(t, (0, 0), (0.3, 10), (0.6, -22), (1, -18))), tail=(K(t, (0, 0), (0.24, 8), (0.55, -48), (1, -32)), 0, 0))

# ---------------------------------------------------------------- nome: (funcao, duracao, loop, em ciclos?, pose de base que o jogo ja esta tocando por baixo)
ANIMS = {"walk": (walk, 0.8, 1, 1, None), "trot": (trot, 0.7, 1, 1, None), "run": (run, 0.45, 1, 1, None), "swim": (swim, 1.0, 1, 1, None), "idle": (idle, 12, 1, 0, None),
         "head_down": (head_down, 0.8, 0, 0, None), "head_up": (head_up, 0.7, 0, 0, None), "chew": (chew, 3.6, 1, 0, None), "paw": (paw, 4.2, 1, 0, GRAZE),
         "lie_down": (lie_down, 2.2, 0, 0, None), "breathe": (breathe, 12, 1, 0, None), "stand_up": (stand_up, 1.4, 0, 0, None),
         "alert_in": (alert_in, 0.35, 0, 0, None), "alert_look": (alert_look, 4, 1, 0, ALERT), "alert_out": (alert_out, 0.6, 0, 0, None),
         "shake": (shake, 1, 0, 0, None), "nuzzle": (nuzzle, 2, 0, 0, None), "spar": (spar, 4, 0, 0, None), "discovery": (discovery, 3, 0, 0, None),
         "head_toss": (head_toss, 1, 0, 0, None), "stomp": (stomp, 0.8, 0, 0, None), "look": (look, 3, 0, 0, None), "takeoff": (takeoff, 1, 0, 0, None),
         "fly": (fly, 0.8, 1, 1, None), "hover": (hover, 2.4, 1, 1, None)}

def cr(p, t):   # catmull-rom do jogo
    return 0.5 * (2 * p[1] + (p[2] - p[0]) * t + (2 * p[0] - 5 * p[1] + 4 * p[2] - p[3]) * t * t + (3 * p[1] - p[0] - 3 * p[2] + p[3]) * t ** 3)

def sample(ks, t):   # igual ao KeyframeAnimations do jogo; ks = [(tempo, (x, y, z))]
    n = len(ks)
    i = max(0, sum(k[0] < t for k in ks) - 1); j = min(n - 1, i + 1)
    u = 0 if i == j else max(0, min(1, (t - ks[i][0]) / (ks[j][0] - ks[i][0])))
    q = [ks[max(0, i - 1)][1], ks[i][1], ks[j][1], ks[min(n - 1, j + 1)][1]]
    return tuple(cr([v[a] for v in q], u) for a in range(3))

def reduce(fr, tol):
    """menos chaves possivel (para dar para editar): vai pondo chave onde a curva mais erra"""
    if all(max(abs(a - b) for a, b in zip(v, fr[0][1])) < tol / 4 for _, v in fr): return [fr[0]]
    idx = {0, len(fr) - 1}
    while len(idx) < len(fr):
        ks = [fr[i] for i in sorted(idx)]
        err = [0 if i in idx else max(abs(a - b) for a, b in zip(sample(ks, t), v)) for i, (t, v) in enumerate(fr)]
        if max(err) < tol: break
        idx.add(err.index(max(err)))
    return [fr[i] for i in sorted(idx)]

def tracks(name):
    fn, L, loop, cyc, base = ANIMS[name]
    n = max(40, round(L * 40))
    under = solve(base) if base else None
    fr = {}
    for i in range(n + 1):
        t = L * i / n
        p = fn((i % n if loop else i) / n if cyc else (0 if loop and i == n else t))
        only = p.pop("only", None)
        for k, v in solve(p).items():
            if only and k[0] not in only: continue
            fr.setdefault(k, []).append((round(t, 4), sub(v, under[k]) if under else v))
    out = {}
    for k, f in fr.items():
        ks = reduce(f, 0.08 if k[1] == "position" else 1.1 if k[0][:3] in ("leg", "shi") else 0.6)
        if len(ks) > 1 or max(abs(x) for x in ks[0][1]) > 0.02: out[k] = ks
    return out

def build(name, gid):
    U = lambda: str(uuid.uuid4())
    an = {}
    for (bone, ch), ks in tracks(name).items():
        a = an.setdefault(gid[bone], {"name": bone, "type": "bone", "rotation_global": False, "quaternion_interpolation": False, "keyframes": []})
        a["keyframes"] += [{"channel": ch, "data_points": [dict(zip("xyz", (str(round(x, 2) + 0.0) for x in v)))], "uuid": U(), "time": t, "color": -1, "interpolation": "catmullrom"} for t, v in ks]
    return {"uuid": U(), "name": "animation.reindeer." + name, "loop": "loop" if ANIMS[name][2] else "once", "override": False, "length": ANIMS[name][1], "snapping": 20, "selected": False,
            "anim_time_update": "", "blend_weight": "", "start_delay": "", "loop_delay": "", "animators": an}

if __name__ == "__main__":
    check()
    redo = set(ANIMS) if "todas" in sys.argv else set(sys.argv[1:])
    assert redo <= set(ANIMS), redo - set(ANIMS)
    for file in FILES:
        path = os.path.join(HERE, file)
        m = json.load(open(path))
        gid = {g["name"]: g["uuid"] for g in m["groups"]}
        old = {a["name"].split(".")[-1]: a for a in m["animations"]}
        new = [n for n in ANIMS if n in redo or n not in old]
        m["animations"] = [build(n, gid) if n in new else old[n] for n in ANIMS] + [a for n, a in old.items() if n not in ANIMS]
        json.dump(m, open(path, "w"))
        print(file, "->", ", ".join(new) or "nada novo")
