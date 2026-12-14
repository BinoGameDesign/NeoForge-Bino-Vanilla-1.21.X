# OBSOLETO (14/12): substituido por gen_chimney_v2.py. NAO RODAR (apagaria os modelos novos).
# Christmas+ (08/12): RASCUNHO da lareira, do tubo e do topo da chamine (Blockbench "Java Block") para o Bino editar.
# Rodar UMA vez (sobrescreve os .bbmodel):  python3 tools/blockbench/christmas/chimney/gen_chimney.py
# Depois de editar no Blockbench, passar para o jogo com bbmodel_to_block_json.py (ver LEIA-ME no fim deste arquivo).
import base64, io, json, os, random, uuid
from PIL import Image

D = os.path.dirname(os.path.abspath(__file__))
def U(): return str(uuid.uuid4())
random.seed(12)

def img(w, h, fn):
    im = Image.new("RGBA", (w, h)); px = im.load()
    for y in range(h):
        for x in range(w): px[x, y] = fn(x, y)
    return im
def n(c, a=8): return tuple(max(0, min(255, v + random.randint(-a, a))) for v in c) + (255,)

def bricks(base, mortar, dark):
    def f(x, y):
        row = y // 4; off = 4 if row % 2 else 0
        if y % 4 == 3 or (x + off) % 8 == 7: return n(mortar, 5)
        c = base if ((x + off) // 8 + row) % 3 else dark
        return n(c, 9)
    return img(16, 16, f)
T = {
    "fireplace_brick": bricks((150, 62, 48), (196, 184, 170), (128, 52, 40)),
    "fireplace_hearth": img(16, 16, lambda x, y: n((120, 116, 112) if (x // 8 + y // 8) % 2 else (104, 100, 98), 6) if x % 8 and y % 8 else n((70, 68, 66), 4)),
    "fireplace_soot": img(16, 16, lambda x, y: n((40, 30, 28), 6)),
    "fireplace_mantel": img(16, 16, lambda x, y: n((98, 62, 34) if y % 4 else (74, 46, 24), 6)),
    "fireplace_log": img(16, 16, lambda x, y: n((150, 110, 70), 6) if 2 <= x <= 13 and 2 <= y <= 13 and ((x - 7.5) ** 2 + (y - 7.5) ** 2) % 9 > 2 else n((92, 66, 40), 6)),
    "chimney_brick": bricks((160, 70, 54), (200, 190, 176), (134, 58, 44)),
    "chimney_cap": img(16, 16, lambda x, y: n((96, 94, 92) if (x + y) % 5 else (80, 78, 76), 5)),
    "chimney_cap_top": img(16, 16, lambda x, y: n((22, 18, 18), 3) if 3 <= x <= 12 and 3 <= y <= 12 else n((96, 94, 92), 5)),
}
# chama animada: 4 quadros de 16x16 empilhados
fl = Image.new("RGBA", (16, 64), (0, 0, 0, 0)); fp = fl.load()
for k in range(4):
    for y in range(16):
        for x in range(16):
            cx = 8 + ((k * 3 + y) % 5 - 2) * 0.4
            w = (y / 15) * 6.5 * (0.85 + 0.15 * ((k + x) % 3) / 2)
            if abs(x + 0.5 - cx) < w and y > 2 + (k % 2):
                t = abs(x + 0.5 - cx) / max(0.1, w)
                c = (255, 240, 150) if t < 0.35 and y > 8 else ((255, 160, 40) if t < 0.7 else (220, 70, 20))
                fp[x, y + 16 * k] = c + (255,)
T["fireplace_flame"] = fl

def tex_entry(name, im, frames=1):
    b = io.BytesIO(); im.save(b, "PNG")
    return {"name": name + ".png", "path": "", "folder": "block", "namespace": "binoschristmas", "id": "0", "width": im.width,
            "height": im.height, "uv_width": 16, "uv_height": 16, "particle": False, "render_mode": "default", "render_sides": "auto",
            "frame_time": 2 if frames > 1 else 1, "visible": True, "internal": True, "saved": True, "uuid": U(),
            "source": "data:image/png;base64," + base64.b64encode(b.getvalue()).decode()}

def model(name, texnames, cubes):
    textures = [tex_entry(t, T[t], 4 if t == "fireplace_flame" else 1) for t in texnames]
    for i, t in enumerate(textures): t["id"] = str(i)
    textures[0]["particle"] = True
    els = []
    for c in cubes:
        nm, fr, to, faces = c[:4]; opt = c[4] if len(c) > 4 else {}
        fs = {}
        for f in ("north", "east", "south", "west", "up", "down"):
            t = faces.get(f, faces.get("all"))
            if t is None: continue
            # uv pela posicao do cubo (como o "auto UV" do Blockbench)
            x0, y0, z0 = fr; x1, y1, z1 = to
            uv = {"north": [16 - x1, 16 - y1, 16 - x0, 16 - y0], "south": [x0, 16 - y1, x1, 16 - y0],
                  "east": [16 - z1, 16 - y1, 16 - z0, 16 - y0], "west": [z0, 16 - y1, z1, 16 - y0],
                  "up": [x0, z0, x1, z1], "down": [x0, 16 - z1, x1, 16 - z0]}[f]
            uv = [max(0, min(16, v)) for v in uv]
            if t == "fireplace_flame": uv = [0, 0, 16, 16]
            fs[f] = {"uv": uv, "texture": texnames.index(t)}
        e = {"name": nm, "box_uv": False, "rescale": False, "locked": False, "shade": opt.get("shade", True), "export": True,
             "from": fr, "to": to, "autouv": 0, "color": 0, "origin": [8, 8, 8], "faces": fs, "type": "cube", "uuid": U()}
        els.append(e)
    m = {"meta": {"format_version": "4.10", "model_format": "java_block", "box_uv": False}, "name": name, "parent": "",
         "ambientocclusion": True, "front_gui_light": False, "visible_box": [1, 1, 0], "resolution": {"width": 16, "height": 16},
         "elements": els, "outliner": [e["uuid"] for e in els], "textures": textures,
         "display": {"gui": {"rotation": [30, 225, 0], "scale": [0.625, 0.625, 0.625]},
                     "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.375, 0.375, 0.375]},
                     "firstperson_righthand": {"rotation": [0, 45, 0], "scale": [0.4, 0.4, 0.4]},
                     "ground": {"translation": [0, 3, 0], "scale": [0.25, 0.25, 0.25]}, "fixed": {"scale": [0.5, 0.5, 0.5]}}}
    json.dump(m, open(os.path.join(D, name + ".bbmodel"), "w"))

B, H, S, M, L = "fireplace_brick", "fireplace_hearth", "fireplace_soot", "fireplace_mantel", "fireplace_log"
# lareira virada para o norte (frente em z = 0); a boca fica entre x 3..13 e y 2..11
fire_cubes = [
    ("base", [0, 0, 0], [16, 2, 16], {"all": H}),
    ("fundo", [0, 2, 12], [16, 14, 16], {"all": B, "north": S}),
    ("lado_e", [0, 2, 0], [3, 14, 12], {"all": B, "east": S}),
    ("lado_d", [13, 2, 0], [16, 14, 12], {"all": B, "west": S}),
    ("verga", [3, 11, 0], [13, 14, 12], {"all": B, "down": S}),
    ("prateleira", [0, 14, 0], [16, 16, 16], {"all": M}),
    ("tora_1", [4, 2, 5], [12, 4, 7], {"all": L}),
    ("tora_2", [5, 2, 8], [11, 4, 10], {"all": L}),
    ("tora_3", [6, 4, 6], [10, 5.5, 9], {"all": L}),
]
model("fireplace", [B, H, S, M, L], fire_cubes)
model("fireplace_lit", [B, H, S, M, L, "fireplace_flame"], fire_cubes + [
    ("chama_1", [3.5, 3, 7], [12.5, 11, 7], {"north": "fireplace_flame", "south": "fireplace_flame"}, {"shade": False}),
    ("chama_2", [8, 3, 4], [8, 10, 10], {"east": "fireplace_flame", "west": "fireplace_flame"}, {"shade": False}),
])
C, CC, CT = "chimney_brick", "chimney_cap", "chimney_cap_top"
model("chimney_pipe", [C], [("tubo", [2, 0, 2], [14, 16, 14], {"north": C, "south": C, "east": C, "west": C})])
model("chimney_top", [C, CC, CT], [
    ("tubo", [2, 0, 2], [14, 12, 14], {"north": C, "south": C, "east": C, "west": C, "down": C}),
    ("coroa", [1, 12, 1], [15, 15, 15], {"all": CC, "up": CT}),
    ("chapeu_pe_1", [3, 15, 3], [4, 17, 4], {"all": CC}),
    ("chapeu_pe_2", [12, 15, 12], [13, 17, 13], {"all": CC}),
])
print("ok: fireplace, fireplace_lit, chimney_pipe, chimney_top")
