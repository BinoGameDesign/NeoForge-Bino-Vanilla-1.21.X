# Christmas+: atualiza a rena com o .bbmodel editado pelo Bino (modelo, textura e animacoes ja dele).
#   - copia para tools/blockbench/christmas/reindeer.bbmodel (conserta uv_offset vazio -> [0, 0]);
#   - a textura dele vira reindeer_brown.png; as outras pelagens saem dela, recolorindo so as partes de pelo
#     (galhada, cascos, olhos, nariz e arreio ficam iguais);
#   - rudolph.png = marrom com o nariz vermelho; rudolph_glow.png = so o nariz, para brilhar.
# Uso: python3 tools/blockbench/christmas/reindeer_update.py <reindeer.bbmodel do Bino> [femea|macho]
#   femea (padrao): reindeer.bbmodel + reindeer_<pelagem>.png, rudolph.png, rudolph_glow.png
#   macho:          reindeer_male.bbmodel + reindeer_male_<pelagem>.png, rudolph_male.png, rudolph_male_glow.png
# Depois: bbmodel_to_java.py (ver reindeer_rig_tex.py).
import base64, colorsys, io, json, sys
from PIL import Image

SRC = sys.argv[1]
MALE = len(sys.argv) > 2 and sys.argv[2] == "macho"
NAME = "reindeer_male" if MALE else "reindeer"
RUD = "rudolph_male" if MALE else "rudolph"
OUT = "tools/blockbench/christmas/"
TEX = "christmas/src/main/resources/assets/binoschristmas/textures/entity/reindeer/"
d = json.load(open(SRC))
for e in d["elements"]:
    if not e.get("uv_offset"): e["uv_offset"] = [0, 0]
json.dump(d, open(OUT + NAME + ".bbmodel", "w"))

src = d["textures"][0]["source"]
brown = Image.open(io.BytesIO(base64.b64decode(src.split(",")[1]))).convert("RGBA")
W, H = d["resolution"]["width"], d["resolution"]["height"]
if brown.size != (W, H): brown = brown.resize((W, H), Image.NEAREST)

G = {g["uuid"]: g for g in d["groups"]}
E = {e["uuid"]: e for e in d["elements"]}
FUR, NOSE = set(), set()          # pixels de pelo / do nariz
def walk(n, bone):
    for c in n["children"]:
        if isinstance(c, dict): walk(c, G[c["uuid"]]["name"]); continue
        e = E[c]; nm = e["name"]
        if bone == "harness" or bone.startswith("antler") or nm.startswith("hoof"): continue
        target = NOSE if bone == "nose" else FUR
        for f in e["faces"].values():
            u0, v0, u1, v1 = f["uv"]
            for y in range(int(min(v0, v1)), int(max(v0, v1))):
                for x in range(int(min(u0, u1)), int(max(u0, u1))):
                    if 0 <= x < W and 0 <= y < H: target.add((x, y))
for n in d["outliner"]: walk(n, G[n["uuid"]]["name"])
FUR -= NOSE

def recolor(fn, pixels, base=brown):
    im = base.copy(); px = im.load()
    for p in pixels:
        r, g, b, a = px[p]
        if a == 0: continue
        h, l, s = colorsys.rgb_to_hls(r / 255, g / 255, b / 255)
        if l < 0.12: continue                     # olhos e contornos bem escuros ficam
        nr, ng, nb = fn(h, l, s)
        px[p] = (int(nr * 255), int(ng * 255), int(nb * 255), a)
    return im

grey = recolor(lambda h, l, s: colorsys.hls_to_rgb(0.6, min(1, l * 1.05), s * 0.12), FUR)
pale = recolor(lambda h, l, s: colorsys.hls_to_rgb(h, min(0.94, 0.35 + l * 0.75), s * 0.55), FUR)
rud = recolor(lambda h, l, s: colorsys.hls_to_rgb(0.0, min(0.75, 0.25 + l * 0.9), 0.85), NOSE)
glow = Image.new("RGBA", (W, H), (0, 0, 0, 0))
for p in NOSE:
    if brown.getpixel(p)[3]: glow.putpixel(p, (255, 90, 80, 255))
brown.save(TEX + NAME + "_brown.png"); brown.save(OUT + NAME + ".png")
grey.save(TEX + NAME + "_grey.png"); pale.save(TEX + NAME + "_pale.png")
rud.save(TEX + RUD + ".png"); glow.save(TEX + RUD + "_glow.png")
print("ok:", len(FUR), "pixels de pelo,", len(NOSE), "do nariz,", len(d["animations"]), "animacoes")
