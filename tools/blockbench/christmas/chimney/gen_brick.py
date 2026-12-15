# Christmas+ (15/12): tijolo que voa para montar a chamine (rascunho para o Bino), formato Modded Entity.
#   python3 tools/blockbench/christmas/chimney/gen_brick.py  -> chimney_brick.bbmodel (+ copia em assets/.../bbmodel)
# Um tijolo de 4 x 1,5 x 2 px (mesmo tamanho dos tijolos do tubo), centro na base. Textura 16x16 com box UV.
# NAO rodar de novo depois de editar: no jogo vale o arquivo em assets/binoschristmas/bbmodel/chimney_brick.bbmodel.
import base64, io, json, os, random, shutil, uuid
from PIL import Image
D = os.path.dirname(os.path.abspath(__file__))
A = os.path.abspath(os.path.join(D, "../../../../christmas/src/main/resources/assets/binoschristmas"))
r = random.Random(4)
im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
for y in range(16):
    for x in range(16):
        base = (152, 62, 46) if (x + y) % 5 else (166, 74, 54)
        c = tuple(max(0, min(255, v + r.randint(-10, 10))) for v in base)
        if y in (0,) or x in (0,): c = tuple(min(255, v + 18) for v in c)
        im.putpixel((x, y), c + (255,))
b = io.BytesIO(); im.save(b, "PNG")
w, h, d = 4, 1.5, 2
def U(): return str(uuid.uuid4())
cube = {"name": "tijolo", "box_uv": True, "rescale": False, "locked": False, "render_order": "default", "allow_mirror_modeling": True,
        "from": [-w / 2, 0, -d / 2], "to": [w / 2, h, d / 2], "autouv": 0, "color": 1, "origin": [0, 0, 0], "uv_offset": [0, 0],
        "faces": {f: {"uv": uv, "texture": 0} for f, uv in {"north": [2, 2, 6, 3.5], "east": [0, 2, 2, 3.5], "south": [8, 2, 12, 3.5],
                                                            "west": [6, 2, 8, 3.5], "up": [6, 2, 2, 0], "down": [10, 0, 6, 2]}.items()},
        "type": "cube", "uuid": U(), "export": True, "scope": 0}
g = U()
m = {"meta": {"format_version": "5.0", "model_format": "modded_entity", "box_uv": True}, "name": "chimney_brick", "model_identifier": "chimney_brick",
     "resolution": {"width": 16, "height": 16}, "elements": [cube],
     "groups": [{"name": "tijolo", "uuid": g, "origin": [0, 0, 0], "rotation": [0, 0, 0], "export": True, "visibility": True, "isOpen": True, "children": []}],
     "outliner": [{"uuid": g, "isOpen": True, "children": [cube["uuid"]]}],
     "textures": [{"name": "chimney_brick", "path": "", "folder": "entity", "namespace": "binoschristmas", "id": "0", "width": 16, "height": 16,
                   "uv_width": 16, "uv_height": 16, "particle": False, "render_mode": "default", "visible": True, "internal": True, "saved": True,
                   "uuid": U(), "source": "data:image/png;base64," + base64.b64encode(b.getvalue()).decode()}]}
json.dump(m, open(os.path.join(D, "chimney_brick.bbmodel"), "w"))
os.makedirs(os.path.join(A, "bbmodel"), exist_ok=True); os.makedirs(os.path.join(A, "textures/entity"), exist_ok=True)
shutil.copy(os.path.join(D, "chimney_brick.bbmodel"), os.path.join(A, "bbmodel/chimney_brick.bbmodel"))
im.save(os.path.join(A, "textures/entity/chimney_brick.png"))
print("ok")
