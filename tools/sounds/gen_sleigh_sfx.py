# (24/12) Sons do treno do Christmas+, sintetizados (sem copiar nada). Gera .ogg mono em assets/binoschristmas/sounds/sleigh/.
#   slide_snow   (loop) patins deslizando na neve: chiado macio com estalinhos de neve
#   slide_ground (loop) patins arrastando na terra/pedra: raspado mais grave e aspero
#   wind         (loop) vento voando
#   takeoff, land, bump  (uma vez)
# Os loops emendam o fim no comeco (crossfade), sem clique. Rodar da raiz do repo: python3 tools/sounds/gen_sleigh_sfx.py
import numpy as np, os, subprocess, tempfile, wave
from scipy.signal import butter, sosfilt

SR = 44100
OUT = "christmas/src/main/resources/assets/binoschristmas/sounds/sleigh"
rng = np.random.default_rng(24)

def t(sec): return np.arange(int(SR * sec)) / SR
def noise(sec): return rng.standard_normal(int(SR * sec))
def bp(x, lo, hi, order=2): return sosfilt(butter(order, [lo, hi], btype="band", fs=SR, output="sos"), x)
def lp(x, f, order=2): return sosfilt(butter(order, f, btype="low", fs=SR, output="sos"), x)
def hp(x, f, order=2): return sosfilt(butter(order, f, btype="high", fs=SR, output="sos"), x)
def norm(x, peak=0.9): return x / (np.max(np.abs(x)) + 1e-9) * peak
def wobble(sec, rate, depth):   # volume que varia devagar (o patim nao arrasta igual o tempo todo)
    k = t(sec); return 1 + depth * (0.6 * np.sin(2 * np.pi * rate * k) + 0.4 * np.sin(2 * np.pi * rate * 2.37 * k + 1.1))
def grains(sec, rate, lo, hi, dur):   # estalinhos (neve esmagando, pedrinha raspando)
    n = int(SR * sec); y = np.zeros(n); g = int(SR * dur)
    for _ in range(int(sec * rate)):
        i = rng.integers(0, n - g); y[i:i + g] += bp(rng.standard_normal(g), lo, hi) * np.hanning(g) * rng.uniform(0.3, 1)
    return y

def loop(x, fade=0.4):   # emenda: o fim entra no comeco (ao dar a volta, sai do fim do corpo direto no crossfade)
    f = int(SR * fade); w = np.linspace(0, 1, f)
    return np.concatenate([x[-f:] * (1 - w) + x[:f] * w, x[f:-f]])

def save(name, x, peak=0.9, fade_end=True):
    os.makedirs(OUT, exist_ok=True)
    x = norm(x, peak)
    if fade_end:
        f = int(SR * 0.01); x[-f:] *= np.linspace(1, 0, f)
    with tempfile.NamedTemporaryFile(suffix=".wav", delete=False) as fh: tmp = fh.name
    with wave.open(tmp, "wb") as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR); w.writeframes((x * 32767).astype(np.int16).tobytes())
    subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-i", tmp, "-c:a", "libvorbis", "-q:a", "5", f"{OUT}/{name}.ogg"], check=True)
    os.remove(tmp); print("ok", name)

S = 4.0 + 0.4   # loops de 4 s (+ a parte que vira crossfade)
snow = bp(noise(S), 900, 6000) * 0.5 * wobble(S, 0.7, 0.25) + grains(S, 70, 1500, 5000, 0.012) * 1.2 + lp(noise(S), 300) * 0.25
save("slide_snow", loop(snow), 0.8, False)

ground = bp(noise(S), 180, 1600) * 0.8 * wobble(S, 1.1, 0.35) + grains(S, 45, 600, 3000, 0.02) * 1.4 + lp(noise(S), 120) * 0.6
save("slide_ground", loop(ground), 0.85, False)

wind = lp(noise(S), 700, 3) * wobble(S, 0.25, 0.45) + bp(noise(S), 900, 2500) * 0.12 * wobble(S, 0.4, 0.6)
save("wind", loop(wind), 0.75, False)

# decolar: vush subindo + tranco de madeira
n = int(SR * 1.2); k = t(1.2)
sweep = np.zeros(n); x = noise(1.2)
for i, f in enumerate(np.geomspace(250, 1800, 16)):
    a, b = i * n // 16, (i + 1) * n // 16
    sweep[a:b] = bp(x, f * 0.7, f * 1.3)[a:b]
e = np.minimum(k / 0.5, 1) * np.clip((1.2 - k) / 0.7, 0, 1) ** 1.5
creak = np.sin(2 * np.pi * (180 + 40 * k) * k) * np.exp(-k * 9) * (1 + 0.5 * np.sign(np.sin(2 * np.pi * 37 * k)))
save("takeoff", sweep * e + creak * 0.35)

# pousar: baque grave + neve esmagada + rangido
k = t(0.9)
thud = np.sin(2 * np.pi * 70 * k * (1 - 0.3 * k)) * np.exp(-k * 10) + lp(noise(0.9), 250) * np.exp(-k * 14) * 0.8
crunch = bp(noise(0.9), 1200, 5000) * np.exp(-k * 6) * 0.5 + grains(0.9, 120, 1500, 5000, 0.01) * np.exp(-k * 5)
creak = np.sin(2 * np.pi * (140 - 30 * k) * k) * np.exp(-((k - 0.12) / 0.08) ** 2) * 0.3
save("land", thud + crunch + creak)

# degrau: batida de madeira curta
k = t(0.35)
knock = sum(np.sin(2 * np.pi * f * k) * np.exp(-k * d) for f, d in ((210, 28), (520, 40), (980, 60))) + bp(noise(0.35), 300, 2500) * np.exp(-k * 45) * 0.8
save("bump", knock)
