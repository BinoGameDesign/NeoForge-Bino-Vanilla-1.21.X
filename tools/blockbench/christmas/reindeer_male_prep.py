# Christmas+ (08/12): prepara a rena MACHO do Bino (galhada maior, com as pontas da frente).
#   - o grupo antler_l2 (ponta da frente do chifre esquerdo) vai para DENTRO do antler_l, sem mudar de lugar
#     (o codigo so encolhe/esconde antler_l e antler_r: fora dele a ponta ficava nas femeas e filhotes);
#   - box UV de cada cubo unico (tools/blockbench/box_uv_fix.py) e galhada pintada de novo (ele nao tinha pintado).
# Uso: python3 tools/blockbench/christmas/reindeer_male_prep.py <bbmodel do Bino> <saida.bbmodel>
#      depois: reindeer_update.py <saida.bbmodel> macho
import base64, io, json, math, random, subprocess, sys
import numpy as np
from PIL import Image

src, dst = sys.argv[1], sys.argv[2]
d = json.load(open(src))
G = {g["uuid"]: g for g in d["groups"]}

def R(rot):
    x, y, z = [math.radians(a) for a in rot]
    Rx = np.array([[1, 0, 0], [0, math.cos(x), -math.sin(x)], [0, math.sin(x), math.cos(x)]])
    Ry = np.array([[math.cos(y), 0, math.sin(y)], [0, 1, 0], [-math.sin(y), 0, math.cos(y)]])
    Rz = np.array([[math.cos(z), -math.sin(z), 0], [math.sin(z), math.cos(z), 0], [0, 0, 1]])
    return Rz @ Ry @ Rx
def euler(M):
    y = math.asin(max(-1, min(1, -M[2, 0])))
    return [round(math.degrees(math.atan2(M[2, 1], M[2, 2])), 4), round(math.degrees(y), 4), round(math.degrees(math.atan2(M[1, 0], M[0, 0])), 4)]

def find(n, name, parent=None):
    if isinstance(n, str): return None
    if G[n["uuid"]]["name"] == name: return n, parent
    for c in n["children"]:
        r = find(c, name, n)
        if r: return r
for root in d["outliner"]:
    al = find(root, "antler_l"); al2 = find(root, "antler_l2")
    if al and al2: break
(aln, _), (al2n, head) = al, al2
ga, gb = G[aln["uuid"]], G[al2n["uuid"]]
assert ga["origin"] == gb["origin"], "pivos diferentes: precisa de outra conta"
gb["rotation"] = euler(R(ga["rotation"]).T @ R(gb["rotation"]))
gb["name"] = "antler_l_brow"
head["children"].remove(al2n); aln["children"].append(al2n)
json.dump(d, open(dst, "w"))

subprocess.run([sys.executable, "tools/blockbench/box_uv_fix.py", dst, dst, "128", "128"], check=True, stdout=subprocess.DEVNULL)

# pinta a galhada (todos os beam_*): marrom-claro, pontas mais claras, um pouco de veludo escuro na base
d = json.load(open(dst))
tex = Image.open(io.BytesIO(base64.b64decode(d["textures"][0]["source"].split(",")[1]))).convert("RGBA")
px = tex.load(); random.seed(5)
BASE, TIP, DARK = (150, 118, 82), (232, 216, 184), (112, 86, 60)
for e in d["elements"]:
    if not e["name"].startswith("beam"): continue
    for f, fd in e["faces"].items():
        u0, v0, u1, v1 = fd["uv"]
        x0, x1, y0, y1 = int(min(u0, u1)), int(max(u0, u1)), int(min(v0, v1)), int(max(v0, v1))
        for y in range(y0, y1):
            for x in range(x0, x1):
                if f in ("up", "down"): t = 1.0 if f == "up" else 0.0
                else:
                    t = 1 - (y - y0) / max(1, y1 - y0 - 1) if v1 > v0 else (y - y0) / max(1, y1 - y0 - 1)
                c = [BASE[i] + (TIP[i] - BASE[i]) * t ** 1.5 for i in range(3)]
                if t < 0.2: c = [c[i] * 0.5 + DARK[i] * 0.5 for i in range(3)]
                if (x + y) % 4 == 0: c = [v * 0.9 for v in c]
                px[x, y] = tuple(max(0, min(255, int(v + random.randint(-6, 6)))) for v in c) + (255,)
b = io.BytesIO(); tex.save(b, "PNG")
d["textures"][0]["source"] = "data:image/png;base64," + base64.b64encode(b.getvalue()).decode()
json.dump(d, open(dst, "w"))
print("ok", dst, "| antler_l_brow dentro do antler_l, rotacao", gb["rotation"])
