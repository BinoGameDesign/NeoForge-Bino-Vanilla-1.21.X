# Christmas+: biscoito de gengibre (quem e atingido pela bola da bengala vira isso). Rascunho para o Bino refinar.
# Saida: tools/blockbench/christmas/gingerbread.bbmodel + gingerbread.png (e copia a textura para o mod).
# Depois de editar no Blockbench, gere o Java:
#   python3 tools/blockbench/bbmodel_to_java.py tools/blockbench/christmas/gingerbread.bbmodel com.bino.binoschristmas.client Gingerbread christmas/src/main/java/com/bino/binoschristmas/client
# e exporte a textura para christmas/src/main/resources/assets/binoschristmas/textures/entity/gingerbread.png
# Convencao: frente = -Z. Altura total 24 px (1,5 bloco); o jogo estica para a altura do mob.
import json, uuid, base64, io, math, random, shutil
from PIL import Image

U = lambda: str(uuid.uuid4())
TEX_W, TEX_H = 64, 32
rnd = random.Random(11)

BONES = [
    ("root", None, (0, 0, 0), (0, 0, 0)),
    ("leg_l", "root", (2, 8, 0), (0, 0, 10)),
    ("leg_r", "root", (-2, 8, 0), (0, 0, -10)),
    ("body", "root", (0, 8, 0), (0, 0, 0)),
    ("head", "body", (0, 16, 0), (0, 0, 0)),
    ("arm_l", "body", (4, 15, 0), (0, 0, -25)),
    ("arm_r", "body", (-4, 15, 0), (0, 0, 25)),
]
COOKIE, ICING, BUTTON_R, BUTTON_G, EYE = (184, 105, 46), (252, 248, 240), (214, 32, 44), (46, 170, 70), (40, 20, 12)
CUBES = [
    ("leg_l", "leg_l", (0.5, 0, -1), (3.5, 8, 1), COOKIE),
    ("leg_r", "leg_r", (-3.5, 0, -1), (-0.5, 8, 1), COOKIE),
    ("body", "body", (-4, 8, -1), (4, 16, 1), COOKIE),
    ("head", "head", (-3.5, 16, -1), (3.5, 23, 1), COOKIE),
    ("head", "head_top", (-2.5, 23, -1), (2.5, 24, 1), COOKIE),
    ("arm_l", "arm_l", (4, 12.5, -1), (10, 15.5, 1), COOKIE),
    ("arm_r", "arm_r", (-10, 12.5, -1), (-4, 15.5, 1), COOKIE),
    ("body", "button_1", (-0.5, 13.5, -1.5), (0.5, 14.5, -1), BUTTON_R),
    ("body", "button_2", (-0.5, 11.5, -1.5), (0.5, 12.5, -1), BUTTON_G),
    ("body", "button_3", (-0.5, 9.5, -1.5), (0.5, 10.5, -1), BUTTON_R),
]

def dims(c):
    f, t = c[2], c[3]
    return [max(1, math.ceil(t[i] - f[i] - 1e-6)) for i in range(3)]

placed = {}
x = y = shelf = 0
for c in sorted(CUBES, key=lambda c: -(dims(c)[2] + dims(c)[1])):
    w, h, d = dims(c)
    fw, fh = 2 * (w + d), d + h
    if x + fw > TEX_W: x, y, shelf = 0, y + shelf, 0
    placed[c[1]] = (x, y)
    x += fw; shelf = max(shelf, fh)
assert y + shelf <= TEX_H, "textura cheia"

img = Image.new("RGBA", (TEX_W, TEX_H), (0, 0, 0, 0))
def shade(col, k): return tuple(max(0, min(255, int(v * k))) for v in col) + (255,)
def fill(u, v, w, h, col, k, noise=0.05):
    for j in range(h):
        for i in range(w):
            n = 1 + (rnd.random() - 0.5) * 2 * noise
            img.putpixel((u + i, v + j), shade(col, k * n))
def faces(u, v, w, h, d):
    return {"up": (u + d, v, w, d), "down": (u + d + w, v, w, d), "east": (u, v + d, d, h), "north": (u + d, v + d, w, h),
            "west": (u + d + w, v + d, d, h), "south": (u + 2 * d + w, v + d, w, h)}

for c in CUBES:
    w, h, d = dims(c)
    u, v = placed[c[1]]
    fz = faces(u, v, w, h, d)
    k = {"up": 1.1, "down": 0.75, "north": 1.0, "south": 0.9, "east": 0.85, "west": 0.85}
    for name, (fu, fv, fw, fh) in fz.items():
        if fw and fh: fill(fu, fv, fw, fh, c[4], k[name], 0.02 if c[4] != COOKIE else 0.07)
    n = c[1]
    fu, fv, fw, fh = fz["north"]
    if n == "head":   # olhos e sorriso de glace
        for ex in (1, fw - 2): img.putpixel((fu + ex, fv + 2), (*EYE, 255))
        for i in range(1, fw - 1): img.putpixel((fu + i, fv + fh - 2 - (0 if i in (1, fw - 2) else -1 if False else 0)), (*ICING, 255)) if i in (1, fw - 2) else img.putpixel((fu + i, fv + fh - 1), (*ICING, 255))
    if n in ("arm_l", "arm_r"):   # glace em zigue-zague no punho
        cx = fu + (fw - 2 if n == "arm_l" else 1)
        for j in range(fh): img.putpixel((cx + (j % 2), fv + j), (*ICING, 255))
    if n in ("leg_l", "leg_r"):   # glace no tornozelo
        for i in range(fw): img.putpixel((fu + i, fv + fh - 2 + (i % 2)), (*ICING, 255))

groups, gid = [], {}
for name, parent, piv, rot in BONES:
    g = {"name": name, "uuid": U(), "export": True, "locked": False, "scope": 0, "selected": False, "visibility": True,
         "origin": list(piv), "rotation": list(rot), "color": 0, "children": [], "reset": False, "shade": True,
         "mirror_uv": False, "autouv": 0, "isOpen": True}
    groups.append(g); gid[name] = g
elements = []
for c in CUBES:
    bone, name, f, t, col = c
    u, v = placed[name]
    w, h, d = dims(c)
    fz = faces(u, v, w, h, d)
    fj = {k: {"uv": [fu, fv, fu + fw, fv + fh], "texture": 0} for k, (fu, fv, fw, fh) in fz.items()}
    e = {"name": name, "box_uv": True, "render_order": "default", "locked": False, "export": True, "scope": 0,
         "allow_mirror_modeling": True, "from": list(f), "to": list(t), "autouv": 0, "color": 0, "inflate": 0,
         "rotation": [0, 0, 0], "origin": list(gid[bone]["origin"]), "uv_offset": [u, v], "faces": fj, "type": "cube", "uuid": U()}
    elements.append(e)
for c, e in zip(CUBES, elements): gid[c[0]]["children"].append(e["uuid"])
def outline(name):
    g = gid[name]
    return {"uuid": g["uuid"], "isOpen": True, "children": list(g["children"]) + [outline(b[0]) for b in BONES if b[1] == name]}
outliner = [outline("root")]
for g in groups: g["children"] = []

def png64(im):
    b = io.BytesIO(); im.save(b, "PNG"); return "data:image/png;base64," + base64.b64encode(b.getvalue()).decode()

model = {
    "meta": {"format_version": "5.0", "model_format": "modded_entity", "box_uv": True},
    "name": "gingerbread", "model_identifier": "gingerbread", "modded_entity_entity_class": "", "modded_entity_version": "1.17",
    "modded_entity_flip_y": True, "visible_box": [1, 1.5, 0], "variable_placeholders": "", "variable_placeholder_buttons": [],
    "timeline_setups": [], "unhandled_root_fields": {}, "resolution": {"width": TEX_W, "height": TEX_H},
    "elements": elements, "groups": groups, "outliner": outliner,
    "textures": [{"name": "gingerbread.png", "path": "", "folder": "", "namespace": "", "id": "0", "group": "", "scope": 0,
                  "width": TEX_W, "height": TEX_H, "uv_width": TEX_W, "uv_height": TEX_H, "particle": False,
                  "use_as_default": False, "layers_enabled": False, "sync_to_project": "", "file_format": "png",
                  "render_mode": "default", "render_sides": "auto", "wrap_mode": "limited", "pbr_channel": "color",
                  "fps": 7, "force_translucent": False, "frame_time": 1, "frame_order_type": "loop", "frame_order": "",
                  "frame_interpolate": False, "visible": True, "internal": True, "saved": True, "uuid": U(),
                  "relative_path": "gingerbread.png", "source": png64(img)}],
    "animations": [],
}
json.dump(model, open("tools/blockbench/christmas/gingerbread.bbmodel", "w"))
img.save("tools/blockbench/christmas/gingerbread.png")
shutil.copy("tools/blockbench/christmas/gingerbread.png", "christmas/src/main/resources/assets/binoschristmas/textures/entity/gingerbread.png")
print("ok", len(elements), "cubos")
