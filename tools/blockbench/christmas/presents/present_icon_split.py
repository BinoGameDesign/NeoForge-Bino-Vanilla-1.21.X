# Christmas+ (13/12): icone do presente do Bino (present_icon.png, colorido) -> duas camadas cinza do item:
#   textures/item/present_box.png (papel, tint 0) e present_ribbon.png (fita + laco, tint 1). O jogo pinta com o corante.
#   python3 tools/blockbench/christmas/presents/present_icon_split.py
import colorsys, os
from PIL import Image
D = os.path.dirname(os.path.abspath(__file__))
T = os.path.join(D, "../../../../christmas/src/main/resources/assets/binoschristmas/textures/item")
im = Image.open(os.path.join(D, "present_icon.png")).convert("RGBA"); px = im.load(); W, H = im.size
def rib(p):
    h, s, v = colorsys.rgb_to_hsv(*[c / 255 for c in p[:3]])
    return p[3] > 0 and 20 / 360 <= h <= 70 / 360 and s > 0.35
def lum(p): return 0.299 * p[0] + 0.587 * p[1] + 0.114 * p[2]
for name, want, target in (("present_box", False, 215), ("present_ribbon", True, 230)):
    pts = [(x, y) for y in range(H) for x in range(W) if px[x, y][3] > 0 and rib(px[x, y]) == want]
    ls = sorted(lum(px[q]) for q in pts); ref = ls[int(len(ls) * 0.6)] or 1
    out = Image.new("RGBA", (W, H), (0, 0, 0, 0)); po = out.load()
    for q in pts:
        g = max(0, min(255, round(lum(px[q]) / ref * target))); po[q] = (g, g, g, px[q][3])
    out.save(os.path.join(T, name + ".png")); print(name, len(pts), "px")
