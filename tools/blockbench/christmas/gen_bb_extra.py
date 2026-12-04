# Christmas+ (04/12): rascunhos em .bbmodel para o Bino editar no Blockbench (lidos DIRETO pelo jogo, sem converter):
#   christmas_lights_3d.bbmodel  (formato Modded Entity, como o Bino pediu): rolo de pisca-pisca na mao
#   candy_ball.bbmodel           (formato Java Block): a bola doce da bengala (antes era a bola de neve)
# Rodar da raiz SO UMA VEZ (sobrescreve):  python3 tools/blockbench/christmas/gen_bb_extra.py
# Depois de editar no Blockbench, salve por cima em tools/blockbench/christmas/ e rode sync_bbmodels.py.
import base64, io, json, math, os, uuid
from PIL import Image, ImageDraw
D = os.path.dirname(os.path.abspath(__file__))
def U(): return str(uuid.uuid4())

def png64(im):
    b = io.BytesIO(); im.save(b, "PNG"); return "data:image/png;base64," + base64.b64encode(b.getvalue()).decode()

def tex_entry(name, folder, im):
    return {"name": name, "path": "", "folder": folder, "namespace": "binoschristmas", "id": "0", "width": im.width, "height": im.height,
            "uv_width": im.width, "uv_height": im.height, "particle": True, "render_mode": "default", "render_sides": "auto",
            "visible": True, "internal": True, "saved": True, "uuid": U(), "source": png64(im)}

def cube(name, frm, to, uvs, rot=(0, 0, 0), origin=None, inflate=0):
    # uvs: um retangulo [u0, v0, u1, v1] para todas as faces, ou dict por face
    faces = {}
    for f in ("north", "east", "south", "west", "up", "down"):
        r = uvs[f] if isinstance(uvs, dict) else uvs
        faces[f] = {"uv": list(r), "texture": 0}
    o = origin or [(a + b) / 2 for a, b in zip(frm, to)]
    return {"name": name, "box_uv": False, "rescale": False, "locked": False, "export": True, "from": list(frm), "to": list(to),
            "autouv": 0, "color": 0, "inflate": inflate, "rotation": list(rot), "origin": list(o), "faces": faces, "type": "cube", "uuid": U()}

def write(path, fmt, name, elements, groups_tree, im, folder, display=None, res=16):
    groups, outliner = [], []
    def build(node):
        if isinstance(node, str): return node
        g = {"name": node["name"], "uuid": U(), "export": True, "origin": node.get("origin", [0, 0, 0]), "rotation": [0, 0, 0],
             "color": 0, "children": [], "isOpen": True}
        groups.append(g)
        return {"uuid": g["uuid"], "isOpen": True, "children": [build(c) for c in node["children"]]}
    for n in groups_tree: outliner.append(build(n))
    m = {"meta": {"format_version": "5.0", "model_format": fmt, "box_uv": False}, "name": name, "model_identifier": name,
         "visible_box": [1, 1, 0], "resolution": {"width": res, "height": res}, "elements": elements, "groups": groups,
         "outliner": outliner, "textures": [tex_entry(name if folder != "block" else name, folder, im)], "animations": []}
    if fmt == "java_block": m["java_block_version"] = "1.21.1"
    if display: m["display"] = display
    json.dump(m, open(path, "w"))
    print("ok", path, len(elements), "cubos")

# ---------------------------------------------------------------- pisca-pisca (Modded Entity: centro em 0, chao em 0)
im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
d = ImageDraw.Draw(im)
d.rectangle([0, 0, 3, 3], fill=(32, 78, 40, 255)); d.point([(1, 1), (2, 2)], fill=(48, 104, 56, 255))     # fio
COLS = [(230, 40, 40), (250, 200, 40), (60, 200, 70), (60, 120, 240), (240, 240, 240)]
for k, c in enumerate(COLS):                                                                              # lampadas
    x = 4 + (k % 3) * 4; y = 0 if k < 3 else 4
    d.rectangle([x, y, x + 3, y + 3], fill=c + (255,)); d.point([(x + 1, y + 1)], fill=(255, 255, 255, 255))
d.rectangle([0, 8, 3, 11], fill=(30, 30, 30, 255)); d.rectangle([4, 8, 7, 11], fill=(150, 150, 150, 255))  # soquete, plugue
els, wire, bulbs = [], [], []
R, CY, N = 4.6, 8.0, 14
for i in range(N):   # rolo de fio em pe (dois aneis um pouco tortos)
    for ring, (dz, tilt) in enumerate(((-0.8, 6), (0.8, -8))):
        a = i / N * 360
        x, y = math.cos(math.radians(a)) * R, CY + math.sin(math.radians(a)) * R
        seg = 2 * math.pi * R / N + 0.3
        e = cube(f"fio_{ring}_{i}", (x - 0.5, y - seg / 2, dz - 0.5), (x + 0.5, y + seg / 2, dz + 0.5), [0, 0, 4, 4], rot=(tilt, 0, a), origin=[x, y, dz])
        els.append(e); wire.append(e["uuid"])
for i in range(7):   # lampadas apontando para fora
    a = i / 7 * 360 + 20
    x, y = math.cos(math.radians(a)) * (R + 1.3), CY + math.sin(math.radians(a)) * (R + 1.3)
    c = COLS[i % 5]; k = i % 5; ux = 4 + (k % 3) * 4; vy = 0 if k < 3 else 4
    e = cube(f"lampada_{i}", (x - 0.7, y - 1.0, -0.7 + (0.8 if i % 2 else -0.8)), (x + 0.7, y + 1.0, 0.7 + (0.8 if i % 2 else -0.8)),
             [ux, vy, ux + 4, vy + 4], rot=(0, 0, a - 90), origin=[x, y, 0.8 if i % 2 else -0.8])
    els.append(e); bulbs.append(e["uuid"])
# ponta solta com o plugue
tail = [cube("fio_solto_0", (R - 0.5, 1.5, -0.5), (R + 0.5, 6.0, 0.5), [0, 0, 4, 4], rot=(0, 0, 10), origin=[R, 6, 0]),
        cube("plugue", (R - 0.2, 0.0, -1.0), (R + 1.8, 2.0, 1.0), [4, 8, 8, 12], rot=(0, 0, 10), origin=[R, 6, 0])]
els += tail
write(os.path.join(D, "christmas_lights_3d.bbmodel"), "modded_entity", "christmas_lights_3d", els,
      [{"name": "rolo", "origin": [0, CY, 0], "children": [{"name": "fio", "origin": [0, CY, 0], "children": wire},
                                                         {"name": "lampadas", "origin": [0, CY, 0], "children": bulbs},
                                                         {"name": "ponta", "origin": [R, 6, 0], "children": [t["uuid"] for t in tail]}]}],
      im, "item")
im.save(os.path.join(D, "christmas_lights_3d.png"))

# ---------------------------------------------------------------- bola doce (Java Block: centro em 8, 8, 8)
im = Image.new("RGBA", (16, 16), (250, 250, 250, 255))
d = ImageDraw.Draw(im)
for k in range(-16, 32, 6):   # listras vermelhas em diagonal (bala de menta)
    d.polygon([(k, 0), (k + 3, 0), (k + 3 + 16, 16), (k + 16, 16)], fill=(220, 30, 40, 255))
els = [cube("bola_x", (4, 5, 5), (12, 11, 11), [0, 0, 16, 16]), cube("bola_y", (5, 4, 5), (11, 12, 11), [0, 0, 16, 16]),
       cube("bola_z", (5, 5, 4), (11, 11, 12), [0, 0, 16, 16]), cube("brilho", (6, 10.6, 6), (8, 12.2, 8), [0, 0, 2, 2])]
write(os.path.join(D, "candy_ball.bbmodel"), "java_block", "candy_ball", els, [], im, "entity",
      display={"ground": {"scale": [0.5, 0.5, 0.5]}})
im.save(os.path.join(D, "candy_ball.png"))
