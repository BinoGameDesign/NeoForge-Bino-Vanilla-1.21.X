# Christmas+: animacoes extras da rena (atrelada ao treno), num arquivo separado para nao mexer no reindeer.bbmodel
# que o Bino esta editando. Mesmos ossos e pivos da rena. Rodar da raiz do repo:
#   python3 tools/blockbench/christmas/gen_reindeer_extra.py
# Saida: tools/blockbench/christmas/reindeer_extra_anims.bbmodel e o Java ReindeerExtraAnimations.java.
# Para passar para o modelo do Bino: no Blockbench, abra este arquivo, copie as animacoes e cole no reindeer.bbmodel.
import json, os, sys, subprocess, shutil, tempfile
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from bbwriter import build
import gen_reindeer as R   # reaproveita ossos e cubos (o gen_reindeer so escreve arquivos quando rodado direto)

Z = (0, 0, 0)
def r(x, y=0, z=0): return (x, y, z)
ANIMS = [
    ("head_toss", 1.0, "once", {
        "neck": {"rotation": [(0, Z), (0.25, r(20)), (0.45, r(-15)), (0.7, r(5)), (1.0, Z)]},
        "head": {"rotation": [(0, Z), (0.3, r(0, 15, 0)), (0.5, r(0, -15, 0)), (0.7, r(0, 8, 0)), (1.0, Z)]},
        "ear_l": {"rotation": [(0, Z), (0.3, r(0, 0, 25)), (0.5, r(0, 0, -15)), (1.0, Z)]},
        "ear_r": {"rotation": [(0, Z), (0.3, r(0, 0, -25)), (0.5, r(0, 0, 15)), (1.0, Z)]}}),
    ("stomp", 0.8, "once", {
        "leg_fl": {"rotation": [(0, Z), (0.2, r(25)), (0.35, r(-5)), (0.5, Z), (0.8, Z)]},
        "shin_fl": {"rotation": [(0, Z), (0.2, r(-50)), (0.35, Z), (0.8, Z)]},
        "body": {"position": [(0, Z), (0.35, (0, -0.3, 0)), (0.5, Z), (0.8, Z)]},
        "head": {"rotation": [(0, Z), (0.35, r(6)), (0.6, Z), (0.8, Z)]}}),
    ("look", 3.0, "once", {
        "neck": {"rotation": [(0, Z), (0.6, r(5, 25, 0)), (1.8, r(5, 25, 0)), (2.4, r(0, -10, 0)), (3.0, Z)]},
        "head": {"rotation": [(0, Z), (0.6, r(-8, 10, 0)), (1.8, r(-8, 10, 0)), (2.4, r(0, -5, 0)), (3.0, Z)]},
        "ear_l": {"rotation": [(0, Z), (0.6, r(0, 0, 20)), (2.4, r(0, 0, 20)), (3.0, Z)]}}),
    ("takeoff", 1.0, "once", {
        "root": {"position": [(0, Z), (0.25, (0, -2, 0)), (0.5, (0, 1.5, 0)), (1.0, Z)]},
        "body": {"rotation": [(0, Z), (0.25, r(-6)), (0.5, r(15)), (1.0, r(4))]},
        "leg_bl": {"rotation": [(0, Z), (0.25, r(25)), (0.55, r(-45)), (1.0, r(-40))]},
        "leg_br": {"rotation": [(0, Z), (0.25, r(25)), (0.55, r(-45)), (1.0, r(-40))]},
        "shin_bl": {"rotation": [(0, Z), (0.25, r(-40)), (0.55, r(10)), (1.0, r(35))]},
        "shin_br": {"rotation": [(0, Z), (0.25, r(-40)), (0.55, r(10)), (1.0, r(35))]},
        "leg_fl": {"rotation": [(0, Z), (0.25, r(-10)), (0.55, r(60)), (1.0, r(50))]},
        "leg_fr": {"rotation": [(0, Z), (0.25, r(-10)), (0.55, r(55)), (1.0, r(50))]},
        "shin_fl": {"rotation": [(0, Z), (0.55, r(-90)), (1.0, r(-80))]},
        "shin_fr": {"rotation": [(0, Z), (0.55, r(-90)), (1.0, r(-80))]},
        "neck": {"rotation": [(0, Z), (0.25, r(-10)), (0.55, r(15)), (1.0, r(-10))]},
        "head": {"rotation": [(0, Z), (0.55, r(-12)), (1.0, r(8))]},
        "tail": {"rotation": [(0, Z), (0.55, r(-40)), (1.0, r(-30))]}}),
    ("fly", 0.7, "loop", {
        "leg_fl": {"rotation": [(0, r(50)), (0.35, r(-10)), (0.7, r(50))]},
        "leg_fr": {"rotation": [(0, r(40)), (0.35, r(-15)), (0.7, r(40))]},
        "shin_fl": {"rotation": [(0, r(-80)), (0.35, r(-20)), (0.7, r(-80))]},
        "shin_fr": {"rotation": [(0, r(-70)), (0.35, r(-25)), (0.7, r(-70))]},
        "leg_bl": {"rotation": [(0, r(-50)), (0.35, r(10)), (0.7, r(-50))]},
        "leg_br": {"rotation": [(0, r(-40)), (0.35, r(15)), (0.7, r(-40))]},
        "shin_bl": {"rotation": [(0, r(40)), (0.35, r(5)), (0.7, r(40))]},
        "shin_br": {"rotation": [(0, r(35)), (0.35, r(8)), (0.7, r(35))]},
        "body": {"position": [(0, Z), (0.35, (0, 0.6, 0)), (0.7, Z)], "rotation": [(0, r(4)), (0.35, r(-2)), (0.7, r(4))]},
        "neck": {"rotation": [(0, r(-10)), (0.35, r(-4)), (0.7, r(-10))]},
        "head": {"rotation": [(0, r(8)), (0.35, r(3)), (0.7, r(8))]},
        "ear_l": {"rotation": [(0, r(0, 0, -20)), (0.7, r(0, 0, -20))]},
        "ear_r": {"rotation": [(0, r(0, 0, 20)), (0.7, r(0, 0, 20))]},
        "tail": {"rotation": [(0, r(-30)), (0.35, r(-20)), (0.7, r(-30))]}}),
    # (04/12) treno parado no ar: pernas remando devagar e o corpo boiando (antes elas "corriam" no lugar)
    ("hover", 2.0, "loop", {
        "leg_fl": {"rotation": [(0, r(25)), (1.0, r(5)), (2.0, r(25))]},
        "leg_fr": {"rotation": [(0, r(5)), (1.0, r(25)), (2.0, r(5))]},
        "shin_fl": {"rotation": [(0, r(-45)), (1.0, r(-15)), (2.0, r(-45))]},
        "shin_fr": {"rotation": [(0, r(-15)), (1.0, r(-45)), (2.0, r(-15))]},
        "leg_bl": {"rotation": [(0, r(-10)), (1.0, r(-25)), (2.0, r(-10))]},
        "leg_br": {"rotation": [(0, r(-25)), (1.0, r(-10)), (2.0, r(-25))]},
        "shin_bl": {"rotation": [(0, r(10)), (1.0, r(25)), (2.0, r(10))]},
        "shin_br": {"rotation": [(0, r(25)), (1.0, r(10)), (2.0, r(25))]},
        "body": {"position": [(0, Z), (1.0, (0, 0.5, 0)), (2.0, Z)], "rotation": [(0, r(1)), (1.0, r(-1)), (2.0, r(1))]},
        "neck": {"rotation": [(0, r(-4)), (1.0, r(0)), (2.0, r(-4))]},
        "head": {"rotation": [(0, r(3)), (0.6, r(0, 6, 0)), (1.4, r(0, -6, 0)), (2.0, r(3))]},
        "ear_l": {"rotation": [(0, r(0, 0, -10)), (1.0, r(0, 0, -18)), (2.0, r(0, 0, -10))]},
        "ear_r": {"rotation": [(0, r(0, 0, 10)), (1.0, r(0, 0, 18)), (2.0, r(0, 0, 10))]},
        "tail": {"rotation": [(0, r(-15)), (1.0, r(-25)), (2.0, r(-15))]}}),
]

if __name__ == "__main__":
    model, img, _ = build("reindeer", R.BONES, R.cubes((128, 92, 64), R.NOSE_N), 128, 64, ANIMS, seed=5)
    out = "tools/blockbench/christmas/reindeer_extra_anims.bbmodel"
    json.dump(model, open(out, "w"))
    tmp = tempfile.mkdtemp()
    subprocess.check_call([sys.executable, "tools/blockbench/bbmodel_to_java.py", out, "com.bino.binoschristmas.client.reindeer", "ReindeerExtra", tmp])
    src = open(os.path.join(tmp, "ReindeerExtraAnimations.java")).read()
    dst = "christmas/src/main/java/com/bino/binoschristmas/client/reindeer/ReindeerExtraAnimations.java"
    open(dst, "w").write(src.replace("a partir de reindeer_extra_anims.bbmodel", "a partir de reindeer_extra_anims.bbmodel (gen_reindeer_extra.py)"))
    shutil.rmtree(tmp)
    print("ok")
