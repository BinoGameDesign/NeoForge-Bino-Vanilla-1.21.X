# Sons da rena. Respiracao (ambient1-3), bufada e estalo da pata sao gravacoes reais de caribu, em dominio publico
# (tools/sounds/caribou_nps_notes.txt). Os outros sao sintetizados a partir de medidas de renas de verdade.
# Fonte: Frey et al. 2007, "Nordic rattle", J. Anat. (https://pmc.ncbi.nlm.nih.gov/articles/PMC2100274):
#   ronco de cio do macho 55 Hz, 0,18 s cada, pausa de 0,2 s, series de 3 a 15; femea 75 Hz, 0,28 s; som rouco, quase sem
#   formantes, banda mais forte em 200-500 Hz e -40 dB perto de 8 kHz. O filhote sai certo porque o jogo sobe o tom.
# Rodar da raiz:  python3 tools/christmas/reindeer_audio.py      (precisa de numpy e ffmpeg com libvorbis)
import os, subprocess
import numpy as np
OUT = "christmas/src/main/resources/assets/binoschristmas/sounds/reindeer/"
SR = 44100
rng = np.random.default_rng(23)
sec = lambda s: int(SR * s)

def modes(freqs, amps, decays, dur):   # soma de ressonancias que morrem
    t = np.arange(sec(dur)) / SR
    return sum(a * np.exp(-t / d) * np.sin(2 * np.pi * f * t + rng.uniform(0, 6.28)) for f, a, d in zip(freqs, amps, decays))

def conv(x, h):
    n = len(x) + len(h); return np.fft.irfft(np.fft.rfft(x, n) * np.fft.rfft(h, n), n)[:len(x)]

def band(x, lo, hi):   # passa-banda com bordas suaves
    f = np.fft.rfftfreq(len(x), 1 / SR) + 1e-3
    return np.fft.irfft(np.fft.rfft(x) / np.sqrt((1 + (lo / f) ** 6) * (1 + (f / hi) ** 6)), len(x))

def shape(n, attack, release):
    t = np.linspace(0, 1, n); return np.clip(t / attack, 0, 1) ** 0.7 * np.clip((1 - t) / release, 0, 1) ** 1.3

def grunt(f0, dur, end=0.85, rough=0.09, air=0.5, tract=1.0):
    """um ronco: batidas da glote irregulares (rouco) ressoando na garganta, com sopro no mesmo pulso"""
    n = sec(dur); x = np.zeros(n); gate = np.zeros(n); t = 0.0
    while t < dur:
        i = int(t * SR); a = rng.uniform(0.7, 1)
        x[i] += a; m = min(n - i, sec(0.012)); gate[i:i + m] = np.maximum(gate[i:i + m], a * np.exp(-np.arange(m) / sec(0.004)))
        t += (1 + rng.normal(0, rough)) / (f0 * (1 + (end - 1) * t / dur))
    F = np.array([215, 330, 470, 900, 1500, 2500, 3900]) * tract * rng.uniform(0.95, 1.05, 7)
    voice = conv(x, modes(F, [0.9, 1, 0.8, 0.34, 0.16, 0.08, 0.04], [0.009, 0.008, 0.006, 0.004, 0.003, 0.002, 0.0015], 0.06))
    breath = band(rng.standard_normal(n), 250, 2600) * (0.25 + gate)
    return (voice / np.abs(voice).max() + air * breath / np.abs(breath).max()) * shape(n, 0.18, 0.4)

def series(calls, gap):
    out = []
    for c in calls: out += [c, np.zeros(sec(gap * rng.uniform(0.85, 1.15)))]
    return np.concatenate(out[:-1])

def snort(dur):   # bufada: ar com forca pelo nariz, com as narinas tremendo
    n = sec(dur); t = np.arange(n) / SR
    flap = 0.55 + 0.45 * np.sign(np.sin(2 * np.pi * np.cumsum(rng.uniform(24, 32) * (1 - 0.35 * t / dur)) / SR)) * np.exp(-t * 3)
    x = band(rng.standard_normal(n), 350, 3200) + 0.7 * band(rng.standard_normal(n), 90, 420)
    return x * band(flap, 0.001, 160) * shape(n, 0.06, 0.8)

def clash(hard):   # galhada: varias pontas de osso batendo quase juntas, um baque de corpo e o ranger enquanto torcem
    out = np.zeros(sec(0.75))
    def put(at, s, g): i = sec(at); m = min(len(s), len(out) - i); out[i:i + m] += g * s[:m]
    for k in range(6):
        b = rng.uniform(620, 1150)
        put(0 if k == 0 else rng.uniform(0.003, 0.07), modes(b * np.array([1, 1.83, 2.71, 4.1, 5.9]), [1, 0.8, 0.55, 0.3, 0.15], [0.028, 0.018, 0.012, 0.007, 0.004], 0.18), 1 if k == 0 else rng.uniform(0.3, 0.8))
    t = np.arange(sec(0.3)) / SR
    put(0, np.sin(2 * np.pi * (62 * t + 2.2 * (1 - np.exp(-t * 28)))) * np.exp(-t / 0.07), 2.4 * hard)
    put(0, band(rng.standard_normal(sec(0.05)), 300, 5000) * np.exp(-np.arange(sec(0.05)) / sec(0.009)), 0.5)
    for k in range(9): put(0.14 + 0.05 * k + rng.uniform(0, 0.03), modes(np.array([1, 1.9, 3.1]) * rng.uniform(800, 1700), [1, 0.5, 0.3], [0.008, 0.005, 0.003], 0.05), 0.3 * (1 - k / 10))
    return out

def click():   # estalo do tendao da pata
    return modes([1450, 2600, 4300], [0.6, 1, 0.4], [0.005, 0.0035, 0.002], 0.05)

S = {}
for i, calls in enumerate((2, 3, 1, 4, 2)): S[f"ambient{i + 1}"] = (series([grunt(rng.uniform(68, 80), rng.uniform(0.22, 0.32), air=0.6) for _ in range(calls)], 0.2), 0.5)
for i in range(3): S[f"hurt{i + 1}"] = (grunt(rng.uniform(105, 125), 0.34, end=0.62, rough=0.05, air=0.7, tract=1.15), 0.75)
S["death1"] = (series([grunt(100, 0.35, end=0.7, air=0.7, tract=1.1), grunt(74, 0.95, end=0.5, rough=0.13, air=1.0)], 0.08), 0.75)
for i in range(3): S[f"snort{i + 1}"] = (snort(0.45 + 0.08 * i), 0.6)
for i, calls in enumerate((5, 6, 7)):   # a serie cresce e fica mais aspera
    S[f"rut{i + 1}"] = (series([grunt(rng.uniform(50, 60), 0.18 + 0.012 * k, rough=0.12, air=0.75, tract=0.86) * (0.55 + 0.45 * k / (calls - 1)) for k in range(calls)], 0.17), 0.9)
for i in range(3): S[f"clash{i + 1}"] = (clash(0.9 + 0.2 * i), 0.92)
for i in range(4): S[f"click{i + 1}"] = (click(), 0.6)

def recorded(name):   # trecho real; tira o ronco do vento e some nas pontas para nao cortar seco
    raw = subprocess.run(["ffmpeg", "-v", "error", "-i", f"tools/sounds/caribou_nps_{name}.flac", "-f", "f32le", "-"], capture_output=True, check=True).stdout
    x = band(np.frombuffer(raw, np.float32), 300 if name.startswith("click") else 90, 12000)
    return x * shape(len(x), 0.05, 0.25)

# trocadas so aqui, depois de tudo sorteado, para rut e clash continuarem iguais
REAL = [f"ambient{i}" for i in (1, 2, 3)] + [f"snort{i}" for i in (1, 2, 3)] + [f"click{i}" for i in (1, 2, 3, 4)]
for n in REAL: S[n] = (recorded(n), S[n][1])

def check(name, x):   # confere com as medidas do artigo
    P = np.abs(np.fft.rfft(x)) ** 2; f = np.fft.rfftfreq(len(x), 1 / SR)
    g = lambda a, b: P[(f >= a) & (f < b)].mean()
    assert max(((200, 500), (500, 1000), (1000, 2000), (50, 200)), key=lambda b: g(*b)) == (200, 500), name
    assert 10 * np.log10(g(200, 500) / g(7500, 8500)) > 30, name

os.makedirs(OUT, exist_ok=True)
for name, (x, peak) in S.items():
    x = band(x, 45, 9000)
    x = np.tanh(1.6 * x / np.abs(x).max()); x *= peak / np.abs(x).max()
    m = min(sec(0.004), len(x) // 4); x[:m // 4] *= np.linspace(0, 1, m // 4); x[-m:] *= np.linspace(1, 0, m)
    if name not in REAL and name.startswith(("ambient", "rut")): check(name, x)
    subprocess.run(["ffmpeg", "-v", "error", "-y", "-f", "f32le", "-ar", str(SR), "-ac", "1", "-i", "-", "-map_metadata", "-1", "-c:a", "libvorbis", "-q:a", "5", OUT + name + ".ogg"],
                   input=x.astype(np.float32).tobytes(), check=True)
    print(f"{name}: {len(x) / SR:.2f} s, RMS {20 * np.log10(np.sqrt(np.mean(x ** 2))):.0f} dB")
