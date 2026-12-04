# Christmas+: toca de Natal (rascunho para o Bino). Rodar da raiz:  python3 tools/blockbench/christmas/gen_santa_hat.py
# A cabeca do jogador no Blockbench vai de y 24 a 32 (x e z de -4 a 4): a toca fica em cima dela.
# Depois de editar: python3 tools/blockbench/bbmodel_to_java.py tools/blockbench/christmas/santa_hat.bbmodel com.bino.binoschristmas.hat SantaHat christmas/src/main/java/com/bino/binoschristmas/hat
#   (apague o SantaHatAnimations.java) e exporte a textura para textures/entity/santa_hat.png
import json, os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from bbwriter import build

RED, FUR, POM = (196, 26, 34), (244, 242, 236), (250, 250, 248)
BONES = [("hat", None, (0, 24, 0), (0, 0, 0)), ("tip", "hat", (0, 36, 0.5), (32, 0, 0)), ("tip2", "tip", (0, 39.5, 0.5), (38, 0, 0))]
CUBES = [
    ("hat", "band", (-4.6, 30.5, -4.6), (4.6, 33, 4.6), FUR, {"noise": 0.1}),
    ("hat", "cone", (-3.8, 33, -3.6), (3.8, 36.5, 4.2), RED),
    ("tip", "tip_a", (-2.6, 36.5, -1.8), (2.6, 39.5, 3.0), RED),
    ("tip2", "tip_b", (-1.6, 39.5, -0.8), (1.6, 42, 2.0), RED),
    ("tip2", "pompom", (-2, 42, -1.2), (2, 45.5, 2.4), POM, {"noise": 0.12}),
]
model, img, _ = build("santa_hat", BONES, CUBES, 64, 64, [], seed=9, visible_box=(1, 1, 0))
json.dump(model, open("tools/blockbench/christmas/santa_hat.bbmodel", "w"))
img.save("tools/blockbench/christmas/santa_hat.png")
img.save("christmas/src/main/resources/assets/binoschristmas/textures/entity/santa_hat.png")
print("ok")
