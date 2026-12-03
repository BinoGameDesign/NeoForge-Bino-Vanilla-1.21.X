# Gera o dire_wolf.bbmodel (03/12): BASE ORIGINAL de um lobo gigante de montaria, no estilo blocado do Minecraft,
# para o Bino trabalhar por cima no Blockbench. Box UV 128x128, textura simples pintada por codigo (pelagem com ruido).
# Ossos prontos para animar: root > body > (neck > head > jaw, ears), legs x4 (com joelho nas de tras), tail.
# Rodar: python3 tools/blockbench/dire_wolf/gerar_dire_wolf.py
import json, uuid, base64, io, random, os
import numpy as np
from PIL import Image

random.seed(3)
TW = TH = 128
HERE = os.path.dirname(os.path.abspath(__file__))

FUR = (112, 103, 93); DARK = (66, 60, 55); LIGHT = (156, 146, 130); PAW = (70, 64, 58); CLAW = (38, 35, 33)

# (nome, osso, from, to, cor)   -- o lobo olha para o norte (-z), pes no y=0
CUBES = [
    ("body",        "body",    (-6, 13, -10), (6, 25, 12), FUR),
    ("ruff",        "body",    (-7, 12, -13), (7, 26, -4), LIGHT),
    ("back_fur",    "body",    (-4, 25, -12), (4, 28, 4),  DARK),
    ("back_fur2",   "body",    (-2, 28, -10), (2, 30, -1), DARK),
    ("hip_fur",     "body",    (-6, 24, 4),   (6, 26, 12), DARK),
    ("neck",        "neck",    (-4, 19, -18), (4, 27, -11), FUR),
    ("head",        "head",    (-5, 19, -25), (5, 28, -17), FUR),
    ("snout",       "head",    (-3, 19, -31), (3, 24, -25), LIGHT),
    ("nose",        "head",    (-1, 23, -32), (1, 25, -30), CLAW),
    ("brow",        "head",    (-5, 26, -26), (5, 28, -24), DARK),
    ("ear_left",    "ear_left",  (1, 28, -21), (4, 33, -19), DARK),
    ("ear_right",   "ear_right", (-4, 28, -21), (-1, 33, -19), DARK),
    ("jaw",         "jaw",     (-2, 17, -30), (2, 19, -24), LIGHT),
    ("leg_fl",      "leg_front_left",  (1, 2, -9), (5, 15, -5), FUR),
    ("paw_fl",      "leg_front_left",  (1, 0, -10), (5, 2, -5), PAW),
    ("leg_fr",      "leg_front_right", (-5, 2, -9), (-1, 15, -5), FUR),
    ("paw_fr",      "leg_front_right", (-5, 0, -10), (-1, 2, -5), PAW),
    ("thigh_bl",    "leg_back_left",   (1, 10, 5), (6, 20, 12), FUR),
    ("shin_bl",     "shin_back_left",  (1, 2, 7), (5, 11, 11), FUR),
    ("paw_bl",      "shin_back_left",  (1, 0, 5), (5, 2, 11), PAW),
    ("thigh_br",    "leg_back_right",  (-6, 10, 5), (-1, 20, 12), FUR),
    ("shin_br",     "shin_back_right", (-5, 2, 7), (-1, 11, 11), FUR),
    ("paw_br",      "shin_back_right", (-5, 0, 5), (-1, 2, 11), PAW),
    ("tail",        "tail",    (-2, 18, 12), (2, 23, 22), FUR),
    ("tail_tip",    "tail",    (-2, 17, 22), (2, 22, 28), DARK),
]
# ossos: (nome, pai, pivo, rotacao)
BONES = [
    ("root", None, (0, 0, 0), (0, 0, 0)),
    ("body", "root", (0, 18, 0), (0, 0, 0)),
    ("neck", "body", (0, 23, -11), (0, 0, 0)),
    ("head", "neck", (0, 23, -18), (0, 0, 0)),
    ("jaw", "head", (0, 19, -24), (0, 0, 0)),
    ("ear_left", "head", (2.5, 28, -20), (0, 0, 0)),
    ("ear_right", "head", (-2.5, 28, -20), (0, 0, 0)),
    ("leg_front_left", "body", (3, 15, -7), (0, 0, 0)),
    ("leg_front_right", "body", (-3, 15, -7), (0, 0, 0)),
    ("leg_back_left", "body", (3.5, 19, 8), (0, 0, 0)),
    ("shin_back_left", "leg_back_left", (3, 11, 9), (0, 0, 0)),
    ("leg_back_right", "body", (-3.5, 19, 8), (0, 0, 0)),
    ("shin_back_right", "leg_back_right", (-3, 11, 9), (0, 0, 0)),
    ("tail", "body", (0, 22, 12), (35, 0, 0)),
]

def u4():
    return str(uuid.uuid4())

# ---- empacota o box UV
sizes = []
for name, bone, f, t, col in CUBES:
    w, h, d = t[0] - f[0], t[1] - f[1], t[2] - f[2]
    sizes.append((name, w, h, d))
order = sorted(range(len(CUBES)), key=lambda i: -(sizes[i][3] + sizes[i][2]))
uv = {}
x = y = rowh = 0
for i in order:
    _, w, h, d = sizes[i]
    fw, fh = 2 * (d + w), d + h
    if x + fw > TW:
        x = 0; y += rowh; rowh = 0
    uv[i] = (x, y)
    x += fw; rowh = max(rowh, fh)
assert y + rowh <= TH, "textura pequena demais"

# ---- pinta a textura
img = np.zeros((TH, TW, 4), np.uint8)
def paint(x0, y0, x1, y1, col, top=False, belly=False):
    for yy in range(y0, y1):
        for xx in range(x0, x1):
            n = random.randint(-9, 9)
            streak = 6 if (xx * 7 + yy * 3) % 11 == 0 else 0
            c = [max(0, min(255, col[k] + n - streak + (8 if top else 0) + (18 if belly else 0))) for k in range(3)]
            img[yy, xx] = (*c, 255)

for i, (name, bone, f, t, col) in enumerate(CUBES):
    _, w, h, d = sizes[i]
    u, v = uv[i]
    paint(u + d, v, u + d + w, v + d, col, top=True)                  # cima
    paint(u + d + w, v, u + d + 2 * w, v + d, LIGHT if col == FUR else col, belly=col == FUR)   # baixo (barriga)
    paint(u, v + d, u + 2 * (d + w), v + d + h, col)                   # lados
    if name.startswith("paw"):   # garras na frente da pata (norte)
        for k in range(w):
            if k % 2 == 0:
                img[v + d + h - 1, u + d + k] = (*CLAW, 255)
                img[v + d + h - 2, u + d + k] = (*CLAW, 255)
    if name == "head":   # olhos ambar na frente da cabeca
        ey = v + d + 2
        for ex in (u + d + 1, u + d + w - 3):
            img[ey, ex] = (232, 168, 40, 255); img[ey, ex + 1] = (232, 168, 40, 255)
            img[ey + 1, ex] = (20, 18, 16, 255); img[ey + 1, ex + 1] = (232, 168, 40, 255)
    if name == "jaw":   # dentes
        for k in range(w):
            if k % 2 == 0: img[v + d, u + d + k] = (236, 232, 220, 255)

buf = io.BytesIO(); Image.fromarray(img, "RGBA").save(buf, "PNG")
Image.fromarray(img, "RGBA").save(os.path.join(HERE, "dire_wolf.png"))
tex64 = base64.b64encode(buf.getvalue()).decode()

# ---- elementos
elements = []; cube_uuid = {}
for i, (name, bone, f, t, col) in enumerate(CUBES):
    _, w, h, d = sizes[i]
    u, v = uv[i]
    faces = {
        "north": [u + d, v + d, u + d + w, v + d + h],
        "east": [u, v + d, u + d, v + d + h],
        "south": [u + 2 * d + w, v + d, u + 2 * d + 2 * w, v + d + h],
        "west": [u + d + w, v + d, u + 2 * d + w, v + d + h],
        "up": [u + d + w, v + d, u + d, v],
        "down": [u + d + 2 * w, v, u + d + w, v + d],
    }
    cu = u4(); cube_uuid[i] = cu
    elements.append({"name": name, "box_uv": True, "render_order": "default", "locked": False, "export": True, "scope": 0,
                     "allow_mirror_modeling": True, "from": list(f), "to": list(t), "autouv": 0, "color": i % 8,
                     "origin": [0, 0, 0], "uv_offset": [u, v],
                     "faces": {k: {"uv": fv, "texture": 0} for k, fv in faces.items()}, "type": "cube", "uuid": cu})

# ---- ossos (groups + outliner)
groups = []; gnode = {}
for name, parent, pivot, rot in BONES:
    gu = u4()
    groups.append({"name": name, "uuid": gu, "export": True, "locked": False, "scope": 0, "selected": False, "visibility": True,
                   "_static": {"properties": {}, "temp_data": {}}, "origin": list(pivot), "rotation": list(rot), "color": 0,
                   "children": [], "reset": False, "shade": True, "mirror_uv": False, "autouv": 0, "isOpen": True,
                   "primary_selected": False})
    gnode[name] = {"uuid": gu, "isOpen": True, "children": []}
for i, (name, bone, f, t, col) in enumerate(CUBES):
    gnode[bone]["children"].append(cube_uuid[i])
for name, parent, pivot, rot in BONES:
    if parent: gnode[parent]["children"].append(gnode[name])

model = {
    "meta": {"format_version": "5.0", "model_format": "modded_entity", "box_uv": True},
    "name": "dire_wolf", "model_identifier": "dire_wolf", "modded_entity_entity_class": "", "modded_entity_version": "1.17",
    "modded_entity_flip_y": True, "visible_box": [1.6, 2.2, 1.1], "variable_placeholders": "", "multi_file_ruleset": "",
    "variable_placeholder_buttons": [], "timeline_setups": [], "unhandled_root_fields": {},
    "resolution": {"width": TW, "height": TH},
    "elements": elements, "groups": groups, "outliner": [gnode["root"]],
    "textures": [{"name": "dire_wolf.png", "path": "", "folder": "", "namespace": "", "id": "0", "group": "", "scope": 0,
                  "width": TW, "height": TH, "uv_width": TW, "uv_height": TH, "particle": False, "use_as_default": False,
                  "layers_enabled": False, "sync_to_project": "", "file_format": "png", "render_mode": "default",
                  "render_sides": "auto", "wrap_mode": "limited", "pbr_channel": "color", "fps": 7, "force_translucent": False,
                  "frame_time": 1, "frame_order_type": "loop", "frame_order": "", "frame_interpolate": False, "visible": True,
                  "internal": True, "saved": True, "uuid": u4(), "source": "data:image/png;base64," + tex64}],
    "animations": [],
}
json.dump(model, open(os.path.join(HERE, "dire_wolf.bbmodel"), "w"), indent=1)
print("ok:", len(elements), "cubos,", len(groups), "ossos")
