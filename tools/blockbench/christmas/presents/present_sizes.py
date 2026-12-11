# Christmas+ (11/12): os 6 tamanhos de presente a partir do presente do Bino (present_small.bbmodel = o dele).
#   python3 tools/blockbench/christmas/presents/present_sizes.py <presente_do_bino.bbmodel>
# Gera present_<tamanho>.bbmodel nesta pasta, no mesmo estilo: caixa, tampa (sobrepoe 1 px, inflate 0.2) e laco.
# A pintura de cada face vem da face igual do modelo do Bino, esticada para o novo tamanho, e a fita e redesenhada
# no centro de cada face (largura ~20% do lado). O laco e o mesmo do Bino, so maior ou menor.
# Depois rode present_split.py para mandar para o jogo.
import base64, copy, io, json, os, sys, uuid
from PIL import Image

D = os.path.dirname(os.path.abspath(__file__))
src = json.load(open(sys.argv[1]))
tex0 = Image.open(io.BytesIO(base64.b64decode(src["textures"][0]["source"].split(",")[1]))).convert("RGBA")

# tamanho: largura, altura total, profundidade, altura da tampa, escala do laco
SIZES = {"tiny": (6, 6, 6, 3, 0.6), "small": (10, 9, 10, 4, 1.0), "block": (14, 13, 14, 6, 1.4),
         "long": (16, 6, 8, 3, 0.8), "flat": (14, 6, 14, 3, 1.4), "huge": (32, 24, 32, 11, 2.5)}

els = {e["name"]: e for e in src["elements"] if e["name"] in ("box", "box_lid")}
bow = [e for e in src["elements"] if e["name"] not in ("box", "box_lid")]
B_TOP = 9.0   # topo da tampa do Bino: o laco e escalado em volta de (0, 9, 0)

def is_ribbon(p):
    import colorsys
    if p[3] == 0: return False
    h, s, v = colorsys.rgb_to_hsv(p[0] / 255, p[1] / 255, p[2] / 255)
    return 20 / 360 <= h <= 70 / 360 and s > 0.35

def face_rects(u, v, w, h, d):   # box UV do Blockbench
    return {"east": (u, v + d, d, h), "north": (u + d, v + d, w, h), "west": (u + d + w, v + d, d, h), "south": (u + 2 * d + w, v + d, w, h),
            "up": (u + d, v, w, d), "down": (u + d + w, v, w, d)}

def crop(rect):
    x, y, w, h = rect
    return tex0.crop((x, y, x + w, y + h))

def strip_ribbon(im):   # tira a fita da pintura (preenche com o papel mais perto)
    im = im.copy(); px = im.load(); W, H = im.size
    rib = [(x, y) for y in range(H) for x in range(W) if is_ribbon(px[x, y])]
    paper = [(x, y) for y in range(H) for x in range(W) if not is_ribbon(px[x, y]) and px[x, y][3] > 0]
    for (x, y) in rib:
        nx, ny = min(paper, key=lambda q: (abs(q[0] - x) * 1.0 + abs(q[1] - y) * 3.0, q))   # prefere a mesma linha
        px[x, y] = px[nx, ny]
    return im

def ribbon_cols(im):   # colunas com fita (faixa vertical) e linhas com fita (faixa horizontal)
    px = im.load(); W, H = im.size
    cols = [x for x in range(W) if sum(is_ribbon(px[x, y]) for y in range(H)) > H * 0.6]
    rows = [y for y in range(H) if sum(is_ribbon(px[x, y]) for x in range(W)) > W * 0.6]
    return cols, rows

def rib_w(n):   # largura da fita: ~20% do lado, com a mesma paridade do lado (fica no centro certinho)
    best = None
    for r in range(1, n):
        if (n - r) % 2: continue
        if best is None or abs(r - 0.2 * n) < abs(best - 0.2 * n): best = r
    return best

def remake(face_img, W, H, vert_rw, horiz_rw):
    """pintura nova W x H: papel esticado + fita no centro (vertical com largura vert_rw, horizontal com horiz_rw)"""
    cols, rows = ribbon_cols(face_img)
    paper = strip_ribbon(face_img).resize((W, H), Image.NEAREST)
    out = paper.copy(); po = out.load()
    if cols and vert_rw:
        s = face_img.crop((cols[0], 0, cols[-1] + 1, face_img.height)).resize((vert_rw, H), Image.NEAREST)
        out.paste(s, ((W - vert_rw) // 2, 0))
    if rows and horiz_rw:
        s = face_img.crop((0, rows[0], face_img.width, rows[-1] + 1)).resize((W, horiz_rw), Image.NEAREST)
        x0 = (W - (vert_rw or 0)) // 2
        sp = s.load()
        for x in range(W):
            if cols and vert_rw and x0 <= x < x0 + vert_rw: continue   # o cruzamento fica com a fita vertical
            for y in range(horiz_rw): po[x, (H - horiz_rw) // 2 + y] = sp[x, y]
    return out

def U(): return str(uuid.uuid4())

for name, (w, h, d, lh, bs) in SIZES.items():
    hb = h - lh + 1                          # caixa vai ate 1 px dentro da tampa
    rx, rz = rib_w(w), rib_w(d)              # fita que corre em Z (largura em x) e em X (largura em z)
    bow_y = 30                               # area do laco na textura do Bino (linhas 30..37, colunas 0..49)
    TW = max(2 * (w + d), 50); TH = (d + hb) + (d + lh) + 8
    TW = (TW + 15) // 16 * 16; TH = (TH + 15) // 16 * 16
    out = Image.new("RGBA", (TW, TH), (0, 0, 0, 0))
    parts = [("box", 0, 0, w, hb, d), ("box_lid", 0, d + hb, w, lh, d)]
    for ename, u, v, W, H, Dd in parts:
        e = els[ename]
        sw, sh, sd = [int(round(e["to"][i] - e["from"][i])) for i in range(3)]
        su, sv = e.get("uv_offset", [0, 0])
        srcr = face_rects(su, sv, sw, sh, sd); dst = face_rects(u, v, W, H, Dd)
        for f in srcr:
            img = crop(srcr[f])
            x, y, fw, fh = dst[f]
            if f in ("north", "south"): new = remake(img, fw, fh, rx, None)
            elif f in ("east", "west"): new = remake(img, fw, fh, rz, None)
            else: new = remake(img, fw, fh, rx, rz)   # cima/baixo: cruz (ou interior escuro, sem fita)
            out.paste(new, (x, y))
    by = (d + hb) + (d + lh)
    if (w, h, d, lh) == (10, 9, 10, 4): TW = TH = 64; out = tex0.copy()   # o do Bino: pintura original, sem mexer
    else: out.paste(tex0.crop((0, 30, 50, 38)), (0, by))

    m = copy.deepcopy(src)
    m["name"] = m["model_identifier"] = f"present_{name}"
    m["resolution"] = {"width": TW, "height": TH}
    elems = []
    box = copy.deepcopy(els["box"]); box.update(uuid=U(), name="box", **{"from": [-w / 2, 0, -d / 2], "to": [w / 2, hb, d / 2]}, uv_offset=[0, 0])
    lid = copy.deepcopy(els["box_lid"]); lid.update(uuid=U(), name="box_lid", **{"from": [-w / 2, h - lh, -d / 2], "to": [w / 2, h, d / 2]}, origin=[0, h - lh, 0], uv_offset=[0, d + hb])
    for c, (W, H, Dd, u, v) in ((box, (w, hb, d, 0, 0)), (lid, (w, lh, d, 0, d + hb))):
        r = face_rects(u, v, W, H, Dd)
        for f, (x, y, fw, fh) in r.items():
            c["faces"][f]["uv"] = [x, y, x + fw, y + fh] if f not in ("up", "down") else ([x + fw, y + fh, x, y] if f == "up" else [x + fw, y, x, y + fh])
    elems += [box, lid]
    bow_ids = []
    for e in bow:   # laco: escala em volta do topo, UV por face apontando para a pintura do Bino
        c = copy.deepcopy(e); c["uuid"] = U(); c["box_uv"] = False
        def sc(p): return [p[0] * bs, h + 0.0 + (p[1] - B_TOP) * bs, p[2] * bs]
        c["from"], c["to"], c["origin"] = sc(e["from"]), sc(e["to"]), sc(e["origin"])
        if "inflate" in c: c["inflate"] = round(c["inflate"] * bs, 3)
        for f in c["faces"].values():
            uv = f["uv"]; f["uv"] = [uv[0], uv[1] - 30 + by, uv[2], uv[3] - 30 + by]
        c.pop("uv_offset", None)
        elems.append(c); bow_ids.append(c["uuid"])
    m["elements"] = elems
    g_box, g_lid, g_bow = U(), U(), U()
    def grp(uid, gname, origin): return {"name": gname, "uuid": uid, "export": True, "locked": False, "origin": origin, "rotation": [0, 0, 0],
                                        "color": 0, "visibility": True, "isOpen": True, "children": [], "reset": False, "shade": True, "mirror_uv": False}
    m["groups"] = [grp(g_box, "caixa", [0, 0, 0]), grp(g_lid, "tampa", [0, 0, 0]), grp(g_bow, "laço", [0, h, 0])]
    m["outliner"] = [{"uuid": g_box, "isOpen": True, "children": [box["uuid"]]},
                     {"uuid": g_lid, "isOpen": True, "children": [lid["uuid"], {"uuid": g_bow, "isOpen": True, "children": bow_ids}]}]
    b = io.BytesIO(); out.save(b, "PNG")
    t = m["textures"][0]; t.update(name=f"present_{name}", folder="entity/present", namespace="binoschristmas", width=TW, height=TH, uv_width=TW, uv_height=TH,
                                   source="data:image/png;base64," + base64.b64encode(b.getvalue()).decode())
    m["textures"] = [t]
    json.dump(m, open(os.path.join(D, f"present_{name}.bbmodel"), "w"))
    print(name, f"{w}x{h}x{d} tampa {lh} fita {rx}/{rz} textura {TW}x{TH}")
