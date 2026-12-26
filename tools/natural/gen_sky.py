# Natural+ (26/12): nuvens pintadas do ceu de anime. Gera 2 texturas em tons de cinza com transparencia:
#   sky_cumulus.png (4096x384)  nuvens altas em volta do horizonte (360 graus, 0 a 33,75 graus de altura)
#   sky_clouds.png  (2048x2048) nuvens por cima da cabeca (repete nas 4 bordas)
# Cinza = luz (branco = lado do sol, escuro = sombra); a cor de cada hora do dia vem do shader natural_sky.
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

def tones(t):
    """tres tons chapados com borda macia, como pintura de anime"""
    return 0.10 + 0.14 * t + 0.34 * ss(0.36, 0.44, t) + 0.42 * ss(0.60, 0.68, t)

def save(name, gray, alpha):
    path = os.path.join(OUT, name)
    if os.path.exists(path) and '--force' not in sys.argv:
        print(name, 'ja existe, nao mexi')
        return
    g = np.where(alpha > 0.002, np.clip(gray, 0, 1), 0.9)   # claro por baixo do transparente: sem borda escura
    g8, a8 = (g * 255 + 0.5).astype(np.uint8), (np.clip(alpha, 0, 1) * 255 + 0.5).astype(np.uint8)
    Image.fromarray(np.dstack([g8, g8, g8, a8])).save(path, optimize=True)
    print(name, 'cobertura %.2f' % alpha.mean(), 'tons', np.percentile(g[alpha > 0.5], [5, 25, 50, 75, 95]).round(2))

# ---- nuvens do horizonte: bolas dentro de bolas, cada uma com luz e sombra
S = 2   # desenha no dobro e reduz (borda lisa)
W, H = 4096 * S, 384 * S
LIGHT = np.array([-0.42, 0.74, 0.52])

def cumulus(canvas_g, canvas_a, cx, base, width, height, contrast):
    m = int(height * 0.25) + 8
    w, h = int(width + 2 * m), int(height * 1.35 + 2 * m)
    z = np.full((h, w), -1e9, np.float32)
    t = np.zeros((h, w), np.float32)
    def ball(x, y, zc, r, pn, depth):
        x0, x1, y0, y1 = max(0, int(x - r)), min(w, int(x + r) + 2), max(0, int(y - r)), min(h, int(y + r) + 2)
        if x1 <= x0 or y1 <= y0: return
        nx = (np.arange(x0, x1) - x)[None, :] / r
        ny = (np.arange(y0, y1) - y)[:, None] / r
        d2 = nx * nx + ny * ny
        nz = np.sqrt(np.clip(1 - d2, 0, 1))
        hit = (d2 < 1) & (zc + nz * r > z[y0:y1, x0:x1])
        own = nx * LIGHT[0] + ny * LIGHT[1] + nz * LIGHT[2]
        lit = own if pn is None else 0.6 * own + 0.4 * (pn @ LIGHT)
        z[y0:y1, x0:x1] = np.where(hit, zc + nz * r, z[y0:y1, x0:x1])
        t[y0:y1, x0:x1] = np.where(hit, lit * 0.5 + 0.5, t[y0:y1, x0:x1])
        if depth == 0 or r < 5 * S: return
        for _ in range(7 if depth == 2 else 5):
            a = rng.uniform(-0.25, np.pi + 0.25)
            tilt = rng.uniform(0.1, 0.75)
            n = np.array([np.cos(a) * np.cos(tilt), np.sin(a) * np.cos(tilt), np.sin(tilt)])
            ball(x + n[0] * r * 0.85, y + n[1] * r * 0.85, zc + n[2] * r * 0.85, r * rng.uniform(0.32, 0.55), n, depth - 1)
    peak = rng.uniform(-0.35, 0.35)
    n = max(5, int(width / height * 7))
    for x in np.linspace(-0.9, 0.9, n) + rng.uniform(-0.06, 0.06, n):
        top = height * max(0.16, 1 - abs((x - peak) / (1 + abs(peak))) ** 1.15) * rng.uniform(0.65, 1.0)
        y = 0.0
        while y < top:
            r = min(height * rng.uniform(0.13, 0.22) * (1 - 0.35 * y / height), width * 0.16)
            ball(m + (x * 0.5 + 0.5) * width + rng.uniform(-0.3, 0.3) * r, m + y, rng.uniform(-0.3, 0.3) * r, r, None, 2)
            y += r * 0.95
    a = (z > -1e8).astype(np.float32)
    rel = (np.arange(h)[:, None] - m) / height
    t = t - 0.20 * (1 - ss(0.0, 0.55, rel))   # a parte de baixo fica na sombra
    yy = (int(base) - m + np.arange(h))
    ok = (yy >= 0) & (yy < H)
    xx = (int(cx - w / 2) + np.arange(w)) % W
    iy, ix = np.ix_(yy[ok], xx)
    a, t = a[ok], t[ok]
    a = a * ss(-0.02, 0.05, rel[ok] + 0.02 * np.sin(xx * 2 * np.pi * 90 / W)[None, :])   # base reta
    g = 0.78 + (tones(t + NOISE[iy, ix]) - 0.78) * contrast
    canvas_g[iy, ix] = canvas_g[iy, ix] * (1 - a) + g * a
    canvas_a[iy, ix] = canvas_a[iy, ix] * (1 - a) + a

def horizon():
    global NOISE
    NOISE = 0.10 * perlin(W, H, 512, 48) + 0.06 * perlin(W, H, 1024, 96)
    g, a = np.full((H, W), 0.9, np.float32), np.zeros((H, W), np.float32)
    def row(count, base, width, height, contrast):
        for i in rng.permutation(count):
            cumulus(g, a, (i + rng.uniform(-0.3, 0.3)) * W / count, rng.uniform(*base) * S, rng.uniform(*width) * S, rng.uniform(*height) * S, contrast)
    row(44, (3, 8), (110, 230), (14, 34), 0.55)      # fileira la no fundo
    row(20, (9, 18), (150, 340), (36, 80), 0.8)
    row(8, (16, 30), (300, 520), (120, 235), 1.0)    # as torres grandes
    row(12, (6, 14), (160, 320), (24, 46), 0.9)      # nuvens baixas na frente
    # contorno irregular, de pincel
    dx = 26 * perlin(W, H, 256, 24) + 9 * perlin(W, H, 1024, 96)
    dy = 26 * perlin(W, H, 256, 24) + 9 * perlin(W, H, 1024, 96)
    yy, xx = np.mgrid[0:H, 0:W]
    sy, sx = np.clip(yy + dy, 0, H - 1).astype(int), (xx + dx).astype(int) % W
    g, a = g[sy, sx], a[sy, sx]
    ga = (g * a).reshape(H // S, S, W // S, S).mean((1, 3))
    a = a.reshape(H // S, S, W // S, S).mean((1, 3))
    save('sky_cumulus.png', (ga / np.maximum(a, 1e-4))[::-1], a[::-1])

# ---- nuvens por cima da cabeca: flocos quebrados, borda clara e miolo na sombra
def overhead():
    N = 2048
    field = perlin(N, N, 3, 4) + 0.55 * perlin(N, N, 6, 9)
    puffs = sum(0.62 ** i * np.abs(perlin(N, N, 10 * 2 ** i, 14 * 2 ** i)) for i in range(5))
    f = field / field.std() + 0.62 * (puffs - puffs.mean()) / puffs.std()
    yy, xx = np.mgrid[0:N, 0:N]
    sy = (yy + 60 * perlin(N, N, 8, 8) + 16 * perlin(N, N, 40, 40)).astype(int) % N
    sx = (xx + 60 * perlin(N, N, 8, 8) + 16 * perlin(N, N, 40, 40)).astype(int) % N
    f = f[sy, sx]
    cover = f - np.percentile(f, 64)
    soft = sum(np.roll(cover, (i, j), (0, 1)) for i in range(-12, 13, 6) for j in range(-12, 13, 6)) / 25
    side = np.clip((soft - np.roll(soft, (14, 14), (0, 1))) * 1.1, -0.3, 0.3)
    t = 0.80 - 0.42 * ss(0.25, 1.3, soft) + side
    save('sky_clouds.png', tones(t), ss(0.0, 0.16, cover))

if __name__ == '__main__':
    horizon()
    overhead()
