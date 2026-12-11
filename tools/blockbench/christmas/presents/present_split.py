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
    for (x, y) in rib:
        rp[x, y] = gr(px[x, y])
        # papel por baixo da fita: so onde a fita esta no meio do papel (dos dois lados, na linha ou na coluna)
        def scan(dx, dy):
            for r in range(1, 8):
                c = (x + dx * r, y + dy * r)
                if not (0 <= c[0] < W and 0 <= c[1] < H) or px[c][3] == 0: return None
                if c not in rib: return (r, c)
            return None
        best = None
        for a, b in (((-1, 0), (1, 0)), ((0, -1), (0, 1))):
            l, r = scan(*a), scan(*b)
            if l and r:
                c = min(l, r)
                if best is None or c[0] < best[0]: best = c
        best = best[1] if best else None
        if best: pp[x, y] = gp(px[best])
    paper.save(os.path.join(A, f"textures/entity/present/present_{n}_paper.png"))
    ribbon.save(os.path.join(A, f"textures/entity/present/present_{n}_ribbon.png"))
    shutil.copy(path, os.path.join(A, f"bbmodel/present_{n}.bbmodel"))
    print(n, W, "x", H, "fita:", len(rib), "px")
