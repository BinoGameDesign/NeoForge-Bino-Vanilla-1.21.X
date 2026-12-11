# Christmas+ (10/12): .bbmodel para o Bino redesenhar:
#   - christmas_leaves.bbmodel (Java Block): folha decorada = cubo + casca fofa + camada das luzinhas (que brilha);
#   - present_<tamanho>.bbmodel: OBSOLETO (11/12). Os presentes agora vem do modelo do Bino: present_sizes.py + present_split.py.
#     Esta parte so roda com --presentes-antigos (senao apagaria os modelos novos).
#     Ossos: body, body_pattern, ribbon, lid (tampa) > lid_pattern, lid_ribbon, bow (laco).
#     Texturas: 0 = papel, 1 = fita, 2 = estampa (exemplo: listras). Tudo em CINZA: o jogo pinta com as cores do tear.
# Rodar uma vez (sobrescreve):  python3 tools/blockbench/christmas/presents/gen_present_leaves_bb.py
import base64, io, json, os, uuid
from PIL import Image

D = os.path.dirname(os.path.abspath(__file__))
A = "christmas/src/main/resources/assets/binoschristmas/textures"
def U(): return str(uuid.uuid4())
def tex(path, name, folder, i, w=16, h=16):
    im = Image.open(path); b = io.BytesIO(); im.save(b, "PNG")
    return {"name": name + ".png", "path": "", "folder": folder, "namespace": "binoschristmas", "id": str(i), "width": im.width, "height": im.height,
            "uv_width": w, "uv_height": h, "particle": i == 0, "render_mode": "default", "render_sides": "auto", "visible": True,
            "internal": True, "saved": True, "uuid": U(), "source": "data:image/png;base64," + base64.b64encode(b.getvalue()).decode()}

def faces(fr, to, t, full=False):
    x0, y0, z0 = fr; x1, y1, z1 = to
    def r(a, b): return max(0.0, min(16.0, a)), max(0.0, min(16.0, b))
    if full: uv = {f: [0, 0, 16, 16] for f in ("north", "east", "south", "west", "up", "down")}
    else:
        w, h, d = x1 - x0, y1 - y0, z1 - z0
        uv = {"north": [0, 0, min(16, w), min(16, h)], "south": [0, 0, min(16, w), min(16, h)], "east": [0, 0, min(16, d), min(16, h)],
              "west": [0, 0, min(16, d), min(16, h)], "up": [0, 0, min(16, w), min(16, d)], "down": [0, 0, min(16, w), min(16, d)]}
    return {f: {"uv": [round(v, 3) for v in u], "texture": t} for f, u in uv.items()}

def el(name, fr, to, t, rot=(0, 0, 0), origin=None, inflate=0, full=False, light=0):
    return {"name": name, "box_uv": False, "rescale": False, "locked": False, "export": True, "light_emission": light,
            "from": [round(v, 3) for v in fr], "to": [round(v, 3) for v in to], "autouv": 0, "color": 0, "inflate": inflate,
            "rotation": list(rot), "origin": origin or [(a + b) / 2 for a, b in zip(fr, to)], "faces": faces(fr, to, t, full), "type": "cube", "uuid": U()}

# ---------------------------------------------------------------- folha decorada
S = 2.5
leaves = [el("folhas", [0, 0, 0], [16, 16, 16], 0, full=True),
          el("casca_fofa", [-S, -S, -S], [16 + S, 16 + S, 16 + S], 0, full=True),
          el("luzinhas", [-0.02, -0.02, -0.02], [16.02, 16.02, 16.02], 1, full=True, light=15)]
for f in leaves[0]["faces"]: leaves[0]["faces"][f]["cullface"] = f
m = {"meta": {"format_version": "4.10", "model_format": "java_block", "box_uv": False}, "name": "christmas_leaves", "parent": "",
     "ambientocclusion": True, "front_gui_light": False, "visible_box": [1, 1, 0], "resolution": {"width": 16, "height": 16},
     "elements": leaves, "outliner": [e["uuid"] for e in leaves],
     "textures": [tex(f"{A}/block/christmas_leaves.png", "christmas_leaves", "block", 0), tex(f"{A}/block/christmas_leaves_lights.png", "christmas_leaves_lights", "block", 1)]}
json.dump(m, open(os.path.join(D, "christmas_leaves.bbmodel"), "w"))

# ---------------------------------------------------------------- presentes (mesma conta do PresentRenderer)
import sys
if "--presentes-antigos" not in sys.argv:
    print("ok: christmas_leaves"); sys.exit()
SIZES = {"tiny": (5, 5, 5), "small": (8, 7, 8), "block": (12, 11, 12), "long": (15, 5, 7), "flat": (13, 6, 13), "huge": (32, 24, 32)}
for name, (w, h, d) in SIZES.items():
    lidH = max(1.2, h * 0.2); rb = min(max(min(w, d) * 0.18, 0.8), 3); s = max(1.0, rb)
    els, groups = [], []
    def group(gname, origin, children, rot=(0, 0, 0)):
        g = {"name": gname, "uuid": U(), "export": True, "origin": list(origin), "rotation": list(rot), "color": 0, "isOpen": True, "visibility": True}
        groups.append(g); return {"uuid": g["uuid"], "isOpen": True, "children": children}
    def add(*a, **k):
        e = el(*a, **k); els.append(e); return e["uuid"]
    body = add("caixa", [-w / 2, 0, -d / 2], [w / 2, h - lidH, d / 2], 0)
    body_p = add("caixa_estampa", [-w / 2, 0, -d / 2], [w / 2, h - lidH, d / 2], 2, inflate=0.02)
    rib = [add("fita_x", [-w / 2 - 0.45, -0.02, -rb / 2], [w / 2 + 0.45, h - lidH + 0.05, rb / 2], 1),
           add("fita_z", [-rb / 2, -0.02, -d / 2 - 0.45], [rb / 2, h - lidH + 0.05, d / 2 + 0.45], 1)]
    lid = add("tampa", [-w / 2 - 0.4, h - lidH, -d / 2 - 0.4], [w / 2 + 0.4, h, d / 2 + 0.4], 0)
    lid_p = add("tampa_estampa", [-w / 2 - 0.4, h - lidH, -d / 2 - 0.4], [w / 2 + 0.4, h, d / 2 + 0.4], 2, inflate=0.02)
    lid_r = [add("fita_tampa_x", [-w / 2 - 0.5, h - lidH - 0.05, -rb / 2], [w / 2 + 0.5, h + 0.06, rb / 2], 1),
             add("fita_tampa_z", [-rb / 2, h - lidH - 0.05, -d / 2 - 0.5], [rb / 2, h + 0.06, d / 2 + 0.5], 1)]
    bow = [add("alca_d", [0, h, -s * 0.3], [s * 1.7, h + s * 1.3, s * 0.3], 1, rot=(0, 35, -30), origin=[0, h, 0]),
           add("alca_e", [-s * 1.7, h, -s * 0.3], [0, h + s * 1.3, s * 0.3], 1, rot=(0, -35, 30), origin=[0, h, 0]),
           add("no", [-s * 0.45, h, -s * 0.45], [s * 0.45, h + s * 0.8, s * 0.45], 1)]
    out = [group("root", (0, 0, 0), [
        group("body", (0, 0, 0), [body]), group("body_pattern", (0, 0, 0), [body_p]), group("ribbon", (0, 0, 0), rib),
        group("lid", (0, h - lidH, d / 2), [lid, group("lid_pattern", (0, h - lidH, 0), [lid_p]), group("lid_ribbon", (0, h - lidH, 0), lid_r),
                                            group("bow", (0, h, 0), bow)])])]
    m = {"meta": {"format_version": "5.0", "model_format": "modded_entity", "box_uv": False}, "name": f"present_{name}",
         "model_identifier": f"present_{name}", "visible_box": [2, 2, 0], "resolution": {"width": 16, "height": 16},
         "elements": els, "groups": groups, "outliner": out, "animations": [],
         "textures": [tex(f"{A}/entity/present/paper.png", "paper", "entity/present", 0), tex(f"{A}/entity/present/ribbon.png", "ribbon", "entity/present", 1),
                      tex(f"{A}/entity/present/pattern_stripes.png", "pattern_stripes", "entity/present", 2)]}
    json.dump(m, open(os.path.join(D, f"present_{name}.bbmodel"), "w"))
print("ok: christmas_leaves +", ", ".join("present_" + n for n in SIZES))
