# OBSOLETO (04/12): a bengala e o pisca-pisca agora usam o .bbmodel direto (sync_bbmodels.py). Nao rode: sobrescreveria os json.
# Christmas+: modelos 3D (formato Java Block/Item) para o Bino refinar no Blockbench. Rodar da raiz do repo:
#   python3 tools/blockbench/christmas/gen_item_models.py
# Gera os .bbmodel, as texturas e os .json do jogo:
#   candy_cane_3d      bengala doce na mao (o icone do inventario continua 2D)
#   christmas_lights_3d rolo de pisca-pisca na mao (o icone continua 2D)
#   light_bulb         cada lampada do cabo. FEITO 4x MAIOR (o jogo diminui). As faces com "tint" 0 (vidro) recebem a
#                      cor da lampada; o resto (soquete) fica com a cor da textura
#   lights_knot        o no do pisca-pisca (onde o cabo prende). Tambem 4x maior
# Depois de editar um .bbmodel no Blockbench, converta para o jogo:
#   python3 tools/blockbench/bbmodel_block_to_json.py <arquivo.bbmodel> <saida.json> <textura>
#   (os comandos certos de cada um estao no fim deste arquivo, em CONVERT)
import json, uuid, base64, io, math, os, subprocess, sys
from PIL import Image

U = lambda: str(uuid.uuid4())
OUT = "tools/blockbench/christmas/"
RES = "christmas/src/main/resources/assets/binoschristmas/"

def model(name, cubes, display, tex_size=32, folder="item"):
    # cada cor ganha um quadradinho 4x4 na textura; todas as faces do cubo usam o quadradinho da sua cor
    colors = []
    for c in cubes:
        if c["color"] not in colors: colors.append(c["color"])
    img = Image.new("RGBA", (tex_size, tex_size), (0, 0, 0, 0))
    spot = {}
    for i, col in enumerate(colors):
        x, y = (i % (tex_size // 4)) * 4, (i // (tex_size // 4)) * 4
        spot[col] = (x, y)
        for j in range(4):
            for k in range(4):
                kk = 1.0 - 0.06 * ((j + k) % 3)
                img.putpixel((x + k, y + j), tuple(int(v * kk) for v in col) + (255,))
    els = []
    for c in cubes:
        x, y = spot[c["color"]]
        uv = [x + 0.5, y + 0.5, x + 3.5, y + 3.5]
        faces = {f: {"uv": list(uv), "texture": 0, "tint": c.get("tint", -1)} for f in ["north", "east", "south", "west", "up", "down"]}
        rot = [0, 0, 0]
        if "rot" in c: rot["xyz".index(c["rot"][0])] = c["rot"][1]
        els.append({"name": c["name"], "box_uv": False, "render_order": "default", "rescale": False, "locked": False,
                    "shade_direction_override": "", "light_emission": c.get("light", 0), "export": True, "scope": 0,
                    "allow_mirror_modeling": True, "from": c["from"], "to": c["to"], "autouv": 0, "color": 0,
                    "rotation": rot, "origin": c.get("origin", [8, 8, 8]), "faces": faces, "type": "cube", "uuid": U()})
    b = io.BytesIO(); img.save(b, "PNG")
    m = {"meta": {"format_version": "5.0", "model_format": "java_block", "box_uv": False}, "name": name, "parent": "",
         "java_block_version": "1.21.1", "ambientocclusion": True, "front_gui_light": False, "visible_box": [1, 1, 0],
         "variable_placeholders": "", "multi_file_ruleset": "", "variable_placeholder_buttons": [], "unhandled_root_fields": {},
         "resolution": {"width": tex_size, "height": tex_size}, "elements": els, "groups": [],
         "outliner": [e["uuid"] for e in els],
         "textures": [{"name": name + ".png", "path": "", "folder": folder, "namespace": "binoschristmas", "id": "0", "group": "", "scope": 0,
                       "width": tex_size, "height": tex_size, "uv_width": tex_size, "uv_height": tex_size, "particle": True,
                       "use_as_default": False, "layers_enabled": False, "sync_to_project": "", "file_format": "png",
                       "render_mode": "default", "render_sides": "auto", "wrap_mode": "limited", "pbr_channel": "color",
                       "fps": 7, "force_translucent": False, "frame_time": 1, "frame_order_type": "loop", "frame_order": "",
                       "frame_interpolate": False, "visible": True, "internal": True, "saved": True, "uuid": U(),
                       "relative_path": name + ".png", "source": "data:image/png;base64," + base64.b64encode(b.getvalue()).decode()}],
         "display": display}
    json.dump(m, open(OUT + name + ".bbmodel", "w"))
    os.makedirs(RES + "textures/" + folder, exist_ok=True)
    img.save(RES + "textures/" + folder + "/" + name + ".png")

RED, WHITE, GREEN, GREEN_D, GOLD, GLASS = (214, 32, 44), (248, 244, 236), (40, 92, 46), (24, 58, 30), (220, 180, 60), (255, 255, 255)

# ---------------------------------------------------------------- bengala doce (segura como espada)
cane = []
for i, y in enumerate(range(-2, 22, 2)):   # haste listrada
    cane.append({"name": f"haste_{i}", "from": [7.25, y, 7.25], "to": [8.75, y + 2, 8.75], "color": RED if i % 2 else WHITE})
cx, cy, r = 5.5, 22.5, 2.5   # gancho: pedacos em volta de um circulo
for i, (ang, rot) in enumerate([(0, 0), (45, 45), (90, 0), (135, -45), (180, 0)]):
    px, py = cx + r * math.cos(math.radians(ang)), cy + r * math.sin(math.radians(ang))
    if ang == 90: f, t = [px - 1.3, py - 0.75, 7.25], [px + 1.3, py + 0.75, 8.75]
    else: f, t = [px - 0.75, py - 1.3, 7.25], [px + 0.75, py + 1.3, 8.75]
    c = {"name": f"gancho_{i}", "from": [round(v, 3) for v in f], "to": [round(v, 3) for v in t], "color": WHITE if i % 2 else RED,
         "origin": [round(px, 3), round(py, 3), 8]}
    if rot: c["rot"] = ("z", rot)
    cane.append(c)
cane.append({"name": "ponta", "from": [2.25, 19.5, 7.25], "to": [3.75, 21.3, 8.75], "color": WHITE})
SWORD = {"thirdperson_righthand": {"rotation": [0, -90, 55], "translation": [0, 4, 0.5], "scale": [0.85, 0.85, 0.85]},
         "thirdperson_lefthand": {"rotation": [0, 90, -55], "translation": [0, 4, 0.5], "scale": [0.85, 0.85, 0.85]},
         "firstperson_righthand": {"rotation": [0, -90, 25], "translation": [1.13, 3.2, 1.13], "scale": [0.68, 0.68, 0.68]},
         "firstperson_lefthand": {"rotation": [0, 90, -25], "translation": [1.13, 3.2, 1.13], "scale": [0.68, 0.68, 0.68]},
         "ground": {"translation": [0, 2, 0], "scale": [0.5, 0.5, 0.5]},
         "head": {"rotation": [0, 180, 0], "translation": [0, 13, 7]},
         "fixed": {"rotation": [0, 180, 0], "scale": [0.7, 0.7, 0.7]}}
model("candy_cane_3d", cane, SWORD)

# ---------------------------------------------------------------- rolo de pisca-pisca (na mao)
coil = []
for loop, (yy, off) in enumerate([(6.5, 0), (8.5, 22.5)]):
    for i in range(8):
        a = math.radians(i * 45 + off)
        px, pz = 8 + 4.2 * math.cos(a), 8 + 4.2 * math.sin(a)
        rot = -((i * 45 + off + 90) % 180)
        rot = ((rot + 90) % 180) - 90
        rot = max(-45, min(45, round(rot / 22.5) * 22.5))
        c = {"name": f"fio_{loop}_{i}", "from": [px - 1.8, yy, pz - 0.4], "to": [px + 1.8, yy + 0.8, pz + 0.4], "color": GREEN, "origin": [round(px, 3), yy, round(pz, 3)]}
        if rot: c["rot"] = ("y", rot)
        coil.append(c)
        if i % 2 == loop:
            bc = [(255, 46, 46), (46, 226, 80), (60, 128, 255), (255, 206, 44)][(i // 2) % 4]
            coil.append({"name": f"lampada_{loop}_{i}", "from": [px - 0.6, yy - 1.6, pz - 0.6], "to": [px + 0.6, yy, pz + 0.6], "color": bc, "light": 15})
HELD = {"thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.5, 0.5, 0.5]},
        "thirdperson_lefthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.5, 0.5, 0.5]},
        "firstperson_righthand": {"rotation": [0, 45, 0], "translation": [0, 2, 0], "scale": [0.55, 0.55, 0.55]},
        "firstperson_lefthand": {"rotation": [0, 225, 0], "translation": [0, 2, 0], "scale": [0.55, 0.55, 0.55]},
        "ground": {"translation": [0, 3, 0], "scale": [0.4, 0.4, 0.4]},
        "fixed": {"scale": [0.6, 0.6, 0.6]}}
model("christmas_lights_3d", coil, HELD)

# ---------------------------------------------------------------- lampada do cabo (4x maior; o soquete fica em cima, no y 16)
bulb = [
    {"name": "soquete", "from": [6.5, 12.5, 6.5], "to": [9.5, 16, 9.5], "color": GREEN_D},
    {"name": "vidro", "from": [6, 6, 6], "to": [10, 12.5, 10], "color": GLASS, "tint": 0},
    {"name": "ponta", "from": [6.75, 4, 6.75], "to": [9.25, 6, 9.25], "color": GLASS, "tint": 0},
]
model("light_bulb", bulb, {}, 16, "block")

# ---------------------------------------------------------------- no (4x maior; o centro do bloco e o ponto onde o cabo prende)
knot = [
    {"name": "enrolado", "from": [5, 5, 5], "to": [11, 11, 11], "color": GREEN},
    {"name": "volta_1", "from": [4.5, 6.5, 4.5], "to": [11.5, 8, 11.5], "color": GREEN_D},
    {"name": "volta_2", "from": [4.5, 9, 4.5], "to": [11.5, 10, 11.5], "color": GREEN_D},
]
model("lights_knot", knot, {}, 16, "block")

CONVERT = [
    ("candy_cane_3d", "models/item/candy_cane_3d.json", "binoschristmas:item/candy_cane_3d"),
    ("christmas_lights_3d", "models/item/christmas_lights_3d.json", "binoschristmas:item/christmas_lights_3d"),
    ("light_bulb", "models/block/light_bulb.json", "binoschristmas:block/light_bulb"),
    ("lights_knot", "models/block/lights_knot.json", "binoschristmas:block/lights_knot"),
]
if __name__ == "__main__":
    for n, out, tex in CONVERT:
        subprocess.check_call([sys.executable, "tools/blockbench/bbmodel_block_to_json.py", OUT + n + ".bbmodel", RES + out, tex])
    print("ok")
