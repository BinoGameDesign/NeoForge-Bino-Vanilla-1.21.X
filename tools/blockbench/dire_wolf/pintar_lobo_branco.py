# Dire wolf (03/12, pedido do Bino): repinta a textura como LOBO BRANCO, o mesmo tom em toda a pelagem.
# Nao mexe no modelo nem no mapa (usa o uv_offset de cada cubo do dire_wolf.bbmodel atual, a versao do Bino).
# Mantem: olhos ambar, nariz preto, boca/dentes, garras escuras, almofadas das patas.
# Rodar: python3 tools/blockbench/dire_wolf/pintar_lobo_branco.py
import json, os, io, base64
import numpy as np
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
P = os.path.join(HERE, "dire_wolf.bbmodel")
m = json.load(open(P))
W, H = m["resolution"]["width"], m["resolution"]["height"]
rng = np.random.default_rng(33)
WHITE = np.array([230, 228, 222.]); CLAW = np.array([72, 68, 66.]); NOSE = np.array([28, 24, 24.])
img = np.zeros((H, W, 4), np.float32)

def fur(x0, y0, x1, y1, col, along="v", light=0.0, shade=True, tip=None):
    w, h = x1 - x0, y1 - y0
    if w <= 0 or h <= 0: return
    n = rng.normal(0, 4, (h, w))
    strands = np.repeat(rng.normal(0, 6, (1, w)), h, 0) if along == "v" else np.repeat(rng.normal(0, 6, (h, 1)), w, 1)
    lines = (rng.random((h, w)) < 0.06) * -14
    t = np.linspace(0, 1, h)[:, None] if h > 1 else np.zeros((1, 1))
    sh = -22 * t ** 1.5 if shade else 0
    c = col[None, None, :] + (n + strands + lines + sh + light * 8)[..., None]
    if tip is not None:
        k = np.linspace(0, 1, h)[:, None, None] if along == "v" else np.linspace(0, 1, w)[None, :, None]
        c = c * (1 - k * 0.7) + tip * k * 0.7
    # sombra fria (azulada) no branco, para nao ficar chapado
    c[..., 2] += 4
    img[y0:y1, x0:x1, :3] = np.clip(c, 0, 255); img[y0:y1, x0:x1, 3] = 255

for e in m["elements"]:
    w, h, d = [int(round(e["to"][i] - e["from"][i])) for i in range(3)]
    u, v = e.get("uv_offset", [0, 0]); n = e["name"].lower()
    col = WHITE; tip = None
    if n.startswith("nose"): col = NOSE
    fur(u + d, v, u + d + w, v + d, col, along="h", light=1, shade=False)
    fur(u + d + w, v, u + d + 2 * w, v + d, col, along="h", light=-1.5, shade=False)
    fur(u, v + d, u + 2 * (d + w), v + d + h, col, along="v", tip=tip)
    if n == "head":
        ey = v + d + 2
        for ex in (u + d + 1, u + d + w - 3):
            img[ey, ex:ex + 2, :3] = (240, 172, 40); img[ey + 1, ex:ex + 2, :3] = (200, 120, 24)
            img[ey + 1, ex + (1 if ex < u + d + w // 2 else 0), :3] = (12, 10, 10)
            img[ey - 1, ex - 1:ex + 3, :3] = (150, 146, 140)   # contorno do olho
    if n.startswith("snout"):
        img[v + d + h - 1, u + d:u + d + w, :3] = (60, 44, 46)   # linha da boca
    if n.startswith("nose"):
        img[v + d, u + d:u + d + w, :3] = (70, 60, 60)
    if n.startswith("finger"):   # dedos brancos, garra escura na ponta (frente do dedo)
        img[v + d:v + d + h, u + d:u + d + w, :3] = CLAW
        img[v:v + d, u + d + w:u + d + 2 * w, :3] = (58, 50, 52)
    if n.startswith("paw"):
        img[v:v + d, u + d + w:u + d + 2 * w, :3] = (58, 50, 52)   # almofadas

png = Image.fromarray(img.round().astype(np.uint8), "RGBA")
png.save(os.path.join(HERE, "dire_wolf.png"))
buf = io.BytesIO(); png.save(buf, "PNG")
m["textures"][0]["source"] = "data:image/png;base64," + base64.b64encode(buf.getvalue()).decode()
json.dump(m, open(P, "w"), indent=1)
print("ok")
