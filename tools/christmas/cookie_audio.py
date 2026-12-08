# Sons do biscoito de gengibre: as falas gravadas pelo Bino (tools/christmas/audio_original/biscoito/*.wav) viram a
# voz do biscoito: todas no MESMO tom (mediana de 520 Hz, aguda e esganicada), um pouco mais rapidas, com timbre
# nasal e pequeno; e ganham camadas de "crec/crunch" de biscoito sintetizadas (passo, pouso, dano, morte).
# Rodar da raiz:  python3 tools/christmas/cookie_audio.py   (ffmpeg com rubberband e libvorbis)
import os, subprocess, tempfile
import numpy as np, scipy.io.wavfile as w
SRC = "tools/christmas/audio_original/biscoito/"
OUT = "christmas/src/main/resources/assets/binoschristmas/sounds/cookie/"
SR = 44100
TARGET_F0 = 520.0
T = tempfile.mkdtemp()

def ff(inp, out, af):
    subprocess.run(["ffmpeg", "-v", "error", "-y", "-i", inp, "-af", af, "-ar", str(SR), "-ac", "1", out], check=True)

def load(p):
    sr, d = w.read(p); d = d.astype(np.float64)
    if np.abs(d).max() > 2: d /= 32768
    return sr, d

def save(p, d, sr=SR): w.write(p, sr, (np.clip(d, -1, 1) * 32767).astype(np.int16))

def median_f0(d, sr):
    n = int(sr * 0.04); hop = n // 2; out = []
    rms = [np.sqrt(np.mean(d[i:i + n] ** 2)) for i in range(0, len(d) - n, hop)]; thr = max(rms) * 0.25
    for k, i in enumerate(range(0, len(d) - n, hop)):
        if rms[k] < thr: continue
        x = d[i:i + n] * np.hanning(n); ac = np.correlate(x, x, 'full')[n - 1:]; ac /= ac[0] + 1e-9
        lo, hi = int(sr / 900), int(sr / 70); lag = lo + np.argmax(ac[lo:hi])
        if ac[lag] > 0.45: out.append(sr / lag)
    return float(np.median(out)) if out else TARGET_F0

def trim(name, on_db=24, tail_db=36):
    sr, d = load(SRC + name)
    n = int(sr * 0.01); db = 20 * np.log10(np.array([np.sqrt(np.mean(d[i:i + n] ** 2)) + 1e-9 for i in range(0, len(d) - n, n)])); pk = db.max()
    on = np.where(db > pk - on_db)[0]; tail = np.where(db > pk - tail_db)[0]
    d = d[max(0, (on[0] - 3) * n):min(len(d), (tail[-1] + 12) * n)]
    out = T + "/t_" + name; save(out, d, sr); return out, d, sr

# voz do biscoito: tom padronizado, mais rapida, nasal, pequena e brilhante
VOICE_FX = ("highpass=f=200,equalizer=f=350:t=q:w=1:g=-4,equalizer=f=1150:t=q:w=1.1:g=6,equalizer=f=4200:t=q:w=1:g=3,"
            "asoftclip=type=tanh:param=1.2,acompressor=threshold=-22dB:ratio=4:attack=3:release=80:makeup=3")
def voice(name, tempo=1.08):
    t, d, sr = trim(name)
    ratio = float(np.clip(TARGET_F0 / median_f0(d, sr), 0.8, 2.2))
    o = T + "/v_" + name
    ff(t, o, f"highpass=f=90,afftdn=nr=12:nf=-50,rubberband=pitch={ratio:.3f}:tempo={tempo}:pitchq=quality:formant=shifted,{VOICE_FX}")
    print(f"  {name}: tom x{ratio:.2f}")
    return load(o)[1]

def env(n, attack, decay):
    t = np.arange(n) / SR; return np.minimum(1, t / max(attack, 1e-4)) * np.exp(-t / decay)

def band_noise(n, lo, hi, rng):
    X = np.fft.rfft(rng.standard_normal(n)); fr = np.fft.rfftfreq(n, 1 / SR); X[(fr < lo) | (fr > hi)] = 0
    return np.fft.irfft(X, n) / 3

def crunch(dur, grains, seed, lo=1500, hi=7000, thud=140.0, size=1.0):
    # crec de biscoito: varios estalinhos secos em sequencia + baque curto
    rng = np.random.default_rng(seed); n = int(SR * dur); out = np.zeros(n)
    for _ in range(grains):
        m = int(SR * rng.uniform(0.004, 0.012)); s = int(rng.uniform(0, max(1, n - m)) ** 1.0)
        g = band_noise(m, lo, hi, rng) * env(m, 0.0005, rng.uniform(0.0015, 0.004)) * rng.uniform(0.4, 1.0)
        out[s:s + m] += g
    m = min(n, int(SR * 0.08)); t = np.arange(m) / SR
    out[:m] += 0.5 * size * np.sin(2 * np.pi * thud * t) * env(m, 0.001, 0.02)
    return out

def mix(*parts):
    n = max(len(p) + int(SR * dl) for _, p, dl in parts); out = np.zeros(n)
    for g, p, dl in parts:
        s = int(SR * dl); out[s:s + len(p)] += g * p
    return out

def finish(d, name, lufs, rev="aecho=0.7:0.35:18:0.1"):
    raw = T + "/m_" + name + ".wav"; save(raw, d / (np.abs(d).max() + 1e-9) * 0.9)
    o = T + "/f_" + name + ".wav"
    ff(raw, o, f"{rev},loudnorm=I={lufs}:TP=-1.5:LRA=7,afade=t=in:d=0.004,areverse,afade=t=in:d=0.05,areverse")
    subprocess.run(["ffmpeg", "-v", "error", "-y", "-i", o, "-c:a", "libvorbis", "-q:a", "5", "-ac", "1", OUT + name + ".ogg"], check=True)
    print("ok", name, round(len(load(o)[1]) / SR, 2), "s")

os.makedirs(OUT, exist_ok=True)
print("vozes:")
# passos: o "passo" do Bino bem curtinho e agudo + crec de biscoito (4 variacoes)
t, d, sr = trim("passo.wav", 20, 30); o = T + "/p.wav"
for i in range(4):
    ff(t, o, f"highpass=f=150,afftdn=nr=12:nf=-50,rubberband=pitch={1.3 + 0.12 * i:.2f}:pitchq=quality")
    finish(mix((0.5, load(o)[1], 0), (1.0, crunch(0.07, 6 + i, 10 + i, thud=160 + 25 * i, size=0.6), 0)), f"step{i + 1}", -22, "anull")
finish(voice("pulo.wav"), "jump", -16)
finish(mix((1.0, voice("pouso.wav"), 0.03), (0.9, crunch(0.12, 12, 20, thud=110, size=1.0), 0)), "land", -16)
finish(voice("voz_parado.wav"), "idle", -17)
finish(voice("panico.wav"), "panic1", -15)
finish(voice("oh_god.wav"), "panic2", -15)
finish(voice("oh_lord_have_mercy.wav"), "fall", -15)
finish(mix((1.0, voice("levar_dano_01.wav"), 0.02), (0.9, crunch(0.09, 10, 30, lo=1200, thud=180), 0)), "hurt1", -14)
finish(mix((1.0, voice("levar_dano_02.wav"), 0.02), (0.9, crunch(0.09, 10, 31, lo=1200, thud=170), 0)), "hurt2", -14)
v = voice("morrer.wav", tempo=1.0)
finish(mix((1.0, v, 0), (1.0, crunch(0.35, 40, 40, lo=900, hi=8000, thud=90, size=1.4), len(v) / SR - 0.15),
           (0.6, crunch(0.6, 30, 41, lo=2500, hi=9000, thud=0.1, size=0.0), len(v) / SR + 0.15)), "death", -14, "aecho=0.75:0.4:25:0.12")
finish(voice("voltar_ao_normal_01.wav"), "revert1", -16, "aecho=0.8:0.5:35:0.18")
finish(voice("voltar_ao_normal_02.wav"), "revert2", -16, "aecho=0.8:0.5:35:0.18")
finish(voice("bye_bye.wav"), "revert3", -16, "aecho=0.8:0.5:35:0.18")
