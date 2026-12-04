# Animacoes do biscoito de gengibre (04/12), colocadas DENTRO do gingerbread.bbmodel do Bino (o modelo dele nao muda).
# Rodar da raiz:  python3 tools/blockbench/christmas/gingerbread_anims.py
# Depois disso o Bino pode mexer nas animacoes no proprio Blockbench (aba Animate) e so rodar o conversor:
#   python3 tools/blockbench/bbmodel_to_java.py tools/blockbench/christmas/gingerbread.bbmodel com.bino.binoschristmas.client Gingerbread christmas/src/main/java/com/bino/binoschristmas/client
# ATENCAO: rodar este script de novo SUBSTITUI as animacoes idle/run/jump/fall pelas daqui.
# Jeito: biscoito bobao e desengoncado, correndo com os bracinhos para cima, pulando e caindo se debatendo.
import json, os, subprocess, sys, uuid
P = os.path.join(os.path.dirname(os.path.abspath(__file__)), "gingerbread.bbmodel")
m = json.load(open(P))
gid = {g["name"]: g["uuid"] for g in m["groups"]}
Z = (0, 0, 0)
def r(x=0, y=0, z=0): return (x, y, z)

# valores somados a pose do modelo (o braco esquerdo ja esta -25 em Z e o direito +25: +100 / -100 levanta os dois)
ANIMS = [
    ("idle", 2.0, "loop", {
        "body": {"rotation": [(0, r(z=2)), (1.0, r(z=-2)), (2.0, r(z=2))]},
        "head": {"rotation": [(0, r(z=-3)), (1.0, r(z=4)), (2.0, r(z=-3))]},
        "arm_l": {"rotation": [(0, r(z=5)), (1.0, r(z=-5)), (2.0, r(z=5))]},
        "arm_r": {"rotation": [(0, r(z=-5)), (1.0, r(z=5)), (2.0, r(z=-5))]},
        "eyebrow_l": {"position": [(0, Z), (1.6, Z), (1.7, (0, 0.6, 0)), (1.85, Z), (2.0, Z)]},
        "eyebrow_r": {"position": [(0, Z), (1.6, Z), (1.7, (0, 0.6, 0)), (1.85, Z), (2.0, Z)]}}),
    # corrida: bracos la em cima balancando fora de ritmo, pernas duras, corpo e cabeca chacoalhando
    ("run", 0.5, "loop", {
        "root": {"position": [(0, Z), (0.125, (0, 1.5, 0)), (0.25, Z), (0.375, (0, 1.5, 0)), (0.5, Z)]},
        "body": {"rotation": [(0, r(8, 0, 9)), (0.25, r(8, 0, -9)), (0.5, r(8, 0, 9))]},
        "head": {"rotation": [(0, r(-6, 0, -14)), (0.15, r(-2, 0, 6)), (0.3, r(-6, 0, 14)), (0.4, r(-2, 0, -4)), (0.5, r(-6, 0, -14))]},
        "arm_l": {"rotation": [(0, r(-15, 0, 95)), (0.12, r(20, 0, 125)), (0.25, r(-10, 0, 105)), (0.37, r(25, 0, 130)), (0.5, r(-15, 0, 95))]},
        "arm_r": {"rotation": [(0, r(20, 0, -120)), (0.1, r(-15, 0, -95)), (0.22, r(15, 0, -130)), (0.38, r(-20, 0, -100)), (0.5, r(20, 0, -120))]},
        "leg_l": {"rotation": [(0, r(-40, 0, -6)), (0.25, r(40, 0, 6)), (0.5, r(-40, 0, -6))]},
        "leg_r": {"rotation": [(0, r(40, 0, -6)), (0.25, r(-40, 0, 6)), (0.5, r(40, 0, -6))]},
        "eyebrow_l": {"position": [(0, (0, 0.8, 0)), (0.25, (0, 0.4, 0)), (0.5, (0, 0.8, 0))]},
        "eyebrow_r": {"position": [(0, (0, 0.4, 0)), (0.25, (0, 0.8, 0)), (0.5, (0, 0.4, 0))]}}),
    # pulo: agacha, estica tudo com os bracos bem para cima e as pernas juntas
    ("jump", 0.45, "once", {
        "root": {"position": [(0, Z), (0.1, (0, -1.5, 0)), (0.25, (0, 1, 0)), (0.45, (0, 0.5, 0))]},
        "body": {"rotation": [(0, Z), (0.1, r(12)), (0.25, r(-8)), (0.45, r(-4))]},
        "head": {"rotation": [(0, Z), (0.1, r(10)), (0.25, r(-15)), (0.45, r(-8))]},
        "arm_l": {"rotation": [(0, r(z=40)), (0.1, r(z=10)), (0.25, r(z=140)), (0.45, r(z=125))]},
        "arm_r": {"rotation": [(0, r(z=-40)), (0.1, r(z=-10)), (0.25, r(z=-140)), (0.45, r(z=-125))]},
        "leg_l": {"rotation": [(0, Z), (0.1, r(z=10)), (0.25, r(25, 0, -12)), (0.45, r(20, 0, -10))]},
        "leg_r": {"rotation": [(0, Z), (0.1, r(z=-10)), (0.25, r(25, 0, 12)), (0.45, r(20, 0, 10))]},
        "eyebrow_l": {"position": [(0, Z), (0.25, (0, 1, 0)), (0.45, (0, 1, 0))]},
        "eyebrow_r": {"position": [(0, Z), (0.25, (0, 1, 0)), (0.45, (0, 1, 0))]}}),
    # caindo: se debate todo, bracos girando la em cima e pernas pedalando
    ("fall", 0.4, "loop", {
        "body": {"rotation": [(0, r(-6, 0, 6)), (0.2, r(-6, 0, -6)), (0.4, r(-6, 0, 6))]},
        "head": {"rotation": [(0, r(-15, 0, 10)), (0.2, r(-15, 0, -10)), (0.4, r(-15, 0, 10))]},
        "arm_l": {"rotation": [(0, r(-30, 0, 110)), (0.1, r(30, 0, 150)), (0.2, r(-30, 0, 120)), (0.3, r(30, 0, 155)), (0.4, r(-30, 0, 110))]},
        "arm_r": {"rotation": [(0, r(30, 0, -150)), (0.1, r(-30, 0, -110)), (0.2, r(30, 0, -155)), (0.3, r(-30, 0, -120)), (0.4, r(30, 0, -150))]},
        "leg_l": {"rotation": [(0, r(-35, 0, -8)), (0.1, r(30, 0, -14)), (0.2, r(-35, 0, -8)), (0.3, r(30, 0, -14)), (0.4, r(-35, 0, -8))]},
        "leg_r": {"rotation": [(0, r(30, 0, 14)), (0.1, r(-35, 0, 8)), (0.2, r(30, 0, 14)), (0.3, r(-35, 0, 8)), (0.4, r(30, 0, 14))]},
        "eyebrow_l": {"position": [(0, (0, 1.2, 0)), (0.2, (0, 0.8, 0)), (0.4, (0, 1.2, 0))]},
        "eyebrow_r": {"position": [(0, (0, 0.8, 0)), (0.2, (0, 1.2, 0)), (0.4, (0, 0.8, 0))]}}),
]

names = {f"animation.gingerbread.{a[0]}" for a in ANIMS}
anims = [a for a in m.get("animations", []) if a["name"] not in names]
for name, length, loop, tracks in ANIMS:
    animators = {}
    for bone, chans in tracks.items():
        kfs = []
        for ch, keys in chans.items():
            for t, v in keys:
                kfs.append({"channel": ch, "data_points": [{"x": v[0], "y": v[1], "z": v[2]}], "uuid": str(uuid.uuid4()),
                            "time": t, "color": -1, "interpolation": "catmullrom" if ch == "rotation" else "linear"})
        animators[gid[bone]] = {"name": bone, "type": "bone", "keyframes": kfs}
    anims.append({"uuid": str(uuid.uuid4()), "name": f"animation.gingerbread.{name}", "loop": loop, "override": False, "length": length,
                  "snapping": 20, "selected": False, "anim_time_update": "", "blend_weight": "", "start_delay": "", "loop_delay": "", "animators": animators})
m["animations"] = anims
json.dump(m, open(P, "w"))
print("ok:", [a["name"] for a in anims])
