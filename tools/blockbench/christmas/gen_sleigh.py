# OBSOLETO (08/12): o treno ja foi gerado; nao rode (sobrescreve o sleigh.bbmodel e a textura). Para arrumar o UV use tools/blockbench/box_uv_fix.py.
# Christmas+: treno (rascunho para o Bino refinar no Blockbench). Rodar da raiz do repo:
#   python3 tools/blockbench/christmas/gen_sleigh.py
# Depois de editar:  python3 tools/blockbench/bbmodel_to_java.py tools/blockbench/christmas/sleigh.bbmodel com.bino.binoschristmas.client.sleigh Sleigh christmas/src/main/java/com/bino/binoschristmas/client/sleigh
#   (apague o SleighAnimations.java gerado) e exporte a textura para textures/entity/sleigh.png
# Frente = -Z. Bancos: da frente em z -8..-2 e de tras em z 4..10 (altura do assento 10 px); a vara dos arreios vai ate z -30.
# Se mudar os bancos ou a vara de lugar, ajuste SleighEntity.SEATS e SleighEntity.POLE_TIP.
import json, os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from bbwriter import build

OUT = "tools/blockbench/christmas/"
TEX = "christmas/src/main/resources/assets/binoschristmas/textures/entity/"
RED, RED_D, GOLD, WOOD, WOOD_D, SEAT, CHEST, IRON = (182, 30, 38), (130, 18, 26), (232, 186, 58), (110, 72, 42), (70, 44, 26), (40, 92, 56), (126, 84, 46), (60, 60, 66)

BONES = [("root", None, (0, 0, 0), (0, 0, 0)), ("body", "root", (0, 0, 0), (0, 0, 0)), ("chest", "body", (0, 7, 14), (0, 0, 0))]

def mirror(c):
    b, n, f, t, col = c[:5]
    return (b, n.replace("_l", "_r"), (-t[0], f[1], f[2]), (-f[0], t[1], t[2]), col) + tuple(c[5:])

def trim_paint(p, fz):   # filete dourado na borda de cima das laterais
    img = p["img"]
    for side in ("east", "west", "north", "south"):
        fu, fv, fw, fh = fz[side]
        for i in range(fw): img.putpixel((fu + i, fv), p["shade"](GOLD, 1.0))

def chest_paint(p, fz):
    img = p["img"]
    for side in ("north", "south", "east", "west"):
        fu, fv, fw, fh = fz[side]
        for i in range(fw): img.putpixel((fu + i, fv + 2), p["shade"](IRON, 1.0))   # faixa de ferro da tampa

LEFT = [
    ("body", "runner_l", (6, 0, -18), (8, 1.5, 18), GOLD, {"noise": 0.03}),
    ("body", "curl_a_l", (6, 1.5, -20), (8, 3, -18), GOLD, {"noise": 0.03}),
    ("body", "curl_b_l", (6, 3, -21.5), (8, 8, -20), GOLD, {"noise": 0.03}),
    ("body", "curl_c_l", (6, 8, -21.5), (8, 9.5, -18.5), GOLD, {"noise": 0.03}),
    ("body", "tail_l", (6, 1.5, 18), (8, 3.5, 19.5), GOLD, {"noise": 0.03}),
    ("body", "strut_f_l", (6.5, 1.5, -12), (7.5, 5, -11), IRON),
    ("body", "strut_b_l", (6.5, 1.5, 12), (7.5, 5, 13), IRON),
    ("body", "side_l", (8, 7, -14), (9, 13, 16), RED, {"paint": trim_paint}),
    ("body", "rail_l", (8, 13, -14), (9.5, 14, 16), GOLD, {"noise": 0.02}),
]
CUBES = LEFT + [mirror(c) for c in LEFT] + [
    ("body", "floor", (-9, 5, -14), (9, 7, 16), RED_D),
    ("body", "dash", (-9, 7, -16), (9, 15, -14), RED, {"paint": trim_paint}),
    ("body", "dash_trim", (-9.5, 15, -16.5), (9.5, 16, -13.5), GOLD, {"noise": 0.02}),
    ("body", "seat_f", (-8, 7, -8), (8, 10, -2), SEAT),
    ("body", "back_f", (-8, 10, -3), (8, 17, -1), RED),
    ("body", "seat_b", (-8, 7, 4), (8, 10, 10), SEAT),
    ("body", "back_b", (-8, 10, 9), (8, 19, 11), RED, {"paint": trim_paint}),
    ("body", "pole", (-0.75, 4.5, -30), (0.75, 6, -16), WOOD),
    ("body", "yoke", (-6, 4.5, -30), (6, 6, -28.5), WOOD_D),
    ("body", "bell_l", (5, 2.5, -30.2), (6.5, 4.5, -28.3), GOLD, {"noise": 0.0}),
    ("body", "bell_r", (-6.5, 2.5, -30.2), (-5, 4.5, -28.3), GOLD, {"noise": 0.0}),
    ("chest", "chest", (-5, 7, 11.5), (5, 14, 16), CHEST, {"paint": chest_paint}),
    ("chest", "lock", (-1, 10, 16), (1, 12, 16.5), GOLD, {"noise": 0.0}),
]

model, img, _ = build("sleigh", BONES, CUBES, 256, 128, [], seed=3, noise=0.05, visible_box=(1.4, 1.2, 0))
json.dump(model, open(OUT + "sleigh.bbmodel", "w"))
img.save(OUT + "sleigh.png")
img.save(TEX + "sleigh.png")
print("ok", len(CUBES), "cubos")
