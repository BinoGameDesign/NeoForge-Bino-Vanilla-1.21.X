# Christmas+ (09/12): copia o lado DIREITO do treno (porta, laterais, corrimao, patim com as curvas) para o ESQUERDO,
# espelhado: geometria invertida em X e a pintura de cada face espelhada (leste<->oeste). Cada cubo mantem o seu
# pedaco proprio na textura. As animacoes *_right ganham a versao *_left espelhada.
# Uso: python3 tools/blockbench/christmas/sleigh_mirror.py <entrada.bbmodel> <saida.bbmodel>
import base64, copy, io, json, subprocess, sys, uuid
from PIL import Image

src, dst = sys.argv[1], sys.argv[2]
d = json.load(open(src))
G = {g["uuid"]: g for g in d["groups"]}
E = {e["uuid"]: e for e in d["elements"]}
def U(): return str(uuid.uuid4())
def node(name):
    def f(n):
        if isinstance(n, str): return None
        if G[n["uuid"]]["name"] == name: return n
        for c in n["children"]:
            r = f(c)
            if r: return r
    for r in d["outliner"]:
        x = f(r)
        if x: return x

def mirror_el(e, name):
    m = copy.deepcopy(e); m["uuid"] = U(); m["name"] = name
    m["from"] = [-e["to"][0], e["from"][1], e["from"][2]]; m["to"] = [-e["from"][0], e["to"][1], e["to"][2]]
    o = e.get("origin", [0, 0, 0]); m["origin"] = [-o[0], o[1], o[2]]
    r = e.get("rotation")
    if r: m["rotation"] = [r[0], -r[1], -r[2]]
    m["mirror_uv"] = False
    return m

pairs = []   # (esquerdo, direito)
def replace_children(left_node, right_els, rename):
    # tira os cubos soltos do grupo esquerdo e poe os espelhos dos direitos
    old = [c for c in left_node["children"] if isinstance(c, str)]
    for u in old: d["elements"].remove(E[u])
    keep = [c for c in left_node["children"] if not isinstance(c, str)]
    new = []
    for e in right_els:
        m = mirror_el(e, rename(e["name"]))
        d["elements"].append(m); E[m["uuid"]] = m; new.append(m["uuid"]); pairs.append((m["uuid"], e["uuid"]))
    left_node["children"] = new + keep
def R2L(n): return n[:-2] + "_l" if n.endswith("_r") else n

# 1) patim (grupo runner -> runner2)
rn, ln = node("runner"), node("runner2")
G[ln["uuid"]]["origin"] = [-G[rn["uuid"]]["origin"][0]] + G[rn["uuid"]]["origin"][1:]
replace_children(ln, [E[c] for c in rn["children"] if isinstance(c, str)], R2L)
# 2) porta
dr, dl = node("door_r"), node("door_l")
o = G[dr["uuid"]]["origin"]; G[dl["uuid"]]["origin"] = [-o[0], o[1], o[2]]; G[dl["uuid"]]["rotation"] = [0, 0, 0]
replace_children(dl, [E[c] for c in dr["children"] if isinstance(c, str)], R2L)
# 3) lateral e corrimao de tras (soltos no body)
body = node("body")
for nm in ("side", "rail"):
    rs = [c for c in body["children"] if isinstance(c, str) and E[c]["name"] == nm + "_r"]
    ls = [c for c in body["children"] if isinstance(c, str) and E[c]["name"] == nm + "_l"]
    for u in ls: d["elements"].remove(E[u]); body["children"].remove(u)
    for u in rs:
        m = mirror_el(E[u], nm + "_l"); d["elements"].append(m); E[m["uuid"]] = m
        body["children"].append(m["uuid"]); pairs.append((m["uuid"], u))
json.dump(d, open(dst, "w"))

# 4) cada cubo com o seu pedaco (box_uv_fix mantem a pintura), depois pinta o esquerdo espelhando o direito
subprocess.run([sys.executable, "tools/blockbench/box_uv_fix.py", dst, dst, "256", "128"], check=True, stdout=subprocess.DEVNULL)
d = json.load(open(dst)); E = {e["uuid"]: e for e in d["elements"]}
tex = Image.open(io.BytesIO(base64.b64decode(d["textures"][0]["source"].split(",")[1]))).convert("RGBA")
def face_img(e, f):
    u0, v0, u1, v1 = e["faces"][f]["uv"]
    im = tex.crop((int(min(u0, u1)), int(min(v0, v1)), int(max(u0, u1)), int(max(v0, v1))))
    if u1 < u0: im = im.transpose(Image.FLIP_LEFT_RIGHT)
    if v1 < v0: im = im.transpose(Image.FLIP_TOP_BOTTOM)
    return im
SWAP = {"east": "west", "west": "east"}
for lu, ru in pairs:
    L, Rr = E[lu], E[ru]
    for f, fd in L["faces"].items():
        im = face_img(Rr, SWAP.get(f, f)).transpose(Image.FLIP_LEFT_RIGHT)
        u0, v0, u1, v1 = fd["uv"]
        if u1 < u0: im = im.transpose(Image.FLIP_LEFT_RIGHT)
        if v1 < v0: im = im.transpose(Image.FLIP_TOP_BOTTOM)
        x0, y0 = int(min(u0, u1)), int(min(v0, v1))
        w, h = int(abs(u1 - u0)), int(abs(v1 - v0))
        if w and h: tex.paste(im.resize((w, h), Image.NEAREST), (x0, y0))
b = io.BytesIO(); tex.save(b, "PNG")
d["textures"][0]["source"] = "data:image/png;base64," + base64.b64encode(b.getvalue()).decode()
tex.save(dst.replace(".bbmodel", ".png"))

# 5) animacoes: porta esquerda espelhada (Y e Z invertidos); nomes door_open / door_close com as duas portas
BY = {g["name"]: g["uuid"] for g in d["groups"]}
for a in d["animations"]:
    an = {v["name"]: (k, v) for k, v in a["animators"].items()}
    if "door_r" in an and an["door_r"][1].get("keyframes"):
        kfs = []
        for k in an["door_r"][1]["keyframes"]:
            m = copy.deepcopy(k); m["uuid"] = U()
            for p in m["data_points"]:
                p["y"] = str(-float(p["y"])); p["z"] = str(-float(p["z"]))
            kfs.append(m)
        a["animators"][BY["door_l"]] = {"name": "door_l", "type": "bone", "keyframes": kfs}
        a["name"] = a["name"].replace("_right", "")
json.dump(d, open(dst, "w"))
print("ok", dst, "| pares espelhados:", len(pairs))
