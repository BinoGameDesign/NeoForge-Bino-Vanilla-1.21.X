# (15/12) Blockbench trava ao abrir um cubo "Java Block" sem alguma das 6 faces (so o 1o cubo aparece e nada pinta).
# Completa as faces que faltam como faces vazias (sem textura), que e como o proprio Blockbench salva.
#   python3 tools/blockbench/fix_faces.py <arquivo.bbmodel> [...]
import json, sys
for p in sys.argv[1:]:
    m = json.load(open(p)); n = 0
    for e in m["elements"]:
        if e.get("type", "cube") != "cube": continue
        for k, v in (("render_order", "default"), ("allow_mirror_modeling", True), ("scope", 0), ("locked", False), ("export", True)):
            e.setdefault(k, v)   # campos que o proprio Blockbench grava
        fs = e.setdefault("faces", {})
        for f in ("north", "east", "south", "west", "up", "down"):
            if f not in fs: fs[f] = {"uv": [0, 0, 0, 0], "texture": None}; n += 1
    json.dump(m, open(p, "w")); print(p, n, "faces completadas")
