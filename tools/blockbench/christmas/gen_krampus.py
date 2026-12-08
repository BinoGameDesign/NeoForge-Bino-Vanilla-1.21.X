# Christmas+ (08/12): rascunho do Krampus em Blockbench (Modded Entity) para o Bino editar.
#   Corpo de boneco de neve gigante (2 bolas), cachecol, cabeca de caveira de bode com chifres de alce e cartola,
#   bracos longos de galho (ele se arrasta com eles) e a bengala doce gigante na mao direita (o drop dele).
# Rodar da raiz SO UMA VEZ (sobrescreve o krampus.bbmodel):  python3 tools/blockbench/christmas/gen_krampus.py
# Frente do modelo = -Z (norte), braco direito no -X, chao em y = 0 (igual ao biscoito). ~4,6 blocos de altura com a cartola.
# Textura 128x128 em "azulejos" de 16x16 (cada material num quadrado): e so pintar por cima no Blockbench.
import base64, io, json, math, os, random, uuid
from PIL import Image, ImageDraw

D = os.path.dirname(os.path.abspath(__file__))
random.seed(25)
def U(): return str(uuid.uuid4())

# ------------------------------------------------------------------ textura
RES = 128
im = Image.new("RGBA", (RES, RES), (0, 0, 0, 0))
px = im.load()

def tile(tx, ty, w, h, base, var, fn=None):
    for y in range(h):
        for x in range(w):
            c = fn(x, y) if fn else base
            n = random.randint(-var, var)
            px[tx + x, ty + y] = tuple(max(0, min(255, v + n)) for v in c) + (255,)

T = {}   # nome -> [u0, v0, u1, v1]
def mat(name, tx, ty, w=16, h=16, **k):
    tile(tx, ty, w, h, **k); T[name] = [tx, ty, tx + w, ty + h]

mat("neve", 0, 0, base=(236, 242, 250), var=6)
mat("neve_suja", 16, 0, base=(206, 214, 226), var=10)
mat("osso", 32, 0, base=(222, 210, 180), var=8, fn=lambda x, y: (222, 210, 180) if (x * 7 + y * 3) % 11 else (196, 182, 150))
mat("osso_escuro", 48, 0, base=(170, 152, 118), var=8)
mat("buraco", 64, 0, base=(24, 16, 16), var=3)
mat("olho", 80, 0, base=(255, 60, 40), var=0, fn=lambda x, y: (255, 220, 120) if 5 <= x <= 10 and 5 <= y <= 10 else (230, 40, 30))
mat("chifre", 96, 0, base=(150, 118, 82), var=10, fn=lambda x, y: (150, 118, 82) if (x + y) % 5 else (120, 92, 62))
mat("cartola", 112, 0, base=(32, 30, 36), var=4)
mat("fita", 0, 16, base=(170, 24, 32), var=6, fn=lambda x, y: (230, 190, 60) if y in (0, 15) else (170, 24, 32))
mat("galho", 16, 16, base=(92, 64, 42), var=8, fn=lambda x, y: (70, 48, 30) if x % 4 == 0 else (92, 64, 42))
mat("galho_ponta", 32, 16, base=(120, 88, 58), var=6, fn=lambda x, y: (150, 116, 80) if (x - 8) ** 2 + (y - 8) ** 2 < 20 else (92, 64, 42))
mat("carvao", 48, 16, base=(34, 32, 32), var=8)
mat("cachecol", 64, 16, base=(196, 30, 40), var=6, fn=lambda x, y: (40, 140, 60) if (y // 4) % 2 else (196, 30, 40))
mat("franja", 80, 16, base=(196, 30, 40), var=6, fn=lambda x, y: (0, 0, 0) if x % 3 == 0 and y > 10 else (196, 30, 40))
# bengala: listras vermelhas em diagonal, alta (16 x 64) para as listras nao esticarem no cabo
mat("bengala", 0, 32, 16, 64, base=(250, 250, 250), var=3,
    fn=lambda x, y: (214, 28, 40) if ((x + y) // 4) % 3 == 0 else ((250, 250, 250) if ((x + y) // 4) % 3 else (250, 250, 250)))
mat("bengala_curta", 16, 32, base=(250, 250, 250), var=3, fn=lambda x, y: (214, 28, 40) if ((x + y) // 4) % 3 == 0 else (250, 250, 250))
# a franja precisa de transparencia de verdade
for y in range(16):
    for x in range(16):
        if px[80 + x, 16 + y][:3] == (0, 0, 0): px[80 + x, 16 + y] = (0, 0, 0, 0)

def png64(i):
    b = io.BytesIO(); i.save(b, "PNG"); return "data:image/png;base64," + base64.b64encode(b.getvalue()).decode()

# ------------------------------------------------------------------ cubos
ELS = []
def cube(name, frm, to, m, rot=(0, 0, 0), origin=None, inflate=0, faces=None):
    # m: material para todas as faces; faces: {"north": "olho", ...} troca o material de algumas
    f = {}
    for side in ("north", "east", "south", "west", "up", "down"):
        f[side] = {"uv": list(T[(faces or {}).get(side, m)]), "texture": 0}
    o = origin or [(a + b) / 2 for a, b in zip(frm, to)]
    e = {"name": name, "box_uv": False, "rescale": False, "locked": False, "export": True, "from": [round(v, 3) for v in frm],
         "to": [round(v, 3) for v in to], "autouv": 0, "color": 0, "inflate": inflate, "rotation": list(rot),
         "origin": [round(v, 3) for v in o], "faces": f, "type": "cube", "uuid": U()}
    ELS.append(e)
    return e["uuid"]

def box(name, c, half, m, **k):
    return cube(name, [c[0] - half[0], c[1] - half[1], c[2] - half[2]], [c[0] + half[0], c[1] + half[1], c[2] + half[2]], m, **k)

def ball(name, cx, cy, cz, r, m="neve"):
    # bola de neve "redonda": tres caixas cruzadas (larga e baixa, media, estreita e alta) + uma girada 45 graus
    return [box(name + "_1", (cx, cy, cz), (r, r * 0.62, r), m),
            box(name + "_2", (cx, cy, cz), (r * 0.86, r * 0.86, r * 0.86), m),
            box(name + "_3", (cx, cy, cz), (r * 0.6, r, r * 0.6), m),
            box(name + "_4", (cx, cy, cz), (r * 0.7, r * 0.55, r * 0.7), m, rot=(0, 45, 0))]

# corpo
lower = ball("bola_baixo", 0, 15, 0, 15)
lower += [box("neve_chao", (0, 1, 0), (16.5, 1, 16.5), "neve_suja")]
upper = ball("bola_cima", 0, 38, 0, 11)
buttons = [box(f"botao_{i}", (0, y, -11.2 + (0 if i else 0.3)), (1.2, 1.2, 0.8), "carvao") for i, y in enumerate((33, 37.5, 42))]
buttons += [box(f"botao_baixo_{i}", (0, y, -15.2), (1.5, 1.5, 0.8), "carvao") for i, y in enumerate((12, 18))]
scarf = [box("cachecol", (0, 48, 0), (9, 2, 9), "cachecol", inflate=0.3),
         cube("cachecol_ponta", [2, 37, -10.6], [6, 47, -9.6], "cachecol", rot=(0, 0, -12), origin=[4, 47, -10], faces={"down": "franja"}),
         cube("cachecol_ponta2", [-1, 39, -10.4], [3, 47, -9.4], "cachecol", rot=(0, 0, 18), origin=[1, 47, -10])]

# cabeca: caveira de bode comprida, com o focinho para a frente (-Z)
HP = [0, 50, 0]   # pescoco (pivo da cabeca)
skull = [cube("cranio", [-6, 50, -5], [6, 61, 7], "osso", faces={"down": "osso_escuro"}),
         cube("testa", [-5, 56, -7], [5, 61, -5], "osso"),
         cube("focinho", [-4, 51, -15], [4, 57, -5], "osso", rot=(-8, 0, 0), origin=[0, 57, -5]),
         cube("focinho_ponta", [-3, 50.5, -19], [3, 55, -14.5], "osso", rot=(-8, 0, 0), origin=[0, 57, -5]),
         cube("narina", [-2, 52, -19.3], [2, 54, -18.8], "buraco", rot=(-8, 0, 0), origin=[0, 57, -5]),
         cube("orbita_d", [-5.6, 56, -7.3], [-1.8, 59.5, -6.6], "buraco"),
         cube("orbita_e", [1.8, 56, -7.3], [5.6, 59.5, -6.6], "buraco"),
         cube("olho_d", [-4.4, 57, -7.4], [-3, 58.4, -7.2], "olho"),
         cube("olho_e", [3, 57, -7.4], [4.4, 58.4, -7.2], "olho"),
         cube("bochecha_d", [-6.5, 51, -5], [-4, 55, 2], "osso_escuro"),
         cube("bochecha_e", [4, 51, -5], [6.5, 55, 2], "osso_escuro")]
teeth = [cube(f"dente_{i}", [x, 49.6, -15 + 1.6 * i], [x + 1, 51, -14 + 1.6 * i], "osso") for i in range(4) for x in (-3.2, 2.2)]
JP = [0, 51, -4]  # pivo do queixo
jaw = [cube("queixo", [-3.5, 48, -17], [3.5, 50.5, -4], "osso", faces={"up": "buraco"}),
       cube("queixo_canto_d", [-4.5, 48, -6], [-3, 52, -3], "osso_escuro"),
       cube("queixo_canto_e", [3, 48, -6], [4.5, 52, -3], "osso_escuro")]

def antler(side):
    s = 1 if side == "e" else -1   # "e" = esquerdo (+X), "d" = direito (-X)
    def X(a, b): return (a, b) if s > 0 else (-b, -a)
    els = []
    # haste saindo da lateral do cranio, subindo para fora
    x0, x1 = X(5, 13)
    els.append(cube(f"chifre_haste_{side}", [x0, 58, 0], [x1, 60.5, 2.5], "chifre", rot=(0, 0, 22 * s), origin=[5 * s, 59, 1]))
    # pa larga e chata (alce)
    x0, x1 = X(11, 24)
    els.append(cube(f"chifre_pa_{side}", [x0, 62, -4], [x1, 64, 8], "chifre", rot=(0, 0, 30 * s), origin=[11 * s, 63, 2]))
    # pontas na borda de cima/fora da pa
    for i, (dx, dz) in enumerate(((13, -3), (16, 0), (19, 3), (22, 6), (21, -2))):
        x0, x1 = X(dx, dx + 1.6)
        els.append(cube(f"chifre_ponta_{side}{i}", [x0, 63, dz], [x1, 70 - i % 2 * 2, dz + 1.6], "chifre",
                        rot=(0, 0, 30 * s), origin=[11 * s, 63, 2]))
    # galhinho da frente
    x0, x1 = X(7, 9)
    els.append(cube(f"chifre_frente_{side}", [x0, 60, -8], [x1, 62, 0], "chifre", rot=(25, 0, 10 * s), origin=[8 * s, 61, 0]))
    return els

hat = [cube("aba", [-8, 61, -6], [8, 62, 8], "cartola"),
       cube("copa", [-5.5, 62, -3.5], [5.5, 73, 7.5], "cartola"),
       cube("fita", [-5.5, 62, -3.5], [5.5, 64.5, 7.5], "fita", inflate=0.25),
       cube("azevinho", [3.5, 63, -4.3], [6, 65.5, -3.6], "cachecol")]

# bracos de galho: pendurados (rest), o grupo gira para frente e para fora (pose de se arrastar)
def arm(side):
    s = 1 if side == "l" else -1
    sx = 10 * s
    up = [cube(f"braco_{side}", [sx - 1.5, 21, -1.5], [sx + 1.5, 43, 1.5], "galho"),
          cube(f"braco_{side}_galhinho", [sx - 0.5, 30, -0.5], [sx + 0.5, 37, 0.5], "galho", rot=(0, 0, 40 * s), origin=[sx, 30, 0]),
          cube(f"braco_{side}_galhinho2", [sx - 0.5, 26, -0.5], [sx + 0.5, 31, 0.5], "galho", rot=(-35, 0, -20 * s), origin=[sx, 26, 0])]
    fore = [cube(f"antebraco_{side}", [sx - 1.2, 0, -1.2], [sx + 1.2, 22, 1.2], "galho"),
            cube(f"antebraco_{side}_no", [sx - 1.7, 19, -1.7], [sx + 1.7, 23, 1.7], "galho_ponta"),
            cube(f"antebraco_{side}_galhinho", [sx - 0.5, 8, -0.5], [sx + 0.5, 14, 0.5], "galho", rot=(30, 0, -35 * s), origin=[sx, 8, 0])]
    hand = [cube(f"dedo_{side}_{i}", [sx - 0.5, -7, -0.5], [sx + 0.5, 0.5, 0.5], "galho_ponta", rot=r, origin=[sx, 0, 0])
            for i, r in enumerate(((0, 0, 0), (20, 0, 25 * s), (20, 0, -25 * s), (-30, 0, 0)))]
    return up, fore, hand

lu, lf, lh = arm("l")
ru, rf, rh = arm("r")

# bengala doce gigante na mao direita (cabo em pe na frente da mao; o gancho vira para a frente)
CX, CZ = -10, -3.5
cane = [cube("bengala_cabo", [CX - 1.5, -16, CZ - 1.5], [CX + 1.5, 34, CZ + 1.5], "bengala"),
        cube("bengala_curva1", [CX - 1.5, 33, CZ - 3.5], [CX + 1.5, 37, CZ + 1.5], "bengala_curta", rot=(-25, 0, 0), origin=[CX, 34, CZ]),
        cube("bengala_topo", [CX - 1.5, 36, CZ - 10], [CX + 1.5, 39, CZ - 3], "bengala_curta"),
        cube("bengala_curva2", [CX - 1.5, 33.5, CZ - 12], [CX + 1.5, 38.5, CZ - 9], "bengala_curta", rot=(25, 0, 0), origin=[CX, 37, CZ - 10]),
        cube("bengala_ponta", [CX - 1.5, 29, CZ - 12.2], [CX + 1.5, 34.5, CZ - 9.2], "bengala_curta")]

# ------------------------------------------------------------------ ossos (grupos)
TREE = [{"name": "root", "origin": [0, 0, 0], "children": [
    {"name": "body", "origin": [0, 0, 0], "children": lower + [
        {"name": "torso", "origin": [0, 27, 0], "children": upper + buttons + scarf + [
            {"name": "head", "origin": HP, "children": skull + teeth + [
                {"name": "jaw", "origin": JP, "children": jaw},
                {"name": "antler_l", "origin": [5, 59, 1], "children": antler("e")},
                {"name": "antler_r", "origin": [-5, 59, 1], "children": antler("d")},
                {"name": "hat", "origin": [0, 61, 1], "rotation": [0, 0, -8], "children": hat}]},
            {"name": "arm_l", "origin": [10, 42, 0], "rotation": [30, 0, 22], "children": lu + [
                {"name": "forearm_l", "origin": [10, 21, 0], "rotation": [30, 0, 0], "children": lf + [
                    {"name": "hand_l", "origin": [10, 0, 0], "children": lh}]}]},
            {"name": "arm_r", "origin": [-10, 42, 0], "rotation": [30, 0, -22], "children": ru + [
                {"name": "forearm_r", "origin": [-10, 21, 0], "rotation": [30, 0, 0], "children": rf + [
                    {"name": "hand_r", "origin": [-10, 0, 0], "children": rh + [
                        {"name": "cane", "origin": [-10, 0, -3.5], "rotation": [-60, 0, 22], "children": cane}]}]}]}]}]}]}]

groups = []
def build(n):
    if isinstance(n, str): return n
    g = {"name": n["name"], "uuid": U(), "export": True, "origin": n.get("origin", [0, 0, 0]), "rotation": n.get("rotation", [0, 0, 0]),
         "color": 0, "isOpen": True, "visibility": True}
    groups.append(g)
    return {"uuid": g["uuid"], "isOpen": True, "children": [build(c) for c in n["children"]]}
outliner = [build(n) for n in TREE]

model = {"meta": {"format_version": "5.0", "model_format": "modded_entity", "box_uv": False}, "name": "krampus",
         "model_identifier": "krampus", "visible_box": [4, 5, 2], "resolution": {"width": RES, "height": RES},
         "elements": ELS, "groups": groups, "outliner": outliner,
         "textures": [{"name": "krampus", "path": "", "folder": "entity", "namespace": "binoschristmas", "id": "0",
                       "width": RES, "height": RES, "uv_width": RES, "uv_height": RES, "particle": True, "render_mode": "default",
                       "render_sides": "auto", "visible": True, "internal": True, "saved": True, "uuid": U(), "source": png64(im)}],
         "animations": []}
json.dump(model, open(os.path.join(D, "krampus.bbmodel"), "w"))
im.save(os.path.join(D, "krampus.png"))
print("ok krampus.bbmodel", len(ELS), "cubos,", len(groups), "ossos")
