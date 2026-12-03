# ATENCAO (03/12 14h): o dire_wolf.bbmodel agora e a versao editada pelo Bino. NAO rode este script de novo (apagaria as mudancas dele).
# Dire wolf do Bino (03/12): textura + animacoes, sem mexer na forma dos cubos nem nos ossos.
#   entrada: dire_wolf_bino.bbmodel (o modelo que o Bino refez)   saida: dire_wolf.bbmodel + dire_wolf.png
#  - nomes repetidos de cubos viram unicos (o conversor para Java usa o nome: repetido, um apagaria o outro)
#  - box UV refeito: cada cubo com o seu pedaco (antes varios cubos dividiam o mesmo pedaco e alguns caiam fora da textura)
#  - textura 256x128 pintada por codigo: pelo em fios (na direcao do comprimento), sombra embaixo, luz em cima;
#    corpo cinza-amarronzado, corcova/espinhos/dorso carvao, peito/barriga/bochechas creme, garras marfim, olhos ambar.
#  - animacoes de MONTARIA (tem um jogador em cima: o corpo balanca pouco): idle, walk, run, jump, attack, sit.
# Rodar: python3 tools/blockbench/dire_wolf/texturizar_e_animar.py
# Convencao do Blockbench: X+ = frente sobe / perna vai pra frente / cauda desce / mandibula fecha.
import json, uuid, os, io, base64, random
import numpy as np
from PIL import Image
from collections import Counter

HERE = os.path.dirname(os.path.abspath(__file__))
m = json.load(open(os.path.join(HERE, "dire_wolf_bino.bbmodel")))
U = lambda: str(uuid.uuid4())
random.seed(21); rng = np.random.default_rng(21)
TW, TH = 256, 128

# ---------------------------------------------------------------- nomes unicos
seen = Counter()
dup = Counter(e["name"] for e in m["elements"])
for e in m["elements"]:
    n = e["name"]
    if dup[n] > 1:
        seen[n] += 1
        e["name"] = f"{n}_{seen[n]}"
# os quatro dedos/pata da pata de tras esquerda estavam com nome da direita (br): corrige pelo lado (x > 0 = esquerda)
for e in m["elements"]:
    cx = (e["from"][0] + e["to"][0]) / 2
    if cx > 0 and "_br" in e["name"] and ("finger" in e["name"] or e["name"].startswith("paw")):
        e["name"] = e["name"].replace("_br", "_bl")

# ---------------------------------------------------------------- cores por parte
FUR = (118, 108, 98); DARK = (62, 56, 54); CREAM = (196, 184, 162); PAW = (88, 80, 74); CLAW = (226, 218, 196); NOSE = (26, 22, 22)
def color(name):
    n = name.lower()
    if n.startswith(("spike", "hump", "rump", "neck_fur", "brow", "ear", "tail_2")): return DARK
    if n.startswith(("chest", "belly", "cheek", "snout", "jaw")): return CREAM
    if n.startswith("finger"): return CLAW
    if n.startswith("nose"): return NOSE
    if n.startswith("paw"): return PAW
    return FUR

# ---------------------------------------------------------------- box UV novo
els = m["elements"]
def size(e): return [int(round(e["to"][i] - e["from"][i])) for i in range(3)]
order = sorted(range(len(els)), key=lambda i: -(size(els[i])[2] + size(els[i])[1]))
x = y = rowh = 0; uvo = {}
for i in order:
    w, h, d = size(els[i]); fw, fh = 2 * (d + w), d + h
    if x + fw > TW: x = 0; y += rowh; rowh = 0
    uvo[i] = (x, y); x += fw; rowh = max(rowh, fh)
assert y + rowh <= TH, "textura pequena demais"

img = np.zeros((TH, TW, 4), np.float32)

def fur_rect(x0, y0, x1, y1, col, along="v", light=0.0, shade_bottom=True, tip=None):
    """pelo em fios: ruido por coluna (fios verticais) ou por linha; sombra perto da borda de baixo"""
    w, h = x1 - x0, y1 - y0
    if w <= 0 or h <= 0: return
    base = np.array(col, np.float32)
    n = rng.normal(0, 7, (h, w))
    if along == "v": strands = np.repeat(rng.normal(0, 9, (1, w)), h, 0)
    else: strands = np.repeat(rng.normal(0, 9, (h, 1)), w, 1)
    dark_lines = (rng.random((h, w)) < 0.06) * -18
    t = np.linspace(0, 1, h)[:, None] if h > 1 else np.zeros((1, 1))
    shade = (-16 * t ** 1.5) if shade_bottom else 0
    c = base[None, None, :] + (n + strands + dark_lines + shade + light * 14)[..., None]
    if tip is not None:   # ponta mais clara/escura no fim do comprimento
        k = np.linspace(0, 1, h)[:, None, None] if along == "v" else np.linspace(0, 1, w)[None, :, None]
        c = c * (1 - k * 0.6) + np.array(tip, np.float32) * k * 0.6
    img[y0:y1, x0:x1, :3] = np.clip(c, 0, 255)
    img[y0:y1, x0:x1, 3] = 255

for i, e in enumerate(els):
    w, h, d = size(e); u, v = uvo[i]; col = color(e["name"]); n = e["name"]
    tip = None
    if n.startswith("spike"): tip = (110, 100, 92)          # pontas dos espinhos um pouco mais claras
    if n.startswith("tail"): tip = (40, 36, 34)             # rabo escurece na ponta
    if n.startswith("finger"): tip = (150, 140, 120)
    # cima (luz), baixo (barriga mais clara no corpo), lados (fios)
    fur_rect(u + d, v, u + d + w, v + d, col, along="h", light=1.0, shade_bottom=False)
    belly = CREAM if col == FUR else col
    fur_rect(u + d + w, v, u + d + 2 * w, v + d, belly, along="h", light=-0.6, shade_bottom=False)
    fur_rect(u, v + d, u + 2 * (d + w), v + d + h, col, along="v", tip=tip)
    # detalhes
    if n == "head":   # olhos ambar na frente da cabeca (norte), um de cada lado, acima do focinho
        ey = v + d + 2
        for ex in (u + d + 1, u + d + w - 3):
            img[ey, ex:ex + 2, :3] = (240, 172, 40); img[ey + 1, ex:ex + 2, :3] = (200, 120, 24)
            img[ey + 1, ex + (1 if ex < u + d + w // 2 else 0), :3] = (12, 10, 10)
            img[ey - 1, ex - 1:ex + 3, :3] = DARK
    if n.startswith("jaw"):   # dentes na frente e boca rosada em cima
        img[v + d:v + d + 1, u + d:u + d + w:2, :3] = (238, 234, 222)
        img[v:v + d, u + d:u + d + w, :3] = (150, 70, 72)
    if n.startswith("snout"):   # boca: linha escura embaixo da frente
        img[v + d + h - 1, u + d:u + d + w, :3] = (46, 30, 30)
    if n.startswith("nose"):
        img[v + d, u + d:u + d + w, :3] = (70, 60, 60)
    if n.startswith("paw"):   # almofadas embaixo
        img[v:v + d, u + d + w:u + d + 2 * w, :3] = (54, 44, 44)

buf = io.BytesIO(); Image.fromarray(img.round().astype(np.uint8), "RGBA").save(buf, "PNG")
Image.fromarray(img.round().astype(np.uint8), "RGBA").save(os.path.join(HERE, "dire_wolf.png"))

for i, e in enumerate(els):
    w, h, d = size(e); u, v = uvo[i]
    e["uv_offset"] = [u, v]; e["box_uv"] = True
    e["faces"] = {k: {"uv": fv, "texture": 0} for k, fv in {
        "north": [u + d, v + d, u + d + w, v + d + h], "east": [u, v + d, u + d, v + d + h],
        "south": [u + 2 * d + w, v + d, u + 2 * d + 2 * w, v + d + h], "west": [u + d + w, v + d, u + 2 * d + w, v + d + h],
        "up": [u + d + w, v + d, u + d, v], "down": [u + d + 2 * w, v, u + d + w, v + d]}.items()}
m["resolution"] = {"width": TW, "height": TH}
m["textures"] = [{"name": "dire_wolf.png", "path": "", "folder": "", "namespace": "", "id": "0", "group": "", "scope": 0,
                  "width": TW, "height": TH, "uv_width": TW, "uv_height": TH, "particle": False, "use_as_default": False,
                  "layers_enabled": False, "sync_to_project": "", "file_format": "png", "render_mode": "default",
                  "render_sides": "auto", "wrap_mode": "limited", "pbr_channel": "color", "fps": 7, "force_translucent": False,
                  "frame_time": 1, "frame_order_type": "loop", "frame_order": "", "frame_interpolate": False, "visible": True,
                  "internal": True, "saved": True, "uuid": U(), "source": "data:image/png;base64," + base64.b64encode(buf.getvalue()).decode()}]

# ---------------------------------------------------------------- animacoes
grp = {g["name"]: g for g in m["groups"]}
R, Pn = "rotation", "position"
V = lambda x=0, y=0, z=0: [x, y, z]

def anim(name, length, loop, tracks):
    animators = {}
    for bone, chans in tracks.items():
        kfs = []
        for ch, pts in chans.items():
            for p in sorted(pts, key=lambda q: q[0]):
                kfs.append({"channel": ch, "data_points": [{"x": round(p[1][0], 3), "y": round(p[1][1], 3), "z": round(p[1][2], 3)}],
                            "uuid": U(), "time": round(p[0], 4), "color": -1, "interpolation": p[2] if len(p) > 2 else "catmullrom"})
        animators[grp[bone]["uuid"]] = {"name": bone, "type": "bone", "keyframes": kfs}
    return {"uuid": U(), "name": "animation.dire_wolf." + name, "loop": loop, "override": False, "length": length, "snapping": 24,
            "selected": False, "anim_time_update": "", "blend_weight": "", "start_delay": "", "loop_delay": "", "animators": animators}

def cyc(L, amp, phase=0.0, n=8, axis=0, extra=None):
    """onda seno em n keyframes (ciclo fechado); axis 0=x 1=y 2=z"""
    import math
    out = []
    for k in range(n + 1):
        t = L * k / n
        a = amp * math.sin(2 * math.pi * (k / n + phase))
        vv = [0, 0, 0]; vv[axis] = a
        if extra: vv = [vv[j] + extra[j] for j in range(3)]
        out.append((t, vv))
    return out

def cycp(L, amp, phase=0.0, n=8, axis=1):   # posicao
    return cyc(L, amp, phase, n, axis)

anims = []
# --- parado (3 s): respira, orelhas mexem, rabo balanca devagar, ofega um pouco
L = 3.0
anims.append(anim("idle", L, "loop", {
    "body": {R: cyc(L, 1.2, 0, 6), Pn: cycp(L, 0.25, 0, 6)},
    "neck": {R: cyc(L, 2.0, 0.15, 6)},
    "head": {R: cyc(L, 1.5, 0.3, 6, extra=None)},
    "jaw": {R: [(0, V()), (0.4, V(-6, 0, 0)), (0.8, V()), (1.2, V(-6, 0, 0)), (1.6, V()), (L, V())]},
    "ear_left": {R: [(0, V()), (1.9, V()), (2.0, V(-18, 0, 8)), (2.15, V(4, 0, 0)), (2.3, V()), (L, V())]},
    "ear_right": {R: [(0, V()), (0.7, V()), (0.8, V(-18, 0, -8)), (0.95, V(4, 0, 0)), (1.1, V()), (L, V())]},
    "tail": {R: cyc(L, 9, 0, 6, axis=1)},
    "spike_1": {R: cyc(L, 1.5, 0.1, 6)},
    "spike_2": {R: cyc(L, 1.5, 0.2, 6)},
}))
# --- andar (1,2 s): diagonais juntas (frente-esq com tras-dir), corpo quase parado (tem gente em cima)
L = 1.2
anims.append(anim("walk", L, "loop", {
    "body": {R: cyc(L, 1.5, 0, 8, axis=2), Pn: cycp(L, 0.35, 0.25, 8)},
    "neck": {R: cyc(L, 3, 0.1)},
    "head": {R: cyc(L, -2, 0.1)},
    "leg_front_left": {R: cyc(L, 24, 0)},
    "leg_front_right": {R: cyc(L, 24, 0.5)},
    "leg_back_right": {R: cyc(L, 20, 0.05)},
    "leg_back_left": {R: cyc(L, 20, 0.55)},
    "shin_front_left2": {R: cyc(L, -14, 0.2)},
    "shin_front_right2": {R: cyc(L, -14, 0.7)},
    "shin_back_right2": {R: cyc(L, 14, 0.25)},
    "shin_back_left2": {R: cyc(L, 14, 0.75)},
    "tail": {R: cyc(L, 10, 0, 8, axis=1)},
    "ear_left": {R: cyc(L, 3, 0.2)}, "ear_right": {R: cyc(L, 3, 0.2)},
}))
# --- correr / galope (0,6 s): pares da frente e de tras juntos, corpo inclina pouco (o cavaleiro fica firme)
L = 0.6
anims.append(anim("run", L, "loop", {
    "body": {R: cyc(L, 5, 0), Pn: cycp(L, 0.9, 0.25)},
    "neck": {R: cyc(L, -6, 0.1, extra=[8, 0, 0])},
    "head": {R: cyc(L, 4, 0.15, extra=[-4, 0, 0])},
    "jaw": {R: cyc(L, 4, 0, extra=[-10, 0, 0])},
    "leg_front_left": {R: cyc(L, 42, 0.0)},
    "leg_front_right": {R: cyc(L, 42, 0.08)},
    "leg_back_left": {R: cyc(L, 38, 0.5)},
    "leg_back_right": {R: cyc(L, 38, 0.58)},
    "shin_front_left2": {R: cyc(L, -25, 0.2)},
    "shin_front_right2": {R: cyc(L, -25, 0.28)},
    "shin_back_left2": {R: cyc(L, 25, 0.7)},
    "shin_back_right2": {R: cyc(L, 25, 0.78)},
    "tail": {R: cyc(L, 8, 0.3, extra=[-25, 0, 0])},
    "ear_left": {R: [(0, V(25, 0, 0)), (L, V(25, 0, 0))]}, "ear_right": {R: [(0, V(25, 0, 0)), (L, V(25, 0, 0))]},
    "spike_1": {R: cyc(L, 4, 0.1, extra=[8, 0, 0])},
    "spike_2": {R: cyc(L, 4, 0.2, extra=[8, 0, 0])},
}))
# --- pulo (1,0 s, uma vez): agacha, empurra com as patas de tras, estica no ar, aterrissa com as da frente
L = 1.0
anims.append(anim("jump", L, "once", {
    "body": {R: [(0, V()), (0.2, V(-6, 0, 0)), (0.4, V(12, 0, 0)), (0.65, V(-8, 0, 0)), (0.85, V(-3, 0, 0)), (L, V())],
             Pn: [(0, V()), (0.2, V(0, -2.5, 0)), (0.4, V(0, 1, 0)), (0.85, V(0, -1.5, 0)), (L, V())]},
    "neck": {R: [(0, V()), (0.2, V(-8, 0, 0)), (0.45, V(12, 0, 0)), (0.75, V(-6, 0, 0)), (L, V())]},
    "leg_front_left": {R: [(0, V()), (0.2, V(-15, 0, 0)), (0.45, V(55, 0, 0)), (0.7, V(20, 0, 0)), (0.85, V(-10, 0, 0)), (L, V())]},
    "leg_front_right": {R: [(0, V()), (0.2, V(-15, 0, 0)), (0.45, V(55, 0, 0)), (0.7, V(20, 0, 0)), (0.85, V(-10, 0, 0)), (L, V())]},
    "leg_back_left": {R: [(0, V()), (0.2, V(20, 0, 0)), (0.4, V(-55, 0, 0)), (0.7, V(-15, 0, 0)), (L, V())]},
    "leg_back_right": {R: [(0, V()), (0.2, V(20, 0, 0)), (0.4, V(-55, 0, 0)), (0.7, V(-15, 0, 0)), (L, V())]},
    "tail": {R: [(0, V()), (0.4, V(-30, 0, 0)), (0.7, V(-10, 0, 0)), (L, V())]},
    "ear_left": {R: [(0, V()), (0.3, V(30, 0, 0)), (0.8, V(10, 0, 0)), (L, V())]},
    "ear_right": {R: [(0, V()), (0.3, V(30, 0, 0)), (0.8, V(10, 0, 0)), (L, V())]},
}))
# --- mordida (0,7 s; o dano sai ~0,32 s): a cabeca da o bote, o corpo quase nao mexe (cavaleiro)
L = 0.7
anims.append(anim("attack", L, "once", {
    "body": {R: [(0, V()), (0.18, V(4, 0, 0)), (0.32, V(-3, 0, 0)), (L, V())]},
    "neck": {R: [(0, V()), (0.18, V(18, 0, 0)), (0.32, V(-22, 0, 0)), (0.45, V(-10, 0, 0)), (L, V())]},
    "head": {R: [(0, V()), (0.18, V(14, 0, 0)), (0.32, V(-10, 0, 0)), (0.42, V(-6, 14, 8)), (0.52, V(-6, -14, -8)), (L, V())]},
    "jaw": {R: [(0, V()), (0.18, V(-45, 0, 0)), (0.3, V(-45, 0, 0)), (0.34, V(4, 0, 0)), (0.5, V()), (L, V())]},
    "ear_left": {R: [(0, V()), (0.12, V(35, 0, 0)), (0.5, V(35, 0, 0)), (L, V())]},
    "ear_right": {R: [(0, V()), (0.12, V(35, 0, 0)), (0.5, V(35, 0, 0)), (L, V())]},
    "spike_1": {R: [(0, V()), (0.15, V(-12, 0, 0)), (0.5, V(-12, 0, 0)), (L, V())]},
    "spike_2": {R: [(0, V()), (0.15, V(-12, 0, 0)), (0.5, V(-12, 0, 0)), (L, V())]},
}))
# --- sentado (pose parada, em loop): traseiro no chao, patas da frente retas
L = 2.0
anims.append(anim("sit", L, "loop", {
    "body": {R: [(0, V(-18, 0, 0)), (L, V(-18, 0, 0))], Pn: [(0, V(0, -4, 1)), (L, V(0, -4, 1))]},
    "neck": {R: [(0, V(14, 0, 0)), (1.0, V(16, 0, 0)), (L, V(14, 0, 0))]},
    "leg_front_left": {R: [(0, V(18, 0, 0)), (L, V(18, 0, 0))]},
    "leg_front_right": {R: [(0, V(18, 0, 0)), (L, V(18, 0, 0))]},
    "leg_back_left": {R: [(0, V(-40, 0, 0)), (L, V(-40, 0, 0))]},
    "leg_back_right": {R: [(0, V(-40, 0, 0)), (L, V(-40, 0, 0))]},
    "shin_back_left2": {R: [(0, V(55, 0, 0)), (L, V(55, 0, 0))]},
    "shin_back_right2": {R: [(0, V(55, 0, 0)), (L, V(55, 0, 0))]},
    "tail": {R: [(0, V(30, 10, 0)), (1.0, V(30, -10, 0)), (L, V(30, 10, 0))]},
}))
m["animations"] = anims
json.dump(m, open(os.path.join(HERE, "dire_wolf.bbmodel"), "w"), indent=1)
print("ok:", len(els), "cubos;", [a["name"] for a in anims])
