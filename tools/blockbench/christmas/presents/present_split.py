# Christmas+ (11/12): manda os presentes (present_<tamanho>.bbmodel desta pasta) para o jogo.
#   python3 tools/blockbench/christmas/presents/present_split.py
# Para cada tamanho:
#   - copia o .bbmodel para assets/binoschristmas/bbmodel/ (o jogo le o modelo direto);
#   - separa a pintura em duas texturas CINZA: present_<tamanho>_paper.png (papel) e _ribbon.png (fita + laco).
#     O jogo pinta cada uma com o corante escolhido no tear. A fita e reconhecida pela cor (amarelo/laranja);
#     embaixo da fita o papel e preenchido com o papel do lado (presente vazio aparece sem fita).
import base64, colorsys, io, json, os, shutil
from PIL import Image

D = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.abspath(os.path.join(D, "../../../.."))
A = os.path.join(ROOT, "christmas/src/main/resources/assets/binoschristmas")
SIZES = ["tiny", "small", "block", "long", "flat", "huge"]

def is_ribbon(p):
    if p[3] == 0: return False
    h, s, v = colorsys.rgb_to_hsv(p[0] / 255, p[1] / 255, p[2] / 255)
    return 20 / 360 <= h <= 70 / 360 and s > 0.35

def lum(p): return 0.299 * p[0] + 0.587 * p[1] + 0.114 * p[2]

def gray(pixels, target):   # cinza com o tom medio virando "target" (as sombras e brilhos do Bino continuam)
    if not pixels: return lambda p: p
    ls = sorted(lum(p) for p in pixels); ref = ls[int(len(ls) * 0.6)] or 1
    def f(p):
        g = max(0, min(255, round(lum(p) / ref * target)))
        return (g, g, g, p[3])
    return f

os.makedirs(os.path.join(A, "bbmodel"), exist_ok=True)
os.makedirs(os.path.join(A, "textures/entity/present"), exist_ok=True)
for n in SIZES:
    path = os.path.join(D, f"present_{n}.bbmodel")
    m = json.load(open(path))
    im = Image.open(io.BytesIO(base64.b64decode(m["textures"][0]["source"].split(",")[1]))).convert("RGBA")
    W, H = im.size; px = im.load()
    rib = {(x, y) for y in range(H) for x in range(W) if is_ribbon(px[x, y])}
    pap = [(x, y) for y in range(H) for x in range(W) if px[x, y][3] > 0 and (x, y) not in rib]
    gp = gray([px[q] for q in pap], 215); gr = gray([px[q] for q in rib], 230)
    paper = Image.new("RGBA", (W, H), (0, 0, 0, 0)); ribbon = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    pp, rp = paper.load(), ribbon.load()
    for q in pap: pp[q] = gp(px[q])
    for (x, y) in rib: rp[x, y] = gr(px[x, y])
    # papel por baixo da fita: dentro de cada face (pelas UVs do modelo), a fita vira o papel mais perto da mesma face.
    # Face so de fita (o laco) fica vazia.
    rects = []
    for e in m["elements"]:
        for f in e.get("faces", {}).values():
            if "uv" not in f: continue
            u0, v0, u1, v1 = f["uv"]
            x0, x1 = sorted((int(round(u0)), int(round(u1)))); y0, y1 = sorted((int(round(v0)), int(round(v1))))
            if x1 > x0 and y1 > y0: rects.append((x0, y0, x1, y1))
    for (x0, y0, x1, y1) in rects:
        cells = [(x, y) for y in range(y0, min(y1, H)) for x in range(x0, min(x1, W))]
        src = [c for c in cells if c not in rib and px[c][3] > 0]
        if not src: continue
        for c in cells:
            if c in rib:
                q = min(src, key=lambda s_: (abs(s_[0] - c[0]) + abs(s_[1] - c[1]), s_))
                pp[c] = gp(px[q])
    paper.save(os.path.join(A, f"textures/entity/present/present_{n}_paper.png"))
    ribbon.save(os.path.join(A, f"textures/entity/present/present_{n}_ribbon.png"))
    shutil.copy(path, os.path.join(A, f"bbmodel/present_{n}.bbmodel"))
    print(n, W, "x", H, "fita:", len(rib), "px")
