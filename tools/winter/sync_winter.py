# Copia o inverno do Christmas+ para o Natural+ (mesmo codigo; no Natural+ ele e o "dono": OWNER = true).
# Rodar da raiz depois de mudar algo no inverno do Christmas+:  python3 tools/winter/sync_winter.py
# Copia: o pacote Java winter/ (trocando o pacote e o id do mod) e as texturas/particulas do inverno.
import os, re, shutil, subprocess, sys
SRC = "christmas/src/main/java/com/bino/binoschristmas/winter"
DST = "natural/src/main/java/com/bino/binosnatural/winter"
if os.path.exists(DST): shutil.rmtree(DST)
for root, _, files in os.walk(SRC):
    for f in files:
        s = open(os.path.join(root, f)).read()
        s = s.replace("com.bino.binoschristmas.winter", "com.bino.binosnatural.winter")
        s = s.replace('MODID = "binoschristmas"', 'MODID = "binosnatural"')
        s = s.replace("static final boolean OWNER = false;   // true na copia do Natural+", "static final boolean OWNER = true;   // Natural+: o inverno daqui sempre funciona")
        out = os.path.join(DST, os.path.relpath(root, SRC))
        os.makedirs(out, exist_ok=True)
        open(os.path.join(out, f), "w").write(s)
A_SRC, A_DST = "christmas/src/main/resources/assets/binoschristmas/", "natural/src/main/resources/assets/binosnatural/"
for d in ("textures/winter",):
    if os.path.exists(A_DST + d): shutil.rmtree(A_DST + d)
    shutil.copytree(A_SRC + d, A_DST + d)
os.makedirs(A_DST + "textures/particle", exist_ok=True)
for f in os.listdir(A_SRC + "textures/particle"):
    if f.startswith("snowflake_"): shutil.copy(A_SRC + "textures/particle/" + f, A_DST + "textures/particle/" + f)
os.makedirs(A_DST + "particles", exist_ok=True)
for f in ("snowflake.json",):
    open(A_DST + "particles/" + f, "w").write(open(A_SRC + "particles/" + f).read().replace("binoschristmas:", "binosnatural:"))
# mixins do inverno (onda de frio): o json com o pacote trocado (o neoforge.mods.toml do Natural+ ja aponta para ele)
src = open("christmas/src/main/resources/binoschristmas.winter.mixins.json").read()
open("natural/src/main/resources/binosnatural.winter.mixins.json", "w").write(src.replace("com.bino.binoschristmas.winter", "com.bino.binosnatural.winter"))
for old in ("particles/breath.json", "textures/particle/breath.png"):
    if os.path.exists(A_DST + old): os.remove(A_DST + old)
# sons e legendas: cria/atualiza so as entradas do inverno
import json
for f in ("sounds.json",):
    src = json.load(open(A_SRC + f)); p = A_DST + f
    d = json.load(open(p)) if os.path.exists(p) else {}
    for k in ("winter.wind", "winter.teeth"):
        e = json.loads(json.dumps(src[k]).replace("binoschristmas", "binosnatural")); d[k] = e
    json.dump(d, open(p, "w"), indent=2)
for f in ("en_us", "pt_br"):
    src = json.load(open(A_SRC + f"lang/{f}.json")); p = A_DST + f"lang/{f}.json"
    d = json.load(open(p)) if os.path.exists(p) else {}
    for k, v in src.items():
        if ".winter." in k: d[k.replace("binoschristmas", "binosnatural")] = v
    os.makedirs(A_DST + "lang", exist_ok=True)
    json.dump(d, open(p, "w"), ensure_ascii=False, indent=2)
print("ok: inverno copiado para o Natural+")
