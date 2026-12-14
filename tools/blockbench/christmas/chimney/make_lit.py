# Christmas+ (14/12): versao ACESA da lareira a partir da lareira do Bino (fireplace.bbmodel):
# copia tudo e junta o grupo "fogo" (brasa + 2 chamas animadas, luz 15), com as texturas de fogo do fireplace_lit atual.
#   python3 tools/blockbench/christmas/chimney/make_lit.py
import copy, json, os, uuid
D = os.path.dirname(os.path.abspath(__file__))
base = json.load(open(os.path.join(D, "fireplace.bbmodel")))
old = json.load(open(os.path.join(D, "fireplace_lit.bbmodel")))   # de onde vem a chama e a brasa
m = copy.deepcopy(base); m["name"] = "fireplace_lit"
def U(): return str(uuid.uuid4())
fire_tex = {}
for t in old["textures"]:
    if t["name"].removesuffix(".png") in ("fireplace_flame", "fp_ember"):
        t = copy.deepcopy(t); t["uuid"] = U(); t["id"] = str(len(m["textures"])); t["particle"] = False
        m["textures"].append(t); fire_tex[t["name"].removesuffix(".png")] = int(t["id"])
fire = [e for e in old["elements"] if e["name"] in ("brasa", "chama_1", "chama_2")]
old_names = {str(i): t["name"].removesuffix(".png") for i, t in enumerate(old["textures"])}
ids = []
for e in fire:
    e = copy.deepcopy(e); e["uuid"] = U()
    for f in e["faces"].values():
        if f.get("texture") is not None: f["texture"] = fire_tex[old_names[str(f["texture"])]]
    m["elements"].append(e); ids.append(e["uuid"])
g = U()
m["groups"].append({"name": "fogo", "uuid": g, "export": True, "locked": False, "origin": [8, 8, 8], "rotation": [0, 0, 0],
                    "color": 1, "visibility": True, "isOpen": True, "children": []})
m["outliner"].append({"uuid": g, "isOpen": True, "children": ids})
json.dump(m, open(os.path.join(D, "fireplace_lit.bbmodel"), "w"))
print("ok", len(m["elements"]), "cubos")
