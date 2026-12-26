# Natural+ (26/12): nuvens pintadas do ceu de anime. Gera 2 texturas em tons de cinza com transparencia:
#   sky_cumulus.png (8192x768)   nuvens grandes em volta do horizonte (360 graus, 0 a 33,75 graus de altura)
#   sky_clouds.png  (4096x2048)  16 nuvens soltas para o alto, em 4 colunas x 4 linhas de 1024x512 (AnimeSky espalha pelo ceu)
# Cinza = luz (branco = lado do sol, escuro = sombra azulada); a cor de cada hora do dia vem dos shaders.
# Cada nuvem e' uma pilha de recortes feitos de bolas dentro de bolas: a massa da a sombra grande, as bolas dao o relevo.
# As nuvens do alto vem quase todas de fotos (natural/art/nuvens, dominio publico), repintadas em tons chapados.
# Nao apaga texturas ja pintadas: para gerar de novo, use --force.
import os, sys
import numpy as np
from PIL import Image

OUT = os.path.join(os.path.dirname(__file__), '../../natural/src/main/resources/assets/binosnatural/textures/environment')
PHOTOS = os.path.join(os.path.dirname(__file__), '../../natural/art/nuvens')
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
    """recorte (0 ou 1) + relevo (0 a 1) -> luz e alfa"""
    def toward_light(r):   # 1 = logo ali na direcao da luz ja e' ceu
        d = r * 1.1
        return 1 - np.roll(blur(m, r), (-int(d * 0.80), int(d * 0.60)), (0, 1))
    mass = 0.55 * toward_light(size * 0.28) + 0.45 * toward_light(size * 0.11)
    v = 0.55 * mass + 0.62 * t + noise
    inside = v[m > 0.5]
    if inside.size == 0: return m * 0, m
    shade, mid, white = np.quantile(inside, (0.30, 0.60, 0.83))   # quanto da nuvem fica em cada tom
    w = 0.012
    light = 0.06 + 0.42 * ss(0.0, 0.85, mass) + 0.10 * ss(0.35, 0.80, t) + 0.09 * ss(shade - w, shade + w, v) + 0.14 * ss(mid - w, mid + w, v)
    light += (1 - light) * ss(white - w, white + w, v) * 0.92
    side = ss(0.15, 0.40, mass)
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
    noise_map = 0.07 * perlin(W, H, 160, 15) + 0.05 * perlin(W, H, 400, 38) + 0.035 * perlin(W, H, 1000, 94)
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
    dx = 14 * perlin(W, H, 300, 28) + 8 * perlin(W, H, 1000, 94) + 3 * perlin(W, H, 2600, 244)
    dy = 14 * perlin(W, H, 300, 28) + 8 * perlin(W, H, 1000, 94) + 3 * perlin(W, H, 2600, 244)
    save('sky_cumulus.png', *warp((G, A), dx, dy))

# ---- nuvens soltas do alto: cada uma de um tipo
CW, CH = 1024, 512

def fluffy(width, height, sheets, crumbs):
    """monte fofo, com pedacinhos soltos em volta"""
    noise = 0.07 * perlin(CW, CH, 20, 10) + 0.05 * perlin(CW, CH, 50, 25) + 0.03 * perlin(CW, CH, 120, 60)
    base = (CH - height) * 0.42
    g, a = stack(CW, CH, CW / 2, base, width, height, sheets, noise, 0.7)
    a2 = ss(0.0, 0.45, (np.arange(CH)[:, None] - base) / height + 2.0 * noise)   # a base se desfaz
    g, a = g * a2, a * a2
    s = Sheet(CW, CH)
    for _ in range(crumbs):
        ang, far = rng.uniform(0, 2 * np.pi), rng.uniform(1.0, 1.35)
        x, y, r = CW / 2 + np.cos(ang) * width / 2 * far, base + height * 0.4 + np.sin(ang) * height * 0.62 * far, rng.uniform(4, 15)
        for j in range(rng.integers(2, 6)):
            s.ball(x + j * r * rng.uniform(0.7, 1.3), y + rng.uniform(-0.5, 0.8) * r, 0, r * rng.uniform(0.5, 1.1), None, 1)
    light, alpha = paint((s.z > -1e8).astype(np.float32), s.t, 34, noise)
    return g * (1 - alpha) + light * alpha, a * (1 - alpha) + alpha

def photo(name, thin=False, turn=0.0):
    """nuvem tirada de foto (natural/art/nuvens): o azul do ceu vira transparencia, a luz da nuvem vira cinza"""
    im = Image.open(os.path.join(PHOTOS, name)).convert('RGB')
    k = min(CW * 0.90 / im.width, CH * 0.88 / im.height, 2.4)   # recorte pequeno fica menor, nao borrado
    im = im.resize((int(im.width * k), int(im.height * k)), Image.LANCZOS)
    rgb = np.asarray(im)[::-1].astype(np.float32) / 255   # y cresce para cima
    h, w = rgb.shape[:2]
    rgb = np.dstack([blur(rgb[..., c], 1.3) for c in range(3)])
    white = 1 - (rgb.max(2) - rgb.min(2)) / np.maximum(rgb.max(2), 1e-3)   # 1 = cinza ou branco, baixo = azul
    # cor do ceu limpo: um plano ajustado nos pedacos mais azuis
    pts = [(x / w, y / h, np.percentile(white[y:y + h // 6, x:x + w // 8], 10)) for y in range(0, h - h // 6 + 1, h // 6) for x in range(0, w - w // 8 + 1, w // 8)]
    pts = np.array(pts)
    pts = pts[pts[:, 2] < np.percentile(pts[:, 2], 15) + 0.12]
    fit = np.linalg.lstsq(np.c_[pts[:, 0], pts[:, 1], np.ones(len(pts))], pts[:, 2], rcond=None)[0] if len(pts) > 5 else [0, 0, pts[:, 2].mean()]
    sky = fit[0] * np.linspace(0, 1, w)[None, :] + fit[1] * np.linspace(0, 1, h)[:, None] + fit[2]
    a = np.clip((white - sky) / np.maximum(np.percentile(white, 99) - sky, 0.05), 0, 1)
    a = ss(0.10, 1.0, a) if thin else ss(0.14, 0.62, a)
    lum = rgb @ np.array([0.3, 0.59, 0.11], np.float32)
    inside = lum[a > 0.6]
    q = np.interp(lum, np.quantile(inside, [0.0, 0.10, 0.30, 0.50, 0.70, 0.85, 1.0]), [0.05, 0.18, 0.38, 0.56, 0.76, 0.97, 1.0])
    if thin: q = 0.55 + 0.45 * a
    else: q = 0.45 * q + 0.55 * (0.16 + 0.26 * ss(0.25, 0.33, q) + 0.22 * ss(0.50, 0.58, q) + 0.36 * ss(0.72, 0.80, q))   # um pouco chapado, como pintura
    m = 0.10 if thin else 0.05   # o corte da foto se desfaz
    ex, ey = np.minimum(np.arange(w), w - 1 - np.arange(w)) / w, np.minimum(np.arange(h), h - 1 - np.arange(h)) / h
    a = a * ss(0.0, m, ex)[None, :] * ss(0.0, m, ey)[:, None]
    G, A = np.zeros((CH, CW), np.float32), np.zeros((CH, CW), np.float32)
    y, x = (CH - h) // 2, (CW - w) // 2
    G[y:y + h, x:x + w], A[y:y + h, x:x + w] = q * a, a
    if turn:
        G, A = (np.asarray(Image.fromarray(v).rotate(turn, Image.BICUBIC)).clip(0, 1) for v in (G, A))
    return G, A

def overhead():
    # as 10 primeiras tem corpo; da 10 em diante sao fiapos (AnimeSky.Puff.wispy)
    kinds = [
        lambda: photo('01_old_inlet.jpg'), lambda: photo('02_old_inlet.jpg'), lambda: photo('03_old_inlet.jpg'), lambda: photo('04_old_inlet.jpg'),
        lambda: photo('05_mortuary_chapel.jpg'), lambda: photo('06_mortuary_chapel.jpg'), lambda: photo('07_mortuary_chapel.jpg'), lambda: fluffy(720, 300, 6, 16),
        lambda: fluffy(560, 330, 7, 10), lambda: fluffy(640, 240, 5, 22), lambda: photo('10_old_inlet.jpg', True), lambda: photo('11_old_inlet.jpg', True),
        lambda: photo('12_mortuary_chapel.jpg', True, 19.5), lambda: photo('13_mortuary_chapel.jpg', True), lambda: photo('14_feathered_sky.jpg', True), lambda: photo('15_feathered_sky.jpg', True),
    ]
    G, A = np.zeros((CH * 4, CW * 4), np.float32), np.zeros((CH * 4, CW * 4), np.float32)
    edge = np.minimum(ss(6, 50, np.minimum(np.arange(CW), CW - 1 - np.arange(CW)))[None, :], ss(6, 40, np.minimum(np.arange(CH), CH - 1 - np.arange(CH)))[:, None])
    for i, make in enumerate(kinds):
        g, a = make()
        if i < 10:   # contorno de pincel; nos fiapos ele viraria arranhao
            g, a = warp((g, a), *[7 * perlin(CW, CH, 36, 18) + 5 * perlin(CW, CH, 120, 60) + 2 * perlin(CW, CH, 320, 160) for _ in range(2)])
        r, c = 3 - i // 4, i % 4   # linha 0 = em cima na imagem pronta
        G[r * CH:(r + 1) * CH, c * CW:(c + 1) * CW], A[r * CH:(r + 1) * CH, c * CW:(c + 1) * CW] = g * edge, a * edge
        on = a > 0.5
        print('  nuvem %2d: cheia %.2f, bem fraca (sobra de ceu?) %.2f, tons' % (i, on.mean(), ((a > 0.02) & (a < 0.12)).mean()), (np.percentile(g[on] / a[on], [10, 50, 90]).round(2) if on.any() else '-'))
    save('sky_clouds.png', G, A)

if __name__ == '__main__':
    for name, make in (('sky_cumulus.png', horizon), ('sky_clouds.png', overhead)):
        if os.path.exists(os.path.join(OUT, name)) and '--force' not in sys.argv: print(name, 'ja existe, nao mexi')
        else: make()
