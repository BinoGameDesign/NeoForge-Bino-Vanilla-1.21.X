# Arruma o box UV de um .bbmodel (Modded Entity) para pintar sem surpresas, MANTENDO a pintura que ja existe:
#   - cada cubo ganha um pedaco so dele na textura (nada mais e pintado em dois lugares ao mesmo tempo);
#   - tamanhos quebrados (2,5) viram inteiros (arredonda para cima, centralizado), porque o Blockbench e o jogo
#     leem o UV de tamanho quebrado de jeitos diferentes;
#   - lados com espessura 0 (orelha, badalo do sino) ganham 1 px e o inflate desconta, para o desenho nao engordar;
#   - cubos espelhados deixam de espelhar (a pintura ja vai no sentido certo);
#   - a pintura de cada face e copiada do lugar antigo para o novo (faces que nao tinham area pegam a cor media do cubo).
# Uso: python3 tools/blockbench/box_uv_fix.py <entrada.bbmodel> <saida.bbmodel> [largura altura]
import base64, io, json, math, sys
from PIL import Image

src, dst = sys.argv[1], sys.argv[2]
d = json.load(open(src))
W0, H0 = d["resolution"]["width"], d["resolution"]["height"]
tex0 = Image.open(io.BytesIO(base64.b64decode(d["textures"][0]["source"].split(",")[1]))).convert("RGBA")
if tex0.size != (W0, H0): tex0 = tex0.resize((W0, H0), Image.NEAREST)

def faces_uv(u, v, w, h, dd):
    return {"north": [u + dd, v + dd, u + dd + w, v + dd + h], "east": [u, v + dd, u + dd, v + dd + h],
            "south": [u + 2 * dd + w, v + dd, u + 2 * dd + 2 * w, v + dd + h], "west": [u + dd + w, v + dd, u + 2 * dd + w, v + dd + h],
            "up": [u + dd + w, v + dd, u + dd, v], "down": [u + dd + 2 * w, v, u + dd + w, v + dd]}

# 1) guarda a pintura de cada face (pelo UV antigo)
old = {}
for e in d["elements"]:
    imgs = {}
    for f, fd in e["faces"].items():
        u0, v0, u1, v1 = fd["uv"]
        box = (int(min(u0, u1)), int(min(v0, v1)), int(max(u0, u1)), int(max(v0, v1)))
        if box[2] > box[0] and box[3] > box[1]:
            im = tex0.crop(box)
            if u1 < u0: im = im.transpose(Image.FLIP_LEFT_RIGHT)
            if v1 < v0: im = im.transpose(Image.FLIP_TOP_BOTTOM)
            imgs[f] = im
    old[e["uuid"]] = imgs

# 2) tamanhos inteiros, espessura minima 1
changed = []
for e in d["elements"]:
    inf = e.get("inflate", 0) or 0
    s = [b - a for a, b in zip(e["from"], e["to"])]
    ns = [max(1, math.ceil(v - 1e-6)) for v in s]
    if ns != [round(v, 6) for v in s]:
        grow = [n - v for n, v in zip(ns, s)]
        # se a espessura era 0, desconta no inflate para nao engordar (o resto cresce no maximo meio pixel)
        if any(v < 1e-6 for v in s):
            e["inflate"] = round(inf - 0.5 * max(grow), 3) if inf - 0.5 * max(grow) > -0.45 else round(inf - 0.4, 3)
        elif min(grow) > 1e-6 and max(grow) - min(grow) < 1e-6:   # cresceu igual nos 3 lados (sino 1,5 -> 2): desconta
            e["inflate"] = round(inf - 0.5 * grow[0], 3)
        for i in range(3):
            c = (e["from"][i] + e["to"][i]) / 2
            e["from"][i] = round(c - ns[i] / 2, 4); e["to"][i] = round(c + ns[i] / 2, 4)
        changed.append((e["name"], [round(v, 2) for v in s], ns))

# 3) cada cubo no seu pedaco (prateleiras), cresce a textura se precisar
def pack(W, H):
    order = sorted(d["elements"], key=lambda e: -((e["to"][1] - e["from"][1]) + (e["to"][2] - e["from"][2])))
    x = y = shelf = 0; place = {}
    for e in order:
        w, h, dd = [round(b - a) for a, b in zip(e["from"], e["to"])]
        fw, fh = 2 * w + 2 * dd, h + dd
        if x + fw > W: x, y, shelf = 0, y + shelf, 0
        place[e["uuid"]] = (x, y); x += fw; shelf = max(shelf, fh)
    return place if y + shelf <= H else None
W = int(sys.argv[3]) if len(sys.argv) > 3 else W0
H = int(sys.argv[4]) if len(sys.argv) > 4 else H0
place = pack(W, H)
while place is None:
    H *= 2; place = pack(W, H)

# 4) pinta no lugar novo
tex = Image.new("RGBA", (W, H), (0, 0, 0, 0))
for e in d["elements"]:
    u, v = place[e["uuid"]]
    w, h, dd = [round(b - a) for a, b in zip(e["from"], e["to"])]
    fu = faces_uv(u, v, w, h, dd)
    imgs = old[e["uuid"]]
    # cor media do cubo para faces sem pintura
    px = [p for im in imgs.values() for p in im.get_flattened_data() if p[3] > 0]
    avg = tuple(sum(p[i] for p in px) // len(px) for i in range(4)) if px else (112, 84, 32, 255)   # sem pintura nenhuma (ex.: badalo): dourado escuro
    for f, r in fu.items():
        x0, y0, x1, y1 = int(min(r[0], r[2])), int(min(r[1], r[3])), int(max(r[0], r[2])), int(max(r[1], r[3]))
        if x1 <= x0 or y1 <= y0: continue
        im = imgs.get(f)
        im = im.resize((x1 - x0, y1 - y0), Image.NEAREST) if im else Image.new("RGBA", (x1 - x0, y1 - y0), avg)
        if r[2] < r[0]: im = im.transpose(Image.FLIP_LEFT_RIGHT)
        if r[3] < r[1]: im = im.transpose(Image.FLIP_TOP_BOTTOM)
        tex.paste(im, (x0, y0))
    e["uv_offset"] = [u, v]; e["box_uv"] = True; e["mirror_uv"] = False   # cada um tem o seu pedaco: sem espelhar
    e["faces"] = {f: {"uv": fu[f], "texture": 0} for f in fu}

b = io.BytesIO(); tex.save(b, "PNG")
t = d["textures"][0]
t["source"] = "data:image/png;base64," + base64.b64encode(b.getvalue()).decode()
t["width"] = t["uv_width"] = W; t["height"] = t["uv_height"] = H
d["resolution"] = {"width": W, "height": H}
json.dump(d, open(dst, "w"))
tex.save(dst.replace(".bbmodel", ".png"))
print(f"ok: {len(d['elements'])} cubos, textura {W}x{H}; tamanhos arredondados: {len(changed)}")
for c in changed: print("  ", *c)
