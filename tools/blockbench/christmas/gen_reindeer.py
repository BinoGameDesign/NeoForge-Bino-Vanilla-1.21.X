# OBSOLETO (08/12): a rena agora vem da blocagem do Bino via reindeer_rig_tex.py. NAO rode este script (sobrescreve o modelo e as texturas).
# Christmas+: rena (rascunho do modelo, texturas e animacoes para o Bino refinar no Blockbench).
# Rodar da raiz do repo:  python3 tools/blockbench/christmas/gen_reindeer.py
# Saida: tools/blockbench/christmas/reindeer.bbmodel e as texturas do mod (reindeer_brown/grey/pale, rudolph, rudolph_glow).
# Depois de editar no Blockbench, gere o Java:
#   python3 tools/blockbench/bbmodel_to_java.py tools/blockbench/christmas/reindeer.bbmodel com.bino.binoschristmas.client.reindeer Reindeer christmas/src/main/java/com/bino/binoschristmas/client/reindeer
# Convencao (igual aos ratos): frente = -Z; X+ = parte que aponta para a frente sobe / perna vai para a frente.
# Ossos que o codigo usa (nao renomeie): root, body, neck, head, ear_l, ear_r, antler_l, antler_r, nose, tail, harness,
#   leg_fl, shin_fl, leg_fr, shin_fr, leg_bl, shin_bl, leg_br, shin_br
import json, os, sys, shutil
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from bbwriter import build

OUT = "tools/blockbench/christmas/"
TEX = "christmas/src/main/resources/assets/binoschristmas/textures/entity/reindeer/"

BONES = [
    ("root", None, (0, 0, 0), (0, 0, 0)),
    ("body", "root", (0, 16, 0), (0, 0, 0)),
    ("tail", "body", (0, 20, 9), (25, 0, 0)),
    ("harness", "body", (0, 16, -8), (0, 0, 0)),
    ("neck", "body", (0, 18, -8), (-40, 0, 0)),
    ("head", "neck", (0, 26.5, -8), (40, 0, 0)),
    ("nose", "head", (0, 27.5, -15.5), (0, 0, 0)),
    ("ear_l", "head", (3, 29, -6.5), (0, 0, -30)),
    ("ear_r", "head", (-3, 29, -6.5), (0, 0, 30)),
    ("antler_l", "head", (2, 30, -7), (-22, 0, -18)),
    ("antler_r", "head", (-2, 30, -7), (-22, 0, 18)),
    ("leg_fl", "body", (2.8, 13.5, -6), (0, 0, 0)),
    ("shin_fl", "leg_fl", (2.8, 7, -6), (0, 0, 0)),
    ("leg_fr", "body", (-2.8, 13.5, -6), (0, 0, 0)),
    ("shin_fr", "leg_fr", (-2.8, 7, -6), (0, 0, 0)),
    ("leg_bl", "body", (2.8, 14, 6.5), (0, 0, 0)),
    ("shin_bl", "leg_bl", (2.8, 7.5, 6.5), (0, 0, 0)),
    ("leg_br", "body", (-2.8, 14, 6.5), (0, 0, 0)),
    ("shin_br", "leg_br", (-2.8, 7.5, 6.5), (0, 0, 0)),
]

WHITE, LEG, HOOF, ANTLER, EYE, MUZZLE = (232, 226, 212), (84, 64, 48), (44, 36, 32), (204, 180, 140), (22, 18, 16), (188, 180, 170)
NOSE_N, NOSE_R = (52, 42, 40), (236, 36, 36)
HARN, BELL = (176, 28, 34), (236, 192, 60)

def cubes(fur, nose):
    dark = tuple(int(v * 0.78) for v in fur)
    def eye_paint(p, fz):
        img = p["img"]
        for side in ("east", "west"):
            fu, fv, fw, fh = fz[side]
            img.putpixel((fu + 1 if side == "east" else fu + fw - 2, fv + 1), (*EYE, 255))
            img.putpixel((fu + 1 if side == "east" else fu + fw - 2, fv), (*WHITE, 255))
    def back_stripe(p, fz):
        img = p["img"]
        fu, fv, fw, fh = fz["up"]
        for j in range(fh):
            for i in range(fw // 2 - 1, fw // 2 + 2): img.putpixel((fu + i, fv + j), p["shade"](dark, 1.0))
        fu, fv, fw, fh = fz["down"]   # barriga clara
        for j in range(fh):
            for i in range(fw): img.putpixel((fu + i, fv + j), p["shade"](WHITE, 0.85))
        for side in ("east", "west"):   # flanco: faixa clara embaixo
            fu, fv, fw, fh = fz[side]
            for i in range(fw): img.putpixel((fu + i, fv + fh - 1), p["shade"](WHITE, 0.8)); img.putpixel((fu + i, fv + fh - 2), p["shade"](fur, 1.15))
    def hoof_band(p, fz):
        img = p["img"]
        for side in ("north", "south", "east", "west"):
            fu, fv, fw, fh = fz[side]
            for i in range(fw): img.putpixel((fu + i, fv), p["shade"](WHITE, 0.9))   # meia branca acima do casco
    return [
        ("body", "torso", (-4.5, 11.5, -9), (4.5, 20.5, 9), fur, {"paint": back_stripe}),
        ("body", "hump", (-4, 20.5, -8), (4, 21.5, -1), dark),
        ("body", "mane", (-3.5, 11.5, -11), (3.5, 18.5, -7.5), WHITE),
        ("tail", "tail", (-1.5, 17.5, 9), (1.5, 20.5, 11), WHITE),
        ("harness", "collar", (-5, 12.5, -10), (5, 20, -7.5), HARN, {"noise": 0.02}),
        ("harness", "strap", (-5, 11, -1), (5, 21, 1), HARN, {"noise": 0.02}),
        ("harness", "bell_c", (-0.75, 11, -10.5), (0.75, 12.5, -9), BELL, {"noise": 0.0}),
        ("harness", "bell_l", (2, 11.5, -10.2), (3.5, 13, -8.7), BELL, {"noise": 0.0}),
        ("harness", "bell_r", (-3.5, 11.5, -10.2), (-2, 13, -8.7), BELL, {"noise": 0.0}),
        ("neck", "neck", (-2.5, 17, -10.5), (2.5, 27, -5.5), fur),
        ("head", "head", (-3, 25, -11), (3, 30, -5), fur, {"paint": eye_paint}),
        ("head", "snout", (-2, 25, -15.5), (2, 28.5, -11), MUZZLE),
        ("nose", "nose", (-1, 26.5, -16.5), (1, 28.5, -15.5), nose, {"noise": 0.0}),
        ("ear_l", "ear_l", (3, 28.5, -7), (6.5, 29.5, -6), fur),
        ("ear_r", "ear_r", (-6.5, 28.5, -7), (-3, 29.5, -6), fur),
        ("antler_l", "beam_l", (1.5, 30, -7.5), (2.5, 39, -6.5), ANTLER),
        ("antler_l", "brow_l", (1.5, 30.5, -11), (2.5, 31.5, -7.5), ANTLER),
        ("antler_l", "bez_l", (1.5, 34, -10), (2.5, 35, -7.5), ANTLER),
        ("antler_l", "back_l", (1.5, 36, -6.5), (2.5, 37, -4), ANTLER),
        ("antler_l", "top_l", (1.5, 39, -9.5), (2.5, 40, -6.5), ANTLER),
        ("antler_l", "tip_l", (1.5, 39, -6.5), (2.5, 41.5, -5.5), ANTLER),
        ("antler_r", "beam_r", (-2.5, 30, -7.5), (-1.5, 39, -6.5), ANTLER),
        ("antler_r", "brow_r", (-2.5, 30.5, -11), (-1.5, 31.5, -7.5), ANTLER),
        ("antler_r", "bez_r", (-2.5, 34, -10), (-1.5, 35, -7.5), ANTLER),
        ("antler_r", "back_r", (-2.5, 36, -6.5), (-1.5, 37, -4), ANTLER),
        ("antler_r", "top_r", (-2.5, 39, -9.5), (-1.5, 40, -6.5), ANTLER),
        ("antler_r", "tip_r", (-2.5, 39, -6.5), (-1.5, 41.5, -5.5), ANTLER),
        ("leg_fl", "upper_fl", (1.3, 7, -7.5), (4.3, 14, -4.5), fur),
        ("shin_fl", "lower_fl", (1.55, 1, -7.25), (4.05, 7, -4.75), LEG, {"paint": hoof_band}),
        ("shin_fl", "hoof_fl", (1.3, 0, -7.6), (4.3, 1, -4.6), HOOF),
        ("leg_fr", "upper_fr", (-4.3, 7, -7.5), (-1.3, 14, -4.5), fur),
        ("shin_fr", "lower_fr", (-4.05, 1, -7.25), (-1.55, 7, -4.75), LEG, {"paint": hoof_band}),
        ("shin_fr", "hoof_fr", (-4.3, 0, -7.6), (-1.3, 1, -4.6), HOOF),
        ("leg_bl", "upper_bl", (1, 7.5, 4.5), (4.6, 15, 8.5), fur),
        ("shin_bl", "lower_bl", (1.55, 1, 5.25), (4.05, 7.5, 7.75), LEG, {"paint": hoof_band}),
        ("shin_bl", "hoof_bl", (1.3, 0, 4.9), (4.3, 1, 8.1), HOOF),
        ("leg_br", "upper_br", (-4.6, 7.5, 4.5), (-1, 15, 8.5), fur),
        ("shin_br", "lower_br", (-4.05, 1, 5.25), (-1.55, 7.5, 7.75), LEG, {"paint": hoof_band}),
        ("shin_br", "hoof_br", (-4.3, 0, 4.9), (-1.3, 1, 8.1), HOOF),
    ]

Z = (0, 0, 0)
def r(x, y=0, z=0): return (x, y, z)
def legs4(fl, fr, bl, br):   # trilhas das 4 pernas
    return {"leg_fl": {"rotation": fl}, "leg_fr": {"rotation": fr}, "leg_bl": {"rotation": bl}, "leg_br": {"rotation": br}}
def merge(*ds):
    out = {}
    for d in ds:
        for k, v in d.items(): out.setdefault(k, {}).update(v)
    return out

ANIMS = [
    ("walk", 1.0, "loop", merge(
        legs4([(0, r(22)), (0.5, r(-22)), (1.0, r(22))], [(0, r(-22)), (0.5, r(22)), (1.0, r(-22))],
              [(0, r(-20)), (0.5, r(20)), (1.0, r(-20))], [(0, r(20)), (0.5, r(-20)), (1.0, r(20))]),
        {"shin_fl": {"rotation": [(0, Z), (0.5, Z), (0.7, r(-45)), (0.9, r(-10)), (1.0, Z)]},
         "shin_fr": {"rotation": [(0, Z), (0.2, r(-45)), (0.4, r(-10)), (0.5, Z), (1.0, Z)]},
         "shin_bl": {"rotation": [(0, Z), (0.2, r(40)), (0.4, r(10)), (0.5, Z), (1.0, Z)]},
         "shin_br": {"rotation": [(0, Z), (0.5, Z), (0.7, r(40)), (0.9, r(10)), (1.0, Z)]},
         "neck": {"rotation": [(0, Z), (0.25, r(-4)), (0.5, Z), (0.75, r(-4)), (1.0, Z)]},
         "head": {"rotation": [(0, Z), (0.25, r(3)), (0.5, Z), (0.75, r(3)), (1.0, Z)]},
         "body": {"position": [(0, Z), (0.25, (0, 0.4, 0)), (0.5, Z), (0.75, (0, 0.4, 0)), (1.0, Z)]},
         "tail": {"rotation": [(0, Z), (0.5, r(-8)), (1.0, Z)]}})),
    ("run", 0.55, "loop", merge(
        legs4([(0, r(45)), (0.275, r(-40)), (0.55, r(45))], [(0, r(35)), (0.3, r(-45)), (0.55, r(35))],
              [(0, r(-40)), (0.275, r(40)), (0.55, r(-40))], [(0, r(-35)), (0.3, r(45)), (0.55, r(-35))]),
        {"shin_fl": {"rotation": [(0, Z), (0.275, Z), (0.35, r(-70)), (0.48, r(-15)), (0.55, Z)]},
         "shin_fr": {"rotation": [(0, Z), (0.3, Z), (0.38, r(-70)), (0.5, r(-15)), (0.55, Z)]},
         "shin_bl": {"rotation": [(0, Z), (0.05, r(50)), (0.18, r(10)), (0.275, Z), (0.55, Z)]},
         "shin_br": {"rotation": [(0, Z), (0.08, r(50)), (0.2, r(10)), (0.3, Z), (0.55, Z)]},
         "body": {"rotation": [(0, r(-4)), (0.275, r(4)), (0.55, r(-4))],
                  "position": [(0, Z), (0.14, (0, 1.2, 0)), (0.275, Z), (0.41, (0, 1.2, 0)), (0.55, Z)]},
         "neck": {"rotation": [(0, r(-14)), (0.275, r(-5)), (0.55, r(-14))]},
         "head": {"rotation": [(0, r(9)), (0.275, r(2)), (0.55, r(9))]},
         "ear_l": {"rotation": [(0, r(0, 0, -15)), (0.55, r(0, 0, -15))]},
         "ear_r": {"rotation": [(0, r(0, 0, 15)), (0.55, r(0, 0, 15))]},
         "tail": {"rotation": [(0, r(-30)), (0.55, r(-30))]}})),
    ("swim", 1.2, "loop", merge(
        legs4([(0, r(30)), (0.6, r(-30)), (1.2, r(30))], [(0, r(-30)), (0.6, r(30)), (1.2, r(-30))],
              [(0, r(-25)), (0.6, r(25)), (1.2, r(-25))], [(0, r(25)), (0.6, r(-25)), (1.2, r(25))]),
        {"shin_fl": {"rotation": [(0, Z), (0.7, r(-50)), (1.1, Z), (1.2, Z)]},
         "shin_fr": {"rotation": [(0, r(-30)), (0.1, Z), (0.6, Z), (1.2, r(-30))]},
         "neck": {"rotation": [(0, r(22)), (0.6, r(18)), (1.2, r(22))]},
         "head": {"rotation": [(0, r(-22)), (0.6, r(-18)), (1.2, r(-22))]},
         "tail": {"rotation": [(0, r(-20)), (1.2, r(-20))]}})),
    ("idle", 8.0, "loop", {
        "ear_l": {"rotation": [(0, Z), (2.0, Z), (2.1, r(0, 0, 22)), (2.25, Z), (5.5, Z), (5.6, r(0, 0, 15)), (5.75, Z), (8.0, Z)]},
        "ear_r": {"rotation": [(0, Z), (3.5, Z), (3.6, r(0, 0, -20)), (3.75, Z), (7.0, Z), (7.1, r(0, 0, -12)), (7.25, Z), (8.0, Z)]},
        "tail": {"rotation": [(0, Z), (1.0, Z), (1.1, r(-25)), (1.3, Z), (6.0, Z), (6.1, r(-20)), (6.3, Z), (8.0, Z)]},
        "head": {"rotation": [(0, Z), (4.0, Z), (4.15, r(0, 6, 0)), (4.3, r(0, -6, 0)), (4.45, Z), (8.0, Z)]},
        "body": {"position": [(0, Z), (2.0, (0, 0.15, 0)), (4.0, Z), (6.0, (0, 0.15, 0)), (8.0, Z)]}}),
    ("head_down", 0.5, "once", {
        "neck": {"rotation": [(0, Z), (0.5, r(-95))]}, "head": {"rotation": [(0, Z), (0.5, r(55))]}}),
    ("head_up", 0.5, "once", {
        "neck": {"rotation": [(0, r(-95)), (0.5, Z)]}, "head": {"rotation": [(0, r(55)), (0.5, Z)]}}),
    ("chew", 0.6, "loop", {
        "head": {"rotation": [(0, Z), (0.15, r(5)), (0.3, Z), (0.45, r(5)), (0.6, Z)]},
        "ear_l": {"rotation": [(0, Z), (0.3, r(0, 0, -8)), (0.6, Z)]}}),
    ("paw", 1.0, "loop", {
        "leg_fl": {"rotation": [(0, Z), (0.25, r(40)), (0.45, r(-25)), (0.6, Z), (1.0, Z)]},
        "shin_fl": {"rotation": [(0, Z), (0.25, r(-60)), (0.45, r(-10)), (0.6, Z), (1.0, Z)]},
        "head": {"rotation": [(0, Z), (0.45, r(-6)), (0.6, Z), (1.0, Z)]}}),
    ("lie_down", 1.2, "once", merge(
        legs4([(0, Z), (0.6, r(40)), (1.2, r(80))], [(0, Z), (0.7, r(40)), (1.2, r(80))],
              [(0, Z), (0.6, r(35)), (1.2, r(75))], [(0, Z), (0.6, r(35)), (1.2, r(75))]),
        {"shin_fl": {"rotation": [(0, Z), (0.6, r(-80)), (1.2, r(-165))]},
         "shin_fr": {"rotation": [(0, Z), (0.7, r(-80)), (1.2, r(-165))]},
         "shin_bl": {"rotation": [(0, Z), (0.6, r(-70)), (1.2, r(-150))]},
         "shin_br": {"rotation": [(0, Z), (0.6, r(-70)), (1.2, r(-150))]},
         "root": {"position": [(0, Z), (0.6, (0, -3, 0)), (1.2, (0, -7.5, 0))]},
         "neck": {"rotation": [(0, Z), (1.2, r(15))]}, "head": {"rotation": [(0, Z), (1.2, r(-8))]}})),
    ("breathe", 3.0, "loop", {
        "body": {"position": [(0, Z), (1.5, (0, 0.3, 0)), (3.0, Z)]},
        "head": {"rotation": [(0, Z), (1.5, r(2)), (3.0, Z)]}}),
    ("stand_up", 0.9, "once", merge(
        legs4([(0, r(80)), (0.5, r(30)), (0.9, Z)], [(0, r(80)), (0.6, r(30)), (0.9, Z)],
              [(0, r(75)), (0.35, r(20)), (0.9, Z)], [(0, r(75)), (0.35, r(20)), (0.9, Z)]),
        {"shin_fl": {"rotation": [(0, r(-165)), (0.5, r(-60)), (0.9, Z)]},
         "shin_fr": {"rotation": [(0, r(-165)), (0.6, r(-60)), (0.9, Z)]},
         "shin_bl": {"rotation": [(0, r(-150)), (0.35, r(-40)), (0.9, Z)]},
         "shin_br": {"rotation": [(0, r(-150)), (0.35, r(-40)), (0.9, Z)]},
         "root": {"position": [(0, (0, -7.5, 0)), (0.45, (0, -3, 0)), (0.9, Z)]},
         "body": {"rotation": [(0, Z), (0.35, r(-8)), (0.6, r(4)), (0.9, Z)]},
         "neck": {"rotation": [(0, r(15)), (0.9, Z)]}, "head": {"rotation": [(0, r(-8)), (0.9, Z)]}})),
    ("alert_in", 0.3, "once", {
        "neck": {"rotation": [(0, Z), (0.3, r(16))]}, "head": {"rotation": [(0, Z), (0.3, r(-12))]},
        "ear_l": {"rotation": [(0, Z), (0.3, r(-10, 0, 38))]}, "ear_r": {"rotation": [(0, Z), (0.3, r(-10, 0, -38))]},
        "tail": {"rotation": [(0, Z), (0.3, r(-35))]}}),
    ("alert_look", 3.0, "loop", {
        "head": {"rotation": [(0, Z), (0.8, r(0, 16, 0)), (1.6, r(0, -12, 0)), (2.4, r(0, 5, 0)), (3.0, Z)]},
        "ear_l": {"rotation": [(0, Z), (0.8, r(0, 10, 0)), (1.6, Z), (3.0, Z)]}}),
    ("alert_out", 0.4, "once", {
        "neck": {"rotation": [(0, r(16)), (0.4, Z)]}, "head": {"rotation": [(0, r(-12)), (0.4, Z)]},
        "ear_l": {"rotation": [(0, r(-10, 0, 38)), (0.4, Z)]}, "ear_r": {"rotation": [(0, r(-10, 0, -38)), (0.4, Z)]},
        "tail": {"rotation": [(0, r(-35)), (0.4, Z)]}}),
    ("shake", 1.0, "once", {
        "body": {"rotation": [(0, Z), (0.1, r(0, 0, 14)), (0.2, r(0, 0, -14)), (0.3, r(0, 0, 14)), (0.4, r(0, 0, -14)),
                              (0.5, r(0, 0, 11)), (0.6, r(0, 0, -11)), (0.7, r(0, 0, 7)), (0.8, r(0, 0, -5)), (0.9, r(0, 0, 2)), (1.0, Z)]},
        "neck": {"rotation": [(0, Z), (0.1, r(0, -18, 0)), (0.2, r(0, 18, 0)), (0.3, r(0, -18, 0)), (0.4, r(0, 18, 0)),
                              (0.5, r(0, -12, 0)), (0.6, r(0, 12, 0)), (0.8, Z), (1.0, Z)]},
        "ear_l": {"rotation": [(0, Z), (0.2, r(0, 0, 30)), (0.4, r(0, 0, -10)), (0.6, r(0, 0, 25)), (1.0, Z)]},
        "ear_r": {"rotation": [(0, Z), (0.2, r(0, 0, -30)), (0.4, r(0, 0, 10)), (0.6, r(0, 0, -25)), (1.0, Z)]}}),
    ("nuzzle", 2.0, "once", {
        "neck": {"rotation": [(0, Z), (0.5, r(-40)), (1.5, r(-40)), (2.0, Z)]},
        "head": {"rotation": [(0, Z), (0.5, r(20, 15, 0)), (1.0, r(20, -10, 0)), (1.5, r(20, 15, 0)), (2.0, Z)]},
        "ear_l": {"rotation": [(0, Z), (1.0, r(0, 0, -12)), (2.0, Z)]}}),
    ("spar", 2.0, "once", {
        "neck": {"rotation": [(0, Z), (0.4, r(-55)), (0.7, r(-45)), (1.0, r(-60)), (1.3, r(-45)), (1.6, r(-55)), (2.0, Z)]},
        "head": {"rotation": [(0, Z), (0.4, r(35)), (0.7, r(25, 10, 0)), (1.0, r(38)), (1.3, r(25, -10, 0)), (1.6, r(35)), (2.0, Z)]},
        "body": {"position": [(0, Z), (0.7, (0, 0, -1)), (1.0, (0, 0, 0.5)), (1.3, (0, 0, -1)), (2.0, Z)]},
        "leg_bl": {"rotation": [(0, Z), (0.4, r(-15)), (1.6, r(-15)), (2.0, Z)]},
        "leg_br": {"rotation": [(0, Z), (0.4, r(-15)), (1.6, r(-15)), (2.0, Z)]}}),
    ("discovery", 3.0, "once", {
        "body": {"rotation": [(0, Z), (0.6, r(28)), (1.0, r(30)), (1.4, Z), (3.0, Z)]},
        "root": {"position": [(0, Z), (0.6, (0, 2, 0)), (1.4, Z), (3.0, Z)]},
        "leg_fl": {"rotation": [(0, Z), (0.6, r(55)), (0.8, r(20)), (1.0, r(50)), (1.4, Z), (3.0, Z)]},
        "leg_fr": {"rotation": [(0, Z), (0.6, r(40)), (0.8, r(60)), (1.0, r(25)), (1.4, Z), (3.0, Z)]},
        "shin_fl": {"rotation": [(0, Z), (0.6, r(-70)), (1.0, r(-60)), (1.4, Z), (3.0, Z)]},
        "shin_fr": {"rotation": [(0, Z), (0.6, r(-60)), (1.0, r(-70)), (1.4, Z), (3.0, Z)]},
        "leg_bl": {"rotation": [(0, Z), (0.6, r(-28)), (1.4, Z), (3.0, Z)]},
        "leg_br": {"rotation": [(0, Z), (0.6, r(-28)), (1.4, Z), (3.0, Z)]},
        "neck": {"rotation": [(0, Z), (0.6, r(18)), (1.4, r(5)), (3.0, Z)]},
        "head": {"rotation": [(0, Z), (0.6, r(-25)), (1.4, Z), (1.8, r(20)), (2.1, Z), (2.4, r(20)), (2.7, Z), (3.0, Z)]},
        "ear_l": {"rotation": [(0, Z), (0.6, r(0, 0, 35)), (2.6, r(0, 0, 35)), (3.0, Z)]},
        "ear_r": {"rotation": [(0, Z), (0.6, r(0, 0, -35)), (2.6, r(0, 0, -35)), (3.0, Z)]},
        "tail": {"rotation": [(0, Z), (0.6, r(-40)), (2.6, r(-30)), (3.0, Z)]}}),
]

def make(fur, nose, path, save_model=False):
    model, img, placed = build("reindeer", BONES, cubes(fur, nose), 128, 64, ANIMS, seed=5, visible_box=(1, 2.6, 0))
    img.save(path)
    if save_model:
        json.dump(model, open(OUT + "reindeer.bbmodel", "w"))
        img.save(OUT + "reindeer.png")
    return img, placed

if __name__ == "__main__":
    os.makedirs(TEX, exist_ok=True)
    make((128, 92, 64), NOSE_N, TEX + "reindeer_brown.png", save_model=True)
    make((104, 90, 80), NOSE_N, TEX + "reindeer_grey.png")
    make((176, 150, 120), NOSE_N, TEX + "reindeer_pale.png")
    img, placed = make((140, 96, 60), NOSE_R, TEX + "rudolph.png")
    # camada que brilha: so o nariz
    from PIL import Image
    glow = Image.new("RGBA", img.size, (0, 0, 0, 0))
    u, v = placed["nose"]
    # nariz tem 2x2x1 px: a area dele na textura e (2*(w+d)) x (d+h) = 6 x 3
    for j in range(3):
        for i in range(6):
            px = img.getpixel((u + i, v + j))
            if px[3]: glow.putpixel((u + i, v + j), (255, 90, 80, 255))
    glow.save(TEX + "rudolph_glow.png")
    print("ok")
