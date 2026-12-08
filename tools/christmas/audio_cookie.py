# Sons do biscoito de gengibre (falas do Bino em tools/christmas/audio_original/biscoito/) -> sounds/cookie/*.ogg
# Rodar da raiz: python3 tools/christmas/audio_cookie.py      (ffmpeg com rubberband e libvorbis)
# Voz de biscoito: +5 semitons com o timbre subindo junto (voz miudinha e boba), limpa e comprimida.
# O Bino nao tinha som de biscoito quebrando: o "crec"/"crunch" e sintetizado (graos de ruido estalando) e somado
# nos passos, pouso, dano e morte.
import os, subprocess, tempfile
import numpy as np, scipy.io.wavfile as w
SRC = "tools/christmas/audio_original/biscoito/"
OUT = "christmas/src/main/resources/assets/binoschristmas/sounds/cookie/"
SR = 44100
T = tempfile.mkdtemp()
rng = np.random.default_rng(7)

def ff(inp, out, af):
    subprocess.run(["ffmpeg", "-v", "error", "-y", "-i", inp, "-af", af, "-ar", str(SR), "-ac", "1", out], check=True)

def load(p):
    _, d = w.read(p); d = d.astype(np.float64)
    return d / 32768 if np.abs(d).max() > 2 else d

def save(p, d): w.write(p, SR, (np.clip(d, -1, 1) * 32767).astype(np.int16))

def trim(name, on_db=26, tail_db=40):
    d = load(SRC + name); sr = 48000
    n = int(sr * 0.01); db = 20 * np.log10(np.array([np.sqrt(np.mean(d[i:i + n] ** 2)) + 1e-9 for i in range(0, len(d) - n, n)])); pk = db.max()
    on = np.where(db > pk - on_db)[0]; tail = np.where(db > pk - tail_db)[0]
    out = T + "/t_" + name; w.write(out, sr, (d[max(0, (on[0] - 3) * n):min(len(d), (tail[-1] + 12) * n)] * 32767).astype(np.int16)); return out

def voice(name, pitch=1.34, extra=""):
    o = T + "/v_" + name
    ff(trim(name), o, f"highpass=f=110,afftdn=nr=12:nf=-50,rubberband=pitch={pitch}:pitchq=quality,equalizer=f=2500:t=q:w=1:g=3{extra}")
    return load(o)

def crunch(dur, grains, decay, lo=900, hi=9000):   # biscoito estalando: graos curtos de ruido
    n = int(SR * dur); out = np.zeros(n)
    for _ in range(grains):
        s = int(abs(rng.normal(0, 0.35)) * decay * SR) % n
        m = int(SR * rng.uniform(0.003, 0.012)); g = rng.standard_normal(m) * np.exp(-np.arange(m) / (m / 3))
        out[s:s + m] += g[:n - s] * rng.uniform(0.3, 1.0)
    X = np.fft.rfft(out); fr = np.fft.rfftfreq(n, 1 / SR); X[(fr < lo) | (fr > hi)] = 0
    return np.fft.irfft(X, n) * np.exp(-np.arange(n) / SR / decay)

def mix(*parts):
    n = max(len(p) + int(SR * d) for _, p, d in parts); out = np.zeros(n)
    for gain, p, d in parts:
        s = int(SR * d); out[s:s + len(p)] += gain * p / (np.abs(p).max() + 1e-9)
    return out

def finish(d, name, lufs, reverb="aecho=0.7:0.4:20:0.1"):
    raw = T + "/m_" + name + ".wav"; save(raw, d / (np.abs(d).max() + 1e-9) * 0.9)
    o = T + "/f_" + name + ".wav"
    ff(raw, o, f"acompressor=threshold=-20dB:ratio=3:attack=3:release=80:makeup=2,{reverb},loudnorm=I={lufs}:TP=-1.5:LRA=7,"
                "afade=t=in:d=0.004,areverse,afade=t=in:d=0.05,areverse")
    subprocess.run(["ffmpeg", "-v", "error", "-y", "-i", o, "-c:a", "libvorbis", "-q:a", "5", "-ac", "1", OUT + name + ".ogg"], check=True)
    print("ok", name, round(len(load(o)) / SR, 2), "s")

os.makedirs(OUT, exist_ok=True)
# passos: o "passo" do Bino agudinho + crec de biscoito (3 variacoes de crec)
v = voice("passo.wav", 1.2)
for i in range(3):
    finish(mix((0.6, v, 0), (1.0, crunch(0.12, 10, 0.03), 0)), f"step{i + 1}", -22, reverb="anull")
finish(mix((1.0, voice("pulo.wav"), 0)), "jump", -16)
finish(mix((0.8, voice("pouso.wav"), 0), (1.0, crunch(0.25, 25, 0.06), 0)), "land", -16)
finish(voice("voz_parado.wav"), "idle", -17)
for n in ("panico", "oh_god", "oh_lord_have_mercy"):
    finish(voice(n + ".wav"), "panic_" + n, -15)
for i in (1, 2):   # dano: crac de biscoito rachando antes do "ai"
    finish(mix((1.0, crunch(0.2, 22, 0.05, 1200, 10000), 0), (1.0, voice(f"levar_dano_0{i}.wav"), 0.04)), f"hurt{i}", -14)
# morte: CRUNCH grande + fala
for n in ("morrer", "bye_bye"):
    finish(mix((1.0, voice(n + ".wav"), 0), (0.9, crunch(0.7, 90, 0.18, 600, 9000), 0.0)), "death_" + n, -14,
           reverb="aecho=0.8:0.5:35|70:0.2|0.1")
for i in (1, 2):
    finish(voice(f"voltar_ao_normal_0{i}.wav", 1.15), f"normal{i}", -16, reverb="aecho=0.8:0.5:40:0.18")
