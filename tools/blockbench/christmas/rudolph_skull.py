# (23/12) Cranio do Rudolph: cabeca do reindeer_male.bbmodel (galhada e proporcoes do Bino) so no osso.
# Gera bbmodel/rudolph_skull_3d.bbmodel (o bloco, o item e a cabeca do boneco de neve usam o mesmo) e textures/entity/rudolph_skull.png
# Uso: python3 tools/blockbench/christmas/rudolph_skull.py   (apaga o que foi editado no .bbmodel do cranio)
import base64, io, json, os, random, uuid
from PIL import Image
HERE = os.path.dirname(os.path.abspath(__file__)); A = os.path.normpath(HERE + "/../../../christmas/src/main/resources/assets/binoschristmas")
SRC = json.load(open(HERE + "/reindeer_male.bbmodel")); SKIN = Image.open(A + "/textures/entity/reindeer/rudolph_male.png").convert("RGBA")
E = {e["uuid"]: e for e in SRC["elements"]}; G = {g["uuid"]: g for g in SRC["groups"]}
D = (0, -24.1, 9.4)                       # leva a cabeca para o meio do bloco, com o focinho no chao
rnd = random.Random(24); U = lambda: str(uuid.UUID(int=rnd.getrandbits(128)))
mv = lambda p: [round(a + b, 4) for a, b in zip(p, D)]
img = Image.new("RGBA", (128, 128)); els, groups = [], []

BONE = [(243, 234, 208), (232, 220, 188), (214, 199, 162), (188, 170, 131), (150, 131, 96)]
PAL = {"osso": BONE, "topo": [(248, 241, 219), (240, 230, 203), (226, 212, 178), (200, 183, 145), (165, 146, 109)], "dente": [(250, 246, 232), (240, 233, 212), (222, 211, 182), (196, 181, 146), (170, 152, 116)],
       "preto": [(20, 15, 16), (14, 10, 11), (10, 7, 8), (8, 5, 6), (5, 3, 4)], "nariz": [(222, 58, 44), (190, 32, 26), (158, 20, 20), (124, 12, 16), (88, 8, 12)]}
cur = [0, 0, 0]
def alloc(w, h):                          # a galhada fica em y >= 67: aqui em cima esta livre
    if cur[0] + w > 128: cur[0] = 0; cur[1] += cur[2]; cur[2] = 0
    x, y = cur[0], cur[1]; cur[0] += w; cur[2] = max(cur[2], h); assert y + h <= 66; return x, y
def cube(name, a, s, kind, rot=(0, 0, 0), inf=0.0, org=None, crack=0):
    w, h, d = s; u, v = alloc(2 * (w + d), d + h); b = [x + y for x, y in zip(a, s)]
    F = dict(east=(u, v + d, d, h), north=(u + d, v + d, w, h), west=(u + d + w, v + d, d, h), south=(u + 2 * d + w, v + d, w, h), up=(u + d, v, w, d), down=(u + d + w, v, w, d))
    for f, (x0, y0, fw, fh) in F.items():
        base = {"up": .5, "north": 1.1, "east": 1.5, "west": 1.5, "south": 2.1, "down": 3.1}[f]
        for y in range(fh):
            for x in range(fw):
                edge = .5 if f in ("east", "west", "north") and y == fh - 1 else 0
                img.putpixel((x0 + x, y0 + y), PAL[kind][max(0, min(4, round(base + edge + rnd.gauss(0, .45))))] + (255,))
        if crack and f in ("up", "east", "west", "north"):      # rachadura fina
            x, y = rnd.randrange(fw), 0
            while y < fh and x in range(fw): img.putpixel((x0 + x, y0 + y), PAL[kind][4] + (255,)); y += 1; x += rnd.choice((-1, 0, 0, 1))
    r = lambda k: [F[k][0], F[k][1], F[k][0] + F[k][2], F[k][1] + F[k][3]]; faces = {k: {"uv": r(k), "texture": 0} for k in ("north", "east", "south", "west")}
    q = r("up"); faces["up"] = {"uv": [q[2], q[3], q[0], q[1]], "texture": 0}; q = r("down"); faces["down"] = {"uv": [q[2], q[1], q[0], q[3]], "texture": 0}
    e = {"name": name, "box_uv": True, "from": mv(a), "to": mv(b), "origin": mv(org or [(x + y) / 2 for x, y in zip(a, b)]), "rotation": list(rot), "inflate": inf, "uv_offset": [u, v], "faces": faces, "type": "cube", "uuid": U(), "color": 0, "autouv": 0}
    els.append(e); return e["uuid"]
def group(name, org, ch, rot=(0, 0, 0)): g = dict(name=name, origin=org, rotation=list(rot), uuid=U(), export=True, isOpen=True, visibility=True, color=0); groups.append(g); return {"uuid": g["uuid"], "isOpen": True, "children": ch}

P = (0, 28.4, -10.6)                      # o focinho desce a partir da testa
tilt = lambda *a, **k: cube(*a, rot=(-17, 0, 0), org=P, **k)
sk = [cube("cranio", (-2.5, 26.6, -9.4), (5, 5, 4), "osso", inf=-.1, crack=1), cube("nuca", (-2, 25.9, -7.2), (4, 3, 2), "osso", inf=-.2), cube("topo", (-2, 30.7, -10), (4, 1, 4), "topo", inf=-.1, rot=(5, 0, 0), crack=1),
      cube("testa", (-2.5, 28.7, -11.9), (5, 3, 3), "topo", inf=-.25, rot=(-14, 0, 0), crack=1), cube("orbita", (-2.5, 27.2, -11.2), (5, 2, 2), "preto", inf=-.02),
      tilt("nasal", (-1.5, 28.2, -15.6), (3, 1, 5), "topo", inf=-.05, crack=1), tilt("maxila", (-1.5, 26.3, -14.4), (3, 2, 5), "osso", inf=.05), tilt("ponta", (-1, 26.6, -16), (2, 1, 2), "osso", inf=.1), tilt("narina", (-1, 27.4, -15.4), (2, 1, 2), "preto", inf=-.08), tilt("nariz", (-1, 27.1, -17.1), (2, 2, 2), "nariz", inf=-.12, crack=1)]
for s in (1, -1):
    m = lambda x, w: x if s > 0 else -x - w
    sk += [cube("sobrancelha", (m(1.7, 1), 29, -12), (1, 1, 4), "topo", inf=.12, rot=(-10, s * -10, 0)), cube("zigoma", (m(1.9, 1), 26.3, -11.8), (1, 1, 4), "osso", inf=.05, rot=(-6, s * -8, 0)), cube("canto", (m(1.9, 1), 27, -9.4), (1, 2, 1), "osso", inf=.15), cube("lacrimal", (m(1.35, 1), 27.1, -12.2), (1, 2, 1), "osso", inf=.08, rot=(-10, 0, 0)),
           cube("orelha_osso", (m(2.1, 1), 27.7, -7.6), (1, 1, 1), "osso", inf=.1), tilt("dentes", (m(.75, 1), 25.7, -13.6), (1, 1, 4), "dente", inf=-.18)]
eyes = group("olhos", mv((0, 28.2, -11)), [cube("olho", (x, 27.7, -11.5), (1, 1, 1), "nariz", inf=-.1) for x in (1.75, -2.75)])   # o jogo so mostra no boneco de neve da invocacao

def copy(n):                              # galhada: os mesmos cubos, giros e pixels do Rudolph
    if isinstance(n, str):
        e = json.loads(json.dumps(E[n])); e["uuid"] = U(); e["from"], e["to"], e["origin"] = mv(e["from"]), mv(e["to"]), mv(e["origin"]); e.setdefault("rotation", [0, 0, 0]); els.append(e)
        w, h, d = [round(b - a) for a, b in zip(e["from"], e["to"])]; u, v = e["uv_offset"]
        for y in range(d + h):
            for x in range(2 * (w + d)): img.putpixel((u + x, v + y), SKIN.getpixel((u + x, v + y)))
        return e["uuid"]
    g = {**G[n["uuid"]], **n}; return group(g["name"], mv(g["origin"]), [copy(c) for c in n["children"]], g.get("rotation") or (0, 0, 0))
def find(n, name):
    if isinstance(n, str): return None
    if G[n["uuid"]]["name"] == name: return n
    return next((r for c in n["children"] if (r := find(c, name))), None)
ant = [copy(next(r for n in SRC["outliner"] if (r := find(n, k)))) for k in ("antler_r", "antler_l")]
out = [group("cranio", mv((0, 28.2, -8)), sk + ant + [eyes])]
img.save(A + "/textures/entity/rudolph_skull.png"); b = io.BytesIO(); img.save(b, "PNG")
M = {**{k: v for k, v in SRC.items() if k not in ("elements", "groups", "outliner", "textures", "animations")}, "name": "rudolph_skull_3d", "model_identifier": "rudolph_skull", "elements": els, "groups": groups, "outliner": out,
     "textures": [{**SRC["textures"][0], "name": "rudolph_skull", "folder": "entity", "uuid": U(), "source": "data:image/png;base64," + base64.b64encode(b.getvalue()).decode()}]}
json.dump(M, open(A + "/bbmodel/rudolph_skull_3d.bbmodel", "w"), separators=(",", ":"))
print(len(els), "cubos; mais baixo", min(e["from"][1] for e in els if e["name"] != "beam_r"))
