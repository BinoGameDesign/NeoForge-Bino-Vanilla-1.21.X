# Christmas+ (15/12): tabua que o jogador poe na lareira (rascunho para o Bino), formato Modded Entity.
#   python3 tools/blockbench/christmas/chimney/gen_plank.py -> fireplace_plank.bbmodel (+ copia em assets/.../bbmodel)
# Tabua de 10 x 1 x 3 px, centro na base. Textura 32x16 com box UV. NAO rodar de novo depois de editar.
import base64, io, json, os, random, shutil, uuid
from PIL import Image
D = os.path.dirname(os.path.abspath(__file__))
A = os.path.abspath(os.path.join(D, "../../../../christmas/src/main/resources/assets/binoschristmas"))
r = random.Random(8)
im = Image.new("RGBA", (32, 16), (0, 0, 0, 0))
for y in range(16):
    for x in range(32):
        base = (156, 112, 64) if (y // 2) % 2 else (142, 100, 56)
        if (x * 3 + y * 7) % 19 == 0: base = (118, 82, 44)
        c = tuple(max(0, min(255, v + r.randint(-8, 8))) for v in base)
        im.putpixel((x, y), c + (255,))
b = io.BytesIO(); im.save(b, "PNG")
w, h, d = 10, 1, 3
def U(): return str(uuid.uuid4())
faces = {"north": [d, d, d + w, d + h], "east": [0, d, d, d + h], "south": [2 * d + w, d, 2 * d + 2 * w, d + h],
         "west": [d + w, d, 2 * d + w, d + h], "up": [d + w, d, d, 0], "down": [d + 2 * w, 0, d + w, d]}
cube = {"name": "tabua", "box_uv": True, "rescale": False, "locked": False, "render_order": "default", "allow_mirror_modeling": True,
        "from": [-w / 2, 0, -d / 2], "to": [w / 2, h, d / 2], "autouv": 0, "color": 3, "origin": [0, 0, 0], "uv_offset": [0, 0],
        "faces": {f: {"uv": uv, "texture": 0} for f, uv in faces.items()}, "type": "cube", "uuid": U(), "export": True, "scope": 0}
g = U()
m = {"meta": {"format_version": "5.0", "model_format": "modded_entity", "box_uv": True}, "name": "fireplace_plank", "model_identifier": "fireplace_plank",
     "resolution": {"width": 32, "height": 16}, "elements": [cube],
     "groups": [{"name": "tabua", "uuid": g, "origin": [0, 0, 0], "rotation": [0, 0, 0], "export": True, "visibility": True, "isOpen": True, "children": []}],
     "outliner": [{"uuid": g, "isOpen": True, "children": [cube["uuid"]]}],
     "textures": [{"name": "fireplace_plank", "path": "", "folder": "entity", "namespace": "binoschristmas", "id": "0", "width": 32, "height": 16,
                   "uv_width": 32, "uv_height": 16, "particle": False, "render_mode": "default", "visible": True, "internal": True, "saved": True,
                   "uuid": U(), "source": "data:image/png;base64," + base64.b64encode(b.getvalue()).decode()}]}
json.dump(m, open(os.path.join(D, "fireplace_plank.bbmodel"), "w"))
shutil.copy(os.path.join(D, "fireplace_plank.bbmodel"), os.path.join(A, "bbmodel/fireplace_plank.bbmodel"))
im.save(os.path.join(A, "textures/entity/fireplace_plank.png"))
print("ok")
