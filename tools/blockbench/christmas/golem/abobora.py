# Gera snow_golem_abobora.bbmodel a partir do snow_golem.bbmodel (mesmas animacoes), para ver o golem de abobora no Blockbench.
# Igual ao jogo: some olhos, nariz e os cubos da cabeca (a abobora cobre tudo) e a cartola sobe 3,2 px com o pivo.
# Uso: python3 abobora.py [entrada] [saida]
import json, sys, os, copy
here = os.path.dirname(os.path.abspath(__file__))
src = sys.argv[1] if len(sys.argv) > 1 else os.path.join(here, "snow_golem.bbmodel")
dst = sys.argv[2] if len(sys.argv) > 2 else os.path.join(here, "snow_golem_abobora.bbmodel")
UP = 3.2   # = SnowGolemModel.HAT_ON_PUMPKIN
PUMPKIN_TEX = os.path.join(here, "abobora_referencia.json")   # textura + cubo da abobora de referencia

b = json.load(open(src))
els = {e["name"]: e for e in b["elements"]}
grp = {g["name"]: g for g in b["groups"]}
for n in ("eye_left", "eye_right", "nose", "nose_2", "nose_3", "head", "head_2", "head_3"):
    els[n]["visibility"] = False
for n in ("hat", "hat_2", "hat_3"):
    for k in ("from", "to", "origin"): els[n][k][1] = round(els[n][k][1] + UP, 4)
grp["hat"]["origin"][1] = round(grp["hat"]["origin"][1] + UP, 4)
ref = json.load(open(PUMPKIN_TEX))
cube = copy.deepcopy(ref["cube"]); cube["faces"] = {f: dict(v, texture=len(b["textures"])) for f, v in cube["faces"].items()}
tex = dict(ref["texture"], id=str(len(b["textures"])))
b["elements"].append(cube); b["textures"].append(tex)

def find(nodes, uid):
    for x in nodes:
        if isinstance(x, dict):
            if x["uuid"] == uid: return x
            r = find(x["children"], uid)
            if r: return r
find(b["outliner"], grp["head"]["uuid"])["children"].append(cube["uuid"])
b["name"] = "snow_golem_abobora"
json.dump(b, open(dst, "w"))
print(dst)
