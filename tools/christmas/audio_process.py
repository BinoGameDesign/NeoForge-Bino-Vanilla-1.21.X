# Trata os sons da bengala doce gravados pelo Bino (tools/christmas/audio_original/*.wav) e grava os .ogg do mod.
# Rodar da raiz:  python3 tools/christmas/audio_process.py      (precisa de ffmpeg com rubberband e libvorbis)
# Ideia: limpar a gravacao (corte, ruido, grave de microfone), mudar o tom/timbre para nao parecer boca e somar camadas
# sintetizadas (pancada grave, estalo, brilho) para dar peso e "magia". sweet (voz grossa) e percurso so recebem a limpeza.
import os, subprocess, tempfile
import numpy as np, scipy.io.wavfile as w
SRC = "tools/christmas/audio_original/"
OUT = "christmas/src/main/resources/assets/binoschristmas/sounds/cane/"
SR = 44100
T = tempfile.mkdtemp()

def ff(inp, out, af):
    subprocess.run(["ffmpeg", "-v", "error", "-y", "-i", inp, "-af", af, "-ar", str(SR), "-ac", "1", out], check=True)

def load(p):
    sr, d = w.read(p); d = d.astype(np.float64)
    if np.abs(d).max() > 2: d /= 32768
    return d

def save(p, d): w.write(p, SR, (np.clip(d, -1, 1) * 32767).astype(np.int16))

def trim(name, on_db=18, tail_db=32):
    d = load(SRC + name); sr = 48000
    n = int(sr * 0.01); db = 20 * np.log10(np.array([np.sqrt(np.mean(d[i:i + n] ** 2)) + 1e-9 for i in range(0, len(d) - n, n)])); pk = db.max()
    on = np.where(db > pk - on_db)[0]; tail = np.where(db > pk - tail_db)[0]
    out = T + "/t_" + name; w.write(out, sr, (d[max(0, (on[0] - 2) * n):min(len(d), (tail[-1] + 10) * n)] * 32767).astype(np.int16)); return out

CLEAN = "highpass=f=90,afftdn=nr=12:nf=-50"
def voice(name, extra, on_db=18, tail_db=32):
    o = T + "/v_" + name; ff(trim(name, on_db, tail_db), o, CLEAN + extra); return load(o)

def env(n, attack, decay):
    t = np.arange(n) / SR; return np.minimum(1, t / max(attack, 1e-4)) * np.exp(-t / decay)

def thump(f0, f1, dur, decay):     # pancada grave descendo de f0 para f1
    n = int(SR * dur); t = np.arange(n) / SR; f = f1 + (f0 - f1) * np.exp(-t * 18)
    return np.sin(2 * np.pi * np.cumsum(f) / SR) * env(n, 0.002, decay)

def noise_burst(dur, lo, hi, decay, seed=1):
    n = int(SR * dur); x = np.random.default_rng(seed).standard_normal(n)
    X = np.fft.rfft(x); fr = np.fft.rfftfreq(n, 1 / SR); X[(fr < lo) | (fr > hi)] = 0
    return np.fft.irfft(X, n) / 3 * env(n, 0.001, decay)

def bells(notes, step, dur, decay):  # sininhos (brilho magico)
    n = int(SR * (step * len(notes) + dur)); out = np.zeros(n)
    for i, f in enumerate(notes):
        m = int(SR * dur); t = np.arange(m) / SR
        tone = (np.sin(2 * np.pi * f * t) + 0.4 * np.sin(2 * np.pi * f * 2.01 * t) + 0.15 * np.sin(2 * np.pi * f * 3.02 * t)) * env(m, 0.003, decay)
        s = int(SR * step * i); out[s:s + m] += tone
    return out

def mix(*parts):
    n = max(len(p) for _, p, _ in parts); out = np.zeros(n)
    for gain, p, delay in parts:
        s = int(SR * delay); out[s:s + len(p)] += gain * p[:n - s]
    return out

def finish(d, name, lufs, loop_xfade=0.0, reverb="aecho=0.8:0.5:28|55:0.18|0.1"):
    raw = T + "/m_" + name + ".wav"; save(raw, d / (np.abs(d).max() + 1e-9) * 0.9)
    o = T + "/f_" + name + ".wav"
    ff(raw, o, f"acompressor=threshold=-20dB:ratio=3:attack=3:release=90:makeup=2,{reverb},loudnorm=I={lufs}:TP=-1.5:LRA=7,"
                "afade=t=in:d=0.004,areverse,afade=t=in:d=0.06,areverse")
    d = load(o)
    if loop_xfade:   # loop sem pulo: o fim vai virando o comeco (crossfade de potencia igual)
        x = int(SR * loop_xfade); a = np.sin(np.linspace(0, np.pi / 2, x)); body = d[x:].copy()
        body[-x:] = body[-x:] * np.cos(np.linspace(0, np.pi / 2, x)) + d[:x] * a; d = body
    save(o, d)
    subprocess.run(["ffmpeg", "-v", "error", "-y", "-i", o, "-c:a", "libvorbis", "-q:a", "5", "-ac", "1", OUT + name + ".ogg"], check=True)
    print("ok", name, round(len(d) / SR, 2), "s")

os.makedirs(OUT, exist_ok=True)
# golpe simples: tom mais grave e saturado + pancada + estalo seco
v = voice("hit_simples.wav", ",rubberband=pitch=0.84:pitchq=quality,asoftclip=type=tanh:param=1.5,aexciter=amount=2:drive=5")
finish(mix((1.0, v, 0), (0.7, thump(160, 60, 0.18, 0.05), 0), (0.45, noise_burst(0.05, 1500, 7000, 0.012), 0)), "hit", -13,
       reverb="aecho=0.7:0.4:18:0.12")
# golpe especial (virou biscoito): voz mais aguda e cintilante + "puf" + sininhos subindo
v = voice("hit_especial.wav", ",rubberband=pitch=1.26:pitchq=quality,aphaser=in_gain=0.6:out_gain=0.8:delay=2:decay=0.5:speed=1.2,aexciter=amount=1.5:drive=4")
finish(mix((0.9, v, 0), (0.35, noise_burst(0.25, 300, 3000, 0.07, 2), 0), (0.32, bells([1318.5, 1568, 2093, 2637], 0.05, 0.6, 0.18), 0.04)),
       "hit_special", -14, reverb="aecho=0.8:0.6:40|80:0.25|0.15")
# impacto da bola: mais grave e encorpado + pancada funda + estilhaco
v = voice("impact.wav", ",rubberband=pitch=0.75:pitchq=quality,bass=g=5:f=100,asoftclip=type=tanh:param=1.3")
finish(mix((0.9, v, 0), (0.9, thump(120, 38, 0.45, 0.13), 0), (0.4, noise_burst(0.3, 800, 9000, 0.06, 3), 0),
           (0.18, bells([2093, 2637, 3136], 0.035, 0.5, 0.15), 0.03)), "impact", -12, reverb="aecho=0.8:0.6:45|90:0.25|0.15")
# carregando (loop): voz mais aguda com coro e fase + zumbido magico (acorde com tremolo) por baixo
v = voice("carregando.wav", ",rubberband=pitch=1.33:pitchq=quality,chorus=0.6:0.9:50|60:0.4|0.32:0.25|0.4:2|1.3,aphaser=speed=0.4", 30, 45)
n = len(v); t = np.arange(n) / SR
hum = sum(np.sin(2 * np.pi * f * t) for f in (523.25, 659.25, 783.99)) / 3 * (0.6 + 0.4 * np.sin(2 * np.pi * 5 * t))
finish(mix((1.0, v, 0), (0.22, hum, 0)), "charge", -18, loop_xfade=1.0, reverb="aecho=0.8:0.6:50|100:0.3|0.2")
# percurso (flight): o Bino gostou do primeiro tratamento, so limpeza + loop (como na primeira versao)
v = voice("percurso.wav", "", 30, 45)
finish(v, "flight", -20, loop_xfade=0.8, reverb="anull")
# soltar (arremesso): um pouco mais agudo com flanger + "vush" de ar subindo + estalinho no comeco
v = voice("soltar.wav", ",rubberband=pitch=1.12:pitchq=quality,flanger=delay=2:depth=3:speed=1.5,aexciter=amount=1.5:drive=4", 30, 42)
n = int(SR * 0.45); t = np.arange(n) / SR
sweep = noise_burst(0.45, 600, 9000, 1e9, 5) * np.sin(np.pi * np.clip(t / 0.45, 0, 1)) ** 2
finish(mix((1.0, v, 0), (0.45, sweep, 0), (0.35, noise_burst(0.03, 2000, 8000, 0.008, 6), 0), (0.4, thump(220, 110, 0.12, 0.04), 0)),
       "throw", -15, reverb="aecho=0.7:0.4:22:0.12")
print("pronto (sweet.ogg nao e mexido aqui)")
