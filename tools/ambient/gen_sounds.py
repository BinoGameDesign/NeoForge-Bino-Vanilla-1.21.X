"""Cantos do Ambient+: corta as gravacoes de dominio publico do Servico Nacional de Parques dos EUA (NPGallery).

    python3 tools/ambient/gen_sounds.py PASTA_DAS_GRAVACOES

Baixa o que faltar em PASTA, limpa o chiado de fundo, acha os cantos e grava os melhores em .ogg mono.
Precisa de numpy, scipy e ffmpeg. As fontes estao em ambient/src/main/resources/CREDITS_SOUNDS.md (gerado aqui tambem).
"""
import json, os, subprocess, sys
import numpy as np
from scipy.signal import istft, stft, butter, sosfiltfilt

HERE = os.path.dirname(os.path.abspath(__file__))
RES = os.path.join(HERE, "../../ambient/src/main/resources")
OUT = os.path.join(RES, "assets/binosambient/sounds")
SR = 44100

# evento: [(id no NPGallery, especie)], banda em Hz, duracao minima e maxima de um canto, silencio que separa cantos, quantos guardar no minimo
SOURCES = {
    "sparrow":  ([("68dc433c-85a8-42ff-bd6d-2fb7ad9d184f", "Fox Sparrow"), ("00c20a92-7274-40df-8590-9bcd1acd302f", "White-crowned Sparrow")], 1800, 10000, 0.8, 3.5, 0.45, 3),
    "robin":    ([("06ccdbd2-f12d-4a8b-b15c-f5b40e988f4a", "American Robin")], 1500, 8000, 0.8, 4.0, 0.7, 4),
    "chickadee": ([("aa570724-d2df-488c-b639-d3148e6ce511", "Black-capped Chickadee")], 2000, 10000, 0.4, 2.5, 0.35, 4),
    "jay":      ([("c3f816cb-10a2-4616-884a-88bc77c0bf14", "Steller's Jay")], 900, 9000, 0.3, 2.5, 0.4, 4),
    "crow":     ([("1f741a7b-1df4-4263-834b-03fe86e7daeb", "Common Raven"), ("b2d454de-3d55-4133-b823-b3205ef24fa7", "Common Raven")], 350, 6000, 0.25, 2.5, 0.4, 3),
    "gull":     ([("f7e38b7a-7405-48ca-b944-35bb059bd615", "gull, probably Glaucous-winged"), ("6e069527-d3c8-4abf-b522-fc5acd1fa0ee", "Mew Gull")], 700, 7000, 0.3, 3.0, 0.4, 3),
    "owl":      ([("2988cbd6-cf62-43a1-a24e-2692e09dd936", "Great Grey Owl")], 120, 900, 0.8, 6.0, 1.2, 3),
    "crane":    ([("671c5440-7f73-4191-8ea8-f6e3d14f0e34", "Sandhill Crane"), ("33a2ca7f-c9af-4666-8671-1fd9fd20f1e9", "Sandhill Crane")], 500, 6000, 0.4, 3.0, 0.5, 3),
    "thrush":   ([("7ec91ef9-13c5-40d5-b657-3d0d657dec94", "Varied Thrush")], 1800, 8000, 0.6, 3.0, 0.6, 4),
    "eagle":    ([("ebc0a229-e5d5-411a-8865-8f95a85be517", "Golden Eagle")], 900, 7000, 0.3, 3.0, 0.6, 3),
    "woodpecker": ([("ccc42c5e-c65d-441d-ac00-83c4d554234c", "American Three-toed Woodpecker")], 300, 6000, 0.5, 2.5, 0.5, 3),
    "loon":     ([("239e03ff-e52c-4fdd-9982-b835051c3fb7", "Common Loon"), ("f9abb049-9730-4986-a1f1-e70a305edfe9", "Common Loon")], 450, 4000, 1.0, 5.0, 0.8, 2),
    "wolf":     ([("b6b6267d-44c6-48e9-a90b-be3ef8e9d0f6", "Gray Wolf")], 200, 3000, 2.0, 9.0, 1.5, 1),
    "coyote":   ([("9573e823-b1c5-49ee-a2e7-b694b84ec714", "Coyote")], 350, 5000, 1.5, 7.0, 0.8, 3),
}
LOOP = ("crickets", "3e10c3c1-0e3d-4d4a-bbdc-32fa8cded60d", "night insects, Great Basin National Park", 1200, 12000)
QUIET = {"wolf": 0.5, "coyote": 0.5, "loon": 0.6}   # chamados distantes


def load(folder, asset):
    path = os.path.join(folder, asset + ".mp3")
    if not os.path.exists(path):
        subprocess.run(["curl", "-sSfL", "-m", "100", "-o", path, f"https://npgallery.nps.gov/GetAsset/{asset}/Compressed"], check=True)
    raw = subprocess.run(["ffmpeg", "-v", "error", "-i", path, "-ac", "1", "-ar", str(SR), "-f", "f32le", "-"], check=True, capture_output=True).stdout
    return np.frombuffer(raw, np.float32).astype(np.float64)


def clean(x, lo, hi):
    """tira o que esta fora da banda e o chiado constante (o nivel comum de cada frequencia)"""
    x = sosfiltfilt(butter(4, [lo, hi], "bandpass", fs=SR, output="sos"), x)
    f, t, z = stft(x, SR, nperseg=1024)
    mag = np.abs(z)
    noise = np.percentile(mag, 40, axis=1, keepdims=True)
    gain = np.clip(1 - 2.2 * noise / (mag + 1e-12), 0.03, 1)
    k = np.ones(5) / 5
    gain = np.apply_along_axis(lambda g: np.convolve(g, k, "same"), 1, gain)   # sem estalinhos
    return istft(z * gain, SR, nperseg=1024)[1]


def calls(x, low, high, gap):
    """(nota, inicio, fim) de cada canto, do mais limpo para o menos"""
    hop = SR // 100
    env = np.sqrt(np.convolve(x * x, np.ones(hop * 3) / (hop * 3), "same"))[::hop]
    floor, top = np.percentile(env, 30), np.percentile(env, 99.5)
    on = np.flatnonzero(env > max(floor * 3, top * 0.10))
    if not len(on): return []
    out = []
    for g in np.split(on, np.flatnonzero(np.diff(on) > gap * 100) + 1):
        a, b = g[0], g[-1] + 1
        if (b - a) / 100 > high:   # canto comprido: corta na parte mais quieta perto do limite
            end = a + int(high * 100)
            b = end - 40 + int(np.argmin(env[end - 40:end]))
        if (b - a) / 100 >= low:
            loud = np.percentile(env[a:b], 90)
            around = np.r_[env[max(0, a - 30):a], env[b:b + 30]]
            out.append((loud / (np.mean(around) + top * 0.02), a * hop, b * hop))
    return sorted(out, reverse=True)


def save(name, x, level=0.8):
    x = x / (np.max(np.abs(x)) + 1e-9) * level
    os.makedirs(OUT, exist_ok=True)
    subprocess.run(["ffmpeg", "-v", "error", "-y", "-f", "f32le", "-ar", str(SR), "-ac", "1", "-i", "-", "-map_metadata", "-1", "-fflags", "+bitexact",
                    "-c:a", "libvorbis", "-q:a", "4", os.path.join(OUT, name + ".ogg")], input=x.astype(np.float32).tobytes(), check=True)


def fade(x, a=0.02, b=0.12):
    n, m = int(a * SR), int(b * SR)
    x = x.copy()
    x[:n] *= np.linspace(0, 1, n)
    x[-m:] *= np.linspace(1, 0, m)
    return x


def main(folder):
    sounds, credit = {}, ["# Sons do Ambient+ / Ambient+ sounds", "",
        "Gravacoes de dominio publico do Servico Nacional de Parques dos EUA (NPGallery), cortadas e limpas por tools/ambient/gen_sounds.py.",
        "Public domain recordings from the U.S. National Park Service (NPGallery), trimmed and cleaned.", ""]
    for name, (sources, lo, hi, low, high, gap, keep) in SOURCES.items():
        files = []
        for asset, species in sources:
            x = clean(load(folder, asset), lo, hi)
            found = calls(x, low, high, gap)
            for score, a, b in [c for i, c in enumerate(found[:10]) if i < keep or c[0] >= 10]:   # quanto mais cantos limpos, menos repete
                pad = int(0.05 * SR)
                files.append(f"{name}{len(files) + 1}")
                save(files[-1], fade(x[max(0, a - pad):b + pad * 3]), QUIET.get(name, 0.8))
                print(f"{files[-1]:14s} {(b - a) / SR:5.2f}s  nota {score:6.1f}")
            if not found: print(name, species, "SEM CANTO")
            credit.append(f"- {name}: {species}, https://npgallery.nps.gov/AssetDetail/{asset}")
        far = 110 if name in ("crane", "eagle") else 52 if name in ("gull", "crow", "owl", "loon", "wolf", "coyote") else 30   # os dois primeiros voam alto
        sounds[name] = {"subtitle": f"subtitles.binosambient.{name}", "sounds": [{"name": f"binosambient:{f}", "attenuation_distance": far} for f in files]}
    name, asset, species, lo, hi = LOOP   # laco: o fim se mistura com o comeco
    x = sosfiltfilt(butter(4, [lo, hi], "bandpass", fs=SR, output="sos"), load(folder, asset))
    n, m = 28 * SR, 2 * SR
    start = min(range(SR, len(x) - n - m, SR), key=lambda s: np.max(np.abs(x[s:s + n + m])))   # o trecho sem batidas
    x = x[start:start + n + m]
    k = np.sqrt(np.linspace(0, 1, m))
    x = np.r_[x[:m] * k + x[n:] * k[::-1], x[m:n]]
    save(name, x, 0.5)
    sounds[name] = {"subtitle": f"subtitles.binosambient.{name}", "sounds": [{"name": f"binosambient:{name}", "stream": True}]}
    credit.append(f"- {name}: {species}, https://npgallery.nps.gov/AssetDetail/{asset}")
    json.dump(sounds, open(os.path.join(RES, "assets/binosambient/sounds.json"), "w"), indent=2)
    open(os.path.join(RES, "CREDITS_SOUNDS.md"), "w").write("\n".join(credit) + "\n")


main(sys.argv[1])
