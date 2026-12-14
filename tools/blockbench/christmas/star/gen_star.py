# Christmas+ (14/12): estrela 3D da arvore de Natal (rascunho para o Bino), formato "Java Block".
#   python3 tools/blockbench/christmas/star/gen_star.py   -> christmas_star.bbmodel (NAO rodar de novo depois de editar)
# Estrela de 5 pontas em "voxel": silhueta 16x16 extrudada em 3 degraus de espessura (pontas finas, miolo grosso:
# 2 a 6,5 px em 4 degraus, grade de meio pixel), cada degrau em placas da frente e de tras (sem sobreposicao, sem piscar). Suporte embaixo para
# encaixar no topo do pinheiro. Textura 64x64: frente e verso pintados com as facetas (cada ponta com um lado claro e
# um escuro, como estrela lapidada), brilho no meio e contorno; laterais em dourado mais escuro. Brilho 15.
import base64, io, json, math, os, uuid
from PIL import Image
D = os.path.dirname(os.path.abspath(__file__))
CX, CY, RO, RI = 8.0, 8.9, 7.6, 3.1
G = 32; C = 16 / G   # grade de meio pixel: contorno mais redondinho
pts = []
for k in range(10):
    a = math.radians(90 + k * 36); r = RO if k % 2 == 0 else RI
    pts.append((CX + r * math.cos(a), CY + r * math.sin(a)))

def inside(x, y):
    c = False
    for i in range(10):
        (x1, y1), (x2, y2) = pts[i], pts[(i + 1) % 10]
        if (y1 > y) != (y2 > y) and x < (x2 - x1) * (y - y1) / (y2 - y1) + x1: c = not c
    return c

# silhueta em pixels do modelo (y para cima)
mask = [[inside((x + 0.5) * C, (y + 0.5) * C) for x in range(G)] for y in range(G)]
# distancia ate a borda (em pixels) -> degrau de espessura
INF = 99
dist = [[0 if not mask[y][x] else INF for x in range(G)] for y in range(G)]
for _ in range(G):
    for y in range(G):
        for x in range(G):
            if not mask[y][x]: continue
            for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                nx, ny = x + dx, y + dy
                v = 0 if not (0 <= nx < G and 0 <= ny < G) or not mask[ny][nx] else dist[ny][nx]
                dist[y][x] = min(dist[y][x], v + 1)
# degraus pela distancia da borda (em celulas de meio pixel): 1 na beira ... 4 no miolo
level = [[0 if not mask[y][x] else (4 if dist[y][x] >= 7 else 3 if dist[y][x] >= 5 else 2 if dist[y][x] >= 3 else 1) for x in range(G)] for y in range(G)]

def rects(m):   # junta celulas em retangulos (linhas iguais empilhadas)
    out = []; used = [[False] * G for _ in range(G)]
    for y in range(G):
        x = 0
        while x < G:
            if m[y][x] and not used[y][x]:
                x2 = x
                while x2 < G and m[y][x2] and not used[y][x2]: x2 += 1
                y2 = y + 1
                while y2 < G and all(m[y2][i] and not used[y2][i] for i in range(x, x2)): y2 += 1
                for yy in range(y, y2):
                    for i in range(x, x2): used[yy][i] = True
                out.append((x * C, y * C, x2 * C, y2 * C)); x = x2
            else: x += 1
    return out

# ---- textura 64x64 (1 px do modelo = 2 px da textura na frente/verso)
T = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
GOLD_L, GOLD_D, CORE, EDGE = (255, 218, 96), (210, 136, 30), (255, 247, 200), (168, 102, 18)
def facet(px, py):   # px,py em pixels do modelo (y para cima)
    dx, dy = px - CX, py - CY
    a = (math.degrees(math.atan2(dy, dx)) - 90) % 72   # 0 = no eixo de uma ponta
    return GOLD_L if a < 36 else GOLD_D
def paint(ox, oy, mirror):
    for ty in range(32):
        for tx in range(32):
            mx = tx / 2 + 0.25; my = 16 - (ty / 2 + 0.25)
            if mirror: mx = 16 - mx
            if not inside(mx, my): continue
            c = facet(mx, my)
            r = math.hypot(mx - CX, my - CY)
            if r < 2.2: c = tuple(int(c[i] + (CORE[i] - c[i]) * (1 - r / 2.2)) for i in range(3))
            # contorno
            edge = any(not inside(mx + ex, my + ey) for ex, ey in ((0.5, 0), (-0.5, 0), (0, 0.5), (0, -0.5)))
            if edge: c = EDGE
            T.putpixel((ox + tx, oy + ty), c + (255,))
paint(0, 0, False)      # frente: uv 0..32 x 0..32
paint(32, 0, True)      # verso (espelhado)
for ty in range(32):    # laterais: dourado escuro com uma linha clara no meio
    for tx in range(32):
        c = (214, 146, 34) if 12 <= ty % 16 <= 13 else (190, 124, 26)
        if ty % 16 == 0: c = (150, 92, 16)
        T.putpixel((tx, 32 + ty), c + (255,))
for ty in range(32):    # suporte: dourado escuro liso
    for tx in range(32, 64): T.putpixel((tx, 32 + ty), ((160, 100, 20) if (tx + ty) % 7 else (200, 140, 40)) + (255,))

def U(): return str(uuid.uuid4())
def face(uv): return {"uv": uv, "texture": 0}
EMPTY = {"uv": [0, 0, 0, 0], "texture": None}
els = []
def side_uv(w, h): return [0, 32, min(32, w * 2), 32 + min(32, h * 2)]
def add(name, x0, y0, z0, x1, y1, z1, front=True, back=True):
    # frente (north, z menor) e verso (south) mostram a pintura do lugar; os lados, o dourado escuro
    n = [32 - x1 * 2, 32 - y1 * 2, 32 - x0 * 2, 32 - y0 * 2]   # norte: u espelhado
    s = [32 + x0 * 2 + 0, 32 - y1 * 2, 32 + x1 * 2, 32 - y0 * 2]
    n = [64 - (x1 * 2) - 32 + 0, 32 - y1 * 2, 64 - (x0 * 2) - 32, 32 - y0 * 2]
    faces = {"north": face([32 - x1 * 2 + 0, 32 - y1 * 2, 32 - x0 * 2, 32 - y0 * 2]) if front else EMPTY,
             "south": face([32 + 32 - x1 * 2, 32 - y1 * 2, 32 + 32 - x0 * 2, 32 - y0 * 2]) if back else EMPTY,
             "east": face(side_uv(z1 - z0, y1 - y0)), "west": face(side_uv(z1 - z0, y1 - y0)),
             "up": face(side_uv(x1 - x0, z1 - z0)), "down": face(side_uv(x1 - x0, z1 - z0))}
    els.append({"name": name, "box_uv": False, "rescale": False, "locked": False, "render_order": "default",
                "allow_mirror_modeling": True, "from": [x0, y0, z0], "to": [x1, y1, z1], "autouv": 0, "color": 1,
                "origin": [8, 8, 8], "faces": faces, "type": "cube", "uuid": U(), "light_emission": 15})
    return els[-1]["uuid"]
groups = {}
# espessura de cada degrau (z): 1 = 7..9; depois placas de 0,75 px na frente e atras (total 6,5 px no miolo)
ZR = {1: (7, 9), 2: (6.25, 7, 9, 9.75), 3: (5.5, 6.25, 9.75, 10.5), 4: (4.75, 5.5, 10.5, 11.25)}
for lv in (1, 2, 3, 4):
    m = [[level[y][x] >= lv for x in range(G)] for y in range(G)]
    ids = []
    for (x0, y0, x1, y1) in rects(m):
        if lv == 1: ids.append(add(f"estrela_{lv}", x0, y0, 7, x1, y1, 9))
        else:
            za, zb, zc, zd = ZR[lv]
            ids.append(add(f"estrela_{lv}_frente", x0, y0, za, x1, y1, zb, front=True, back=False))
            ids.append(add(f"estrela_{lv}_tras", x0, y0, zc, x1, y1, zd, front=False, back=True))
    groups[f"degrau_{lv}"] = ids
# suporte (encaixe no topo do pinheiro)
sup = []
for (x0, y0, z0, x1, y1, z1) in ((7.25, 0, 7.25, 8.75, 6, 8.75), (6.5, 0, 6.5, 9.5, 0.75, 9.5)):
    i = add("suporte", x0, y0, z0, x1, y1, z1)
    for e in els:
        if e["uuid"] == i:
            for f in e["faces"].values(): f["uv"] = [32, 32, 40, 40]
            e["light_emission"] = 0
    sup.append(i)
groups["suporte"] = sup

b = io.BytesIO(); T.save(b, "PNG")
outliner = []; gl = []
for name, ids in groups.items():
    g = U(); gl.append({"name": name, "uuid": g, "export": True, "locked": False, "origin": [8, 8, 8], "rotation": [0, 0, 0],
                        "color": 0, "visibility": True, "isOpen": False, "children": []})
    outliner.append({"uuid": g, "isOpen": False, "children": ids})
model = {"meta": {"format_version": "5.0", "model_format": "java_block", "box_uv": False}, "name": "christmas_star", "parent": "",
         "ambientocclusion": False, "front_gui_light": False, "visible_box": [1, 1, 0],
         "resolution": {"width": 64, "height": 64}, "elements": els, "groups": gl, "outliner": outliner,
         "textures": [{"name": "christmas_star", "path": "", "folder": "block", "namespace": "binoschristmas", "id": "0",
                       "width": 64, "height": 64, "uv_width": 64, "uv_height": 64, "particle": True, "render_mode": "default",
                       "visible": True, "internal": True, "saved": True, "uuid": U(), "source": "data:image/png;base64," + base64.b64encode(b.getvalue()).decode()}],
         "display": {"gui": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [0.9, 0.9, 0.9]},
                     "ground": {"rotation": [0, 0, 0], "translation": [0, 2, 0], "scale": [0.5, 0.5, 0.5]},
                     "fixed": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [1, 1, 1]},
                     "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.375, 0.375, 0.375]},
                     "firstperson_righthand": {"rotation": [0, 45, 0], "translation": [0, 0, 0], "scale": [0.4, 0.4, 0.4]}}}
json.dump(model, open(os.path.join(D, "christmas_star.bbmodel"), "w"))
print(len(els), "cubos")
for y in range(G - 1, -1, -1): print("".join(" .:+#"[level[y][x]] for x in range(G)))
