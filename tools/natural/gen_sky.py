# Natural+ (26/12): nuvens pintadas do ceu de anime. Gera 2 texturas em tons de cinza com transparencia:
#   sky_cumulus.png (4096x384)  nuvens altas em volta do horizonte (360 graus, 0 a 33,75 graus de altura)
#   sky_clouds.png  (2048x2048) nuvens por cima da cabeca (repete nas 4 bordas)
# Cinza = luz (branco = lado do sol, escuro = sombra azulada); a cor de cada hora do dia vem do shader natural_sky.
# (26/12, referencias do Bino) Cada nuvem e' uma pilha de recortes: borda nitida e branca so do lado da luz, corpo em
# sombra grande e macia, e a parte de baixo se desfazendo no ceu. As de tras sao mais apagadas.
# Nao apaga texturas ja pintadas: para gerar de novo, use --force.
import os, sys
import numpy as np
from PIL import Image

OUT = os.path.join(os.path.dirname(__file__), '../../natural/src/main/resources/assets/binosnatural/textures/environment')
rng = np.random.default_rng(26)

def ss(a, b, x):
    t = np.clip((x - a) / (b - a), 0, 1)
    return t * t * (3 - 2 * t)

def perlin(w, h, fx, fy):
    """ruido de gradiente que repete nas bordas, com fx x fy celulas"""
    ang = rng.random((fy, fx)) * 2 * np.pi
    gx, gy = np.cos(ang).astype(np.float32), np.sin(ang).astype(np.float32)
    x = np.arange(w, dtype=np.float32) * fx / w
    y = np.arange(h, dtype=np.float32) * fy / h
    xi, yi = x.astype(int), y.astype(int)
    xf, yf = (x - xi)[None, :], (y - yi)[:, None]
    def corner(dx, dy):
        iy, ix = np.ix_((yi + dy) % fy, (xi + dx) % fx)
        return gx[iy, ix] * (xf - dx) + gy[iy, ix] * (yf - dy)
    u, v = xf ** 3 * (xf * (xf * 6 - 15) + 10), yf ** 3 * (yf * (yf * 6 - 15) + 10)
    top = corner(0, 0) * (1 - u) + corner(1, 0) * u
    bot = corner(0, 1) * (1 - u) + corner(1, 1) * u
    return top * (1 - v) + bot * v

def blur(m, r):
    """desfoque gaussiano que da a volta nas bordas"""
    fy, fx = np.fft.fftfreq(m.shape[0])[:, None], np.fft.rfftfreq(m.shape[1])[None, :]
    k = np.exp(-2 * (np.pi * r) ** 2 * (fx * fx + fy * fy))
    return np.fft.irfft2(np.fft.rfft2(m) * k, m.shape).astype(np.float32)

def paint(m, size, noise):
    """recorte (0 ou 1) -> luz e alfa. size = tamanho da nuvem em pixels; a luz vem de cima e da esquerda (y cresce para cima)"""
    def toward_light(r):   # 1 = logo ali na direcao da luz ja e' ceu
        d = r * 1.1
        return 1 - np.roll(blur(m, r), (-int(d * 0.80), int(d * 0.60)), (0, 1))
    big, mid, small = toward_light(size * 0.30), toward_light(size * 0.12), toward_light(size * 0.035)
    v = 0.30 * big + 0.42 * mid + 0.28 * small + noise
    side = ss(0.18, 0.40, v)
    light = 0.12 + 0.62 * ss(0.0, 0.75, 0.75 * big + 0.25 * v) + 0.10 * ss(0.40, 0.47, v) + 0.34 * ss(0.50, 0.57, v)
    soft = m * ss(0.45, 0.95, blur(m, size * 0.035))   # do lado da sombra a borda e' macia
    return light, m * side + soft * (1 - side)

def save(name, gray, alpha):
    path = os.path.join(OUT, name)
    if os.path.exists(path) and '--force' not in sys.argv:
        print(name, 'ja existe, nao mexi')
        return
    g = np.where(alpha > 0.002, np.clip(gray, 0, 1), 0.9)   # claro por baixo do transparente: sem borda escura
    g8, a8 = (g * 255 + 0.5).astype(np.uint8), (np.clip(alpha, 0, 1) * 255 + 0.5).astype(np.uint8)
    Image.fromarray(np.dstack([g8, g8, g8, a8])).save(path, optimize=True)
    print(name, 'cobertura %.2f' % alpha.mean(), 'tons', np.percentile(g[alpha > 0.5], [5, 25, 50, 75, 95]).round(2))

# ---- nuvens do horizonte
S = 2   # desenha no dobro e reduz (borda lisa)
W, H = 4096 * S, 384 * S

def disc(m, x, y, r):
    x0, x1, y0, y1 = max(0, int(x - r)), min(m.shape[1], int(x + r) + 2), max(0, int(y - r)), min(m.shape[0], int(y + r) + 2)
    if x1 > x0 and y1 > y0:
        m[y0:y1, x0:x1] |= (np.arange(x0, x1) - x)[None, :] ** 2 + (np.arange(y0, y1) - y)[:, None] ** 2 < r * r

def lump(m, x, y, r, depth):
    """bola com bolas menores na metade de cima do contorno"""
    disc(m, x, y, r)
    if depth == 0 or r < 4 * S: return
    for a in np.linspace(-0.1, np.pi + 0.1, 6) + rng.uniform(-0.25, 0.25, 6):
        q = r * rng.uniform(0.25, 0.52)
        lump(m, x + np.cos(a) * r * 0.9, y + np.sin(a) * r * 0.9, q, depth - 1)

def cumulus(canvas_g, canvas_a, cx, base, width, height, far):
    pad = int(height * 0.4) + 8
    w, h = int(width + 2 * pad), int(height * 1.4 + 2 * pad)
    g, a = np.zeros((h, w), np.float32), np.zeros((h, w), np.float32)
    yy = (np.arange(h)[:, None] - pad) / height
    x0 = int(cx - w / 2)
    ix = (x0 + np.arange(w)) % W
    noise = NOISE[np.ix_(np.arange(h) % H, ix)]
    sheets = 1 if height < 45 * S else 3 if height < 100 * S else 6
    peak = rng.uniform(-0.3, 0.3)
    for k in range(sheets):   # de tras (inteira) para a frente (mais baixas e mais estreitas)
        q = k / sheets
        tall, wide = height * (1 - 0.82 * q), width * (1 if k == 0 else rng.uniform(0.35, 0.65))
        mid = pad + width / 2 + (0 if k == 0 else rng.uniform(-0.5, 0.5) * (width - wide))
        m = np.zeros((h, w), bool)
        n = max(4, int(wide / tall * 5))
        for x in np.linspace(-0.92, 0.92, n) + rng.uniform(-0.05, 0.05, n):
            top = tall * max(0.14, 1 - abs((x - peak) / (1 + abs(peak))) ** 1.2) * rng.uniform(0.7, 1.0)
            r = min(tall * rng.uniform(0.15, 0.26), wide * 0.2)
            y = 0.0
            while y < top:
                lump(m, mid + x * wide / 2 + rng.uniform(-0.35, 0.35) * r, pad + y, r * (1 - 0.3 * y / tall), 2)
                y += r * 0.9
        light, alpha = paint(m.astype(np.float32), min(tall, wide), noise)
        # a de tras vai cheia ate a base; as da frente se desfazem embaixo e deixam ver a de tras
        t = yy * height / tall
        alpha = np.clip(alpha * (ss(-0.05, 0.25, t) if k == 0 else ss(0.0, 0.55, t + 0.6 * noise)), 0, 1)
        light = light * (0.80 + 0.20 * ss(0.0, 0.6, yy)) + 0.05 * q
        g, a = g * (1 - alpha) + light * alpha, a * (1 - alpha) + alpha
    g = g / np.maximum(a, 1e-4)
    g = g * (1 - far) + (0.18 + 0.42 * g) * far   # longe: menos contraste, mais azul
    iy = int(base) - pad + np.arange(h)
    ok = (iy >= 0) & (iy < H)
    at = np.ix_(iy[ok], ix)
    g, a = g[ok], a[ok]
    canvas_g[at] = canvas_g[at] * (1 - a) + g * a
    canvas_a[at] = canvas_a[at] * (1 - a) + a

def horizon():
    global NOISE
    NOISE = 0.22 * perlin(W, H, 128, 12) + 0.16 * perlin(W, H, 320, 30) + 0.07 * perlin(W, H, 800, 75)
    g, a = np.zeros((H, W), np.float32), np.zeros((H, W), np.float32)
    def row(count, base, width, height, far):
        for i in rng.permutation(count):
            cumulus(g, a, (i + rng.uniform(-0.35, 0.35)) * W / count, rng.uniform(*base) * S, rng.uniform(*width) * S, rng.uniform(*height) * S, far)
    row(26, (0, 6), (130, 300), (24, 56), 0.9)       # la no fundo, quase da cor do ceu
    row(11, (2, 10), (220, 420), (70, 130), 0.6)
    row(6, (4, 14), (280, 460), (130, 235), 0.0)     # as torres
    row(13, (2, 10), (120, 300), (22, 52), 0.15)     # baixas, na frente
    # contorno irregular, de pincel
    dx = 22 * perlin(W, H, 256, 24) + 10 * perlin(W, H, 900, 84)
    dy = 22 * perlin(W, H, 256, 24) + 10 * perlin(W, H, 900, 84)
    yy, xx = np.mgrid[0:H, 0:W]
    sy, sx = np.clip(yy + dy, 0, H - 1).astype(int), (xx + dx).astype(int) % W
    g, a = g[sy, sx], a[sy, sx]
    ga = (g * a).reshape(H // S, S, W // S, S).mean((1, 3))
    a = a.reshape(H // S, S, W // S, S).mean((1, 3))
    save('sky_cumulus.png', (ga / np.maximum(a, 1e-4))[::-1], a[::-1])

# ---- nuvens por cima da cabeca: poucas, separadas, com muito ceu limpo entre elas
def overhead():
    N = 2048
    warp = 40 * perlin(N, N, 6, 6) + 18 * perlin(N, N, 24, 24), 40 * perlin(N, N, 6, 6) + 18 * perlin(N, N, 24, 24)
    yy, xx = np.mgrid[0:N, 0:N].astype(np.float32)
    # contorno: caroços arredondados e farrapos esticados na direcao do vento
    rag = 0.55 * perlin(N, N, 9, 14) + 0.75 * (np.abs(perlin(N, N, 16, 26)) - 0.2) + 0.40 * perlin(N, N, 30, 70) + 0.25 * perlin(N, N, 70, 150)
    noise = 0.20 * perlin(N, N, 12, 16) + 0.12 * perlin(N, N, 40, 50)
    spots = []
    def place(count, size, gap):
        """posicoes sorteadas que nao encostam umas nas outras (contando a volta nas bordas)"""
        out = []
        for _ in range(4000):
            if len(out) == count: break
            r, x, y = rng.uniform(*size), rng.uniform(0, N), rng.uniform(0, N)
            if all(np.hypot((x - u + N / 2) % N - N / 2, (y - v + N / 2) % N - N / 2) > gap * (r + q) for u, v, q in spots):
                spots.append((x, y, r)); out.append((x, y, r))
        return out
    g, a = np.zeros((N, N), np.float32), np.zeros((N, N), np.float32)
    for count, size, gap in ((5, (170, 260), 1.25), (12, (75, 130), 1.1), (30, (22, 50), 1.0)):
        f = np.full((N, N), -9, np.float32)
        for x, y, r in place(count, size, gap):
            for j in range(4):   # cada nuvem: quatro manchas em fila torta
                u, v, q = x + (j - 1.5) * r * 0.45, y + rng.uniform(-0.3, 0.3) * r, r * rng.uniform(0.45, 0.8)
                dx, dy = (xx + warp[0] - u + N / 2) % N - N / 2, (yy + warp[1] - v + N / 2) % N - N / 2
                f = np.maximum(f, 1 - np.hypot(dx, dy * 1.5) / q)
        light, alpha = paint((f + rag > 0.12).astype(np.float32), sum(size) / 2 * 1.3, noise)
        g, a = g * (1 - alpha) + light * alpha, a * (1 - alpha) + alpha
    a = np.clip(a, 0, 1)
    save('sky_clouds.png', blur(g, 0.7) / np.maximum(blur(a, 0.7), 1e-3), blur(a, 0.7))

if __name__ == '__main__':
    horizon()
    overhead()
