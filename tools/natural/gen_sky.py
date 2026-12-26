# Natural+ (26/12): nuvens pintadas do ceu de anime. Gera 2 texturas em tons de cinza com transparencia:
#   sky_cumulus.png (8192x768)   nuvens grandes em volta do horizonte (360 graus, 0 a 33,75 graus de altura)
#   sky_clouds.png  (4096x2048)  16 nuvens soltas para o alto, em 4 colunas x 4 linhas de 1024x512 (AnimeSky espalha pelo ceu)
# Cinza = luz (branco = lado do sol, escuro = sombra azulada); a cor de cada hora do dia vem dos shaders.
# Cada nuvem e' uma pilha de recortes feitos de bolas dentro de bolas: a massa da a sombra grande, as bolas dao o relevo.
# Desenho das referencias do Bino: luz branca na beirada de cada monte, corpo azul-claro liso, base que se desfaz.
# Nao apaga texturas ja pintadas: para gerar de novo, use --force.
import os, sys
import numpy as np
from PIL import Image

OUT = os.path.join(os.path.dirname(__file__), '../../natural/src/main/resources/assets/binosnatural/textures/environment')
LIGHT = np.array([-0.46, 0.74, 0.49])   # de cima e da esquerda (y cresce para cima)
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

def warp(arrays, dx, dy):
    """contorno irregular, de pincel (da a volta no x)"""
    h, w = dx.shape
    yy, xx = np.mgrid[0:h, 0:w]
    sy, sx = np.clip(yy + dy, 0, h - 1).astype(int), (xx + dx).astype(int) % w
    return [a[sy, sx] for a in arrays]

class Sheet:
    """um recorte: bolas dentro de bolas, guardando a luz de cada uma"""
    def __init__(self, w, h):
        self.z, self.t = np.full((h, w), -1e9, np.float32), np.zeros((h, w), np.float32)

    def ball(self, x, y, zc, r, parent=None, depth=0):
        h, w = self.z.shape
        x0, x1, y0, y1 = max(0, int(x - r)), min(w, int(x + r) + 2), max(0, int(y - r)), min(h, int(y + r) + 2)
        if x1 <= x0 or y1 <= y0: return
        nx, ny = (np.arange(x0, x1) - x)[None, :] / r, (np.arange(y0, y1) - y)[:, None] / r
        d2 = nx * nx + ny * ny
        nz = np.sqrt(np.clip(1 - d2, 0, 1))
        z = zc + nz * r
        lit = nx * LIGHT[0] + ny * LIGHT[1] + nz * LIGHT[2]
        if parent is not None: lit = 0.62 * lit + 0.38 * (parent @ LIGHT)
        old = self.z[y0:y1, x0:x1]
        hit = (d2 < 1) & (z > old)
        old[hit] = z[hit]
        self.t[y0:y1, x0:x1][hit] = lit[hit] * 0.5 + 0.5
        if depth == 0 or r < 5: return
        for a in np.linspace(-0.3, np.pi + 0.3, 8) + rng.uniform(-0.25, 0.25, 8):
            tilt = rng.uniform(0.0, 0.95)
            n = np.array([np.cos(a) * np.cos(tilt), np.sin(a) * np.cos(tilt), np.sin(tilt)])
            self.ball(x + n[0] * r * 0.88, y + n[1] * r * 0.88, zc + n[2] * r * 0.88, r * rng.uniform(0.24, 0.50), n, depth - 1)

    def pile(self, cx, base, width, height, peak, columns, depth=3):
        """monte de bolas com base reta e um pico"""
        for x in np.linspace(-0.92, 0.92, columns) + rng.uniform(-0.05, 0.05, columns):
            top = height * max(0.14, 1 - abs((x - peak) / (1 + abs(peak))) ** 1.2) * rng.uniform(0.65, 1.0)
            r = min(height * rng.uniform(0.15, 0.27), width * 0.2)
            y = 0.0
            while y < top:
                self.ball(cx + x * width / 2 + rng.uniform(-0.35, 0.35) * r, base + y, rng.uniform(-0.3, 0.3) * r, r * (1 - 0.3 * y / height), None, depth)
                y += r * 0.9

def paint(m, t, size, noise):
    """recorte (0 ou 1) + relevo (0 a 1) -> luz e alfa. Como nas referencias: luz branca so na beirada virada para o sol,
    corpo azul-claro quase liso que escurece devagar, sem relevo espalhado por dentro (ele deixava a nuvem com cara de pedra)"""
    def toward_light(r):   # 1 = logo ali na direcao da luz ja e' ceu
        d = r * 1.1
        return 1 - np.roll(blur(m, r), (-int(d * 0.80), int(d * 0.60)), (0, 1))
    lobes = blur(m * t, max(1.0, size * 0.012)) / np.maximum(blur(m, max(1.0, size * 0.012)), 0.05)   # bolas, sem os riscos entre elas
    wide = toward_light(size * 0.30)
    v = 0.45 * wide + 0.40 * toward_light(size * 0.10) + 0.34 * lobes + 0.5 * noise
    inside = v[m > 0.5]
    if inside.size == 0: return m * 0, m
    half, white = np.quantile(inside, (0.42, 0.78))
    light = 0.12 + 0.40 * ss(0.05, 0.80, wide) + 0.10 * ss(half - 0.05, half + 0.05, v)
    light += (1 - light) * ss(white - 0.022, white + 0.022, v) * 0.95
    side = ss(0.15, 0.40, wide)
    soft = m * ss(0.40, 0.95, blur(m, size * 0.022))   # do lado da sombra a borda e' macia
    return np.clip(light, 0, 1), m * side + soft * (1 - side)

def stack(w, h, cx, base, width, height, sheets, noise, fade=0.55):
    """nuvem inteira: recortes de tras (o maior) para a frente (mais baixos e estreitos)"""
    g, a = np.zeros((h, w), np.float32), np.zeros((h, w), np.float32)
    peak = rng.uniform(-0.35, 0.35)
    yy = (np.arange(h)[:, None] - base) / height
    for k in range(sheets):
        q = k / sheets
        tall, wide = height * (1 - 0.82 * q), width * (1 if k == 0 else rng.uniform(0.3, 0.62))
        s = Sheet(w, h)
        s.pile(cx + (0 if k == 0 else rng.uniform(-0.5, 0.5) * (width - wide)), base, wide, tall, peak if k == 0 else rng.uniform(-0.4, 0.4), max(4, int(wide / tall * 5)))
        light, alpha = paint((s.z > -1e8).astype(np.float32), s.t, min(tall, wide), noise)
        t = yy * height / tall
        alpha = np.clip(alpha * (ss(-0.05, 0.25, t) if k == 0 else ss(0.0, fade, t + 1.2 * noise)), 0, 1)
        light = light * (0.82 + 0.18 * ss(0.0, 0.6, yy)) + 0.04 * q
        g, a = g * (1 - alpha) + light * alpha, a * (1 - alpha) + alpha
    return g, a   # g ja multiplicado por a

def save(name, g, a):
    path = os.path.join(OUT, name)
    g, a = blur(g, 0.6), np.clip(blur(a, 0.6), 0, 1)   # tira o serrilhado
    gray = np.where(a > 0.004, np.clip(g / np.maximum(a, 1e-3), 0, 1), 0.5)
    g8, a8 = (gray * 255 + 0.5).astype(np.uint8), (a * 255 + 0.5).astype(np.uint8)
    Image.fromarray(np.dstack([g8, g8, g8, a8])[::-1]).save(path)
    m = a > 0.6
    print(name, 'cobertura %.2f' % a.mean(), 'tons', np.percentile(gray[m], [10, 30, 50, 70, 88]).round(2), 'branco %.2f' % (gray[m] > 0.9).mean())

# ---- nuvens do horizonte
def horizon():
    W, H = 8192, 768
    noise_map = 0.08 * perlin(W, H, 160, 15) + 0.05 * perlin(W, H, 400, 38)
    G, A = np.zeros((H, W), np.float32), np.zeros((H, W), np.float32)
    def row(count, base, width, height, sheets, far):
        for i in rng.permutation(count):
            wd, ht, b = rng.uniform(*width), rng.uniform(*height), int(rng.uniform(*base))
            pad = int(ht * 0.4) + 8
            w, h = int(wd + 2 * pad), int(ht * 1.4 + 2 * pad)
            ix = (int((i + rng.uniform(-0.35, 0.35)) * W / count - w / 2) + np.arange(w)) % W
            g, a = stack(w, h, w / 2, pad, wd, ht, sheets, noise_map[np.ix_(np.arange(h) % H, ix)])
            g = g * (1 - far) + (0.20 * a + 0.42 * g) * far   # longe: menos contraste, mais azul
            iy = b - pad + np.arange(h)
            ok = (iy >= 0) & (iy < H)
            at = np.ix_(iy[ok], ix)
            G[at] = G[at] * (1 - a[ok]) + g[ok]
            A[at] = A[at] * (1 - a[ok]) + a[ok]
    row(26, (0, 12), (260, 600), (48, 112), 1, 0.9)       # la no fundo, quase da cor do ceu
    row(11, (4, 20), (440, 840), (140, 260), 3, 0.55)
    row(6, (8, 28), (560, 920), (270, 470), 8, 0.0)       # as torres
    row(13, (4, 20), (240, 600), (44, 104), 2, 0.12)      # baixas, na frente
    dx, dy = (12 * perlin(W, H, 300, 28) + 5 * perlin(W, H, 1000, 94) for _ in range(2))   # sem ondas menores: serrilhavam a borda
    save('sky_cumulus.png', *warp((G, A), dx, dy))

# ---- nuvens soltas do alto: cada uma de um tipo
CW, CH = 1024, 512

def cloud(parts, crumbs=0):
    """parts = montes (centro x, base, largura, altura, camadas), de tras para a frente; crumbs = pedacinhos soltos ao lado"""
    noise = 0.08 * perlin(CW, CH, 20, 10) + 0.05 * perlin(CW, CH, 50, 25)
    G, A = np.zeros((CH, CW), np.float32), np.zeros((CH, CW), np.float32)
    def over(g, a):
        G[:], A[:] = G * (1 - a) + g, A * (1 - a) + a
    s = Sheet(CW, CH)
    for _ in range(crumbs):   # dos lados e um pouco acima da base, menores quanto mais longe
        cx, base, width, height, _n = parts[rng.integers(len(parts))]
        far = rng.uniform(1.02, 1.45)
        x, y, r = cx + rng.choice([-1, 1]) * width * 0.6 * far, base + height * rng.uniform(0.1, 0.75), rng.uniform(9, 24) * (1.6 - far)
        if not 70 < x < CW - 200: continue   # cortado na borda do quadro
        for j in range(rng.integers(3, 7)):
            s.ball(x + j * r * rng.uniform(0.7, 1.1), y + rng.uniform(-0.2, 0.6) * r, 0, r * rng.uniform(0.5, 1.1), None, 1)
    light, alpha = paint((s.z > -1e8).astype(np.float32), s.t, 40, noise)
    over(light * alpha, alpha)
    for cx, base, width, height, sheets in parts:
        g, a = stack(CW, CH, cx, base, width, height, sheets, noise, 0.7)
        fade = ss(-0.02, 0.42, (np.arange(CH)[:, None] - base) / height + 1.6 * noise)   # a base se desfaz no ceu
        over(g * fade, a * fade)
    return G, A

def overhead():
    # todas de pe, com a base para baixo. AnimeSky.CELLS: 0 a 5 grandes, 6 a 10 medias, 11 a 15 grupos de pequenas
    kinds = [
        ([(512, 70, 760, 350, 6)], 5),                                                                  # monte largo
        ([(640, 70, 600, 270, 4), (380, 60, 560, 370, 6)], 6),                                          # torre com um ombro
        ([(300, 90, 440, 210, 3), (730, 90, 440, 240, 4), (520, 70, 520, 340, 5)], 4),                  # tres picos
        ([(512, 130, 860, 200, 5)], 8),                                                                 # banco comprido
        ([(330, 110, 560, 250, 5), (720, 90, 480, 170, 3)], 8),                                         # descendo para a direita
        ([(690, 110, 560, 260, 5), (300, 90, 480, 180, 3)], 8),                                         # descendo para a esquerda
        ([(512, 120, 520, 280, 4)], 5), ([(512, 130, 640, 210, 4)], 9), ([(512, 100, 420, 320, 4)], 4),
        ([(400, 140, 460, 200, 3), (680, 120, 340, 150, 2)], 9), ([(640, 140, 400, 220, 3), (380, 120, 380, 140, 2)], 9),
        ([(220, 250, 230, 110, 2), (520, 130, 360, 180, 3), (820, 270, 190, 90, 2)], 8),
        ([(280, 130, 330, 160, 3), (640, 280, 260, 120, 2), (830, 120, 200, 90, 1)], 8),
        ([(190, 160, 190, 90, 1), (430, 230, 280, 140, 2), (720, 150, 330, 150, 3)], 10),
        ([(330, 190, 420, 130, 2), (760, 240, 260, 100, 2)], 14),
        ([(512, 190, 300, 170, 3), (250, 160, 160, 70, 1), (790, 210, 170, 80, 1)], 12),
    ]
    G, A = np.zeros((CH * 4, CW * 4), np.float32), np.zeros((CH * 4, CW * 4), np.float32)
    edge = np.minimum(ss(6, 40, np.minimum(np.arange(CW), CW - 1 - np.arange(CW)))[None, :], ss(6, 40, np.minimum(np.arange(CH), CH - 1 - np.arange(CH)))[:, None])
    for i, (parts, crumbs) in enumerate(kinds):
        g, a = cloud([(cx, base, width * 0.76, height * 0.92, n) for cx, base, width, height, n in parts], crumbs)   # as bolas passam da largura pedida
        g, a = warp((g, a), *[8 * perlin(CW, CH, 36, 18) + 4 * perlin(CW, CH, 120, 60) for _ in range(2)])   # contorno de pincel
        r, c = 3 - i // 4, i % 4   # linha 0 = em cima na imagem pronta
        G[r * CH:(r + 1) * CH, c * CW:(c + 1) * CW], A[r * CH:(r + 1) * CH, c * CW:(c + 1) * CW] = g * edge, a * edge
        on, rim = a > 0.5, (a * (edge < 0.5)).max()
        print('  nuvem %2d: cheia %.2f, encosta na borda do quadro %.2f, tons' % (i, on.mean(), rim), np.percentile(g[on] / a[on], [10, 50, 90]).round(2))
        assert rim < 0.3, 'nuvem cortada na borda do quadro'
    save('sky_clouds.png', G, A)

if __name__ == '__main__':
    for name, make in (('sky_cumulus.png', horizon), ('sky_clouds.png', overhead)):
        if os.path.exists(os.path.join(OUT, name)) and '--force' not in sys.argv: print(name, 'ja existe, nao mexi')
        else: make()
