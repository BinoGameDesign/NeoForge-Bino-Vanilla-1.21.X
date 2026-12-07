# Christmas+ (04/12): rascunhos das particulas do especial doce no formato do Snowstorm (plugin do Blockbench).
# (07/12) cada efeito tem a sua textura (particle/candy_charge, candy_trail, candy_burst) e o Bino edita os tres: NAO rode de novo.
# O jogo le os arquivos de assets/binoschristmas/snowstorm/ (client/snowstorm/Snowstorm.java). O Bino edita no Snowstorm
# (File > Import) e exporta por cima. Rodar da raiz so para recriar os rascunhos (sobrescreve!):
#   python3 tools/christmas/gen_snowstorm.py
import json, math, os
from PIL import Image, ImageDraw
A = "christmas/src/main/resources/assets/binoschristmas"
os.makedirs(A + "/snowstorm", exist_ok=True)

# textura: 4 desenhos 8x8 lado a lado (32x8), BRANCOS/cinza porque a cor vem da particula
im = Image.new("RGBA", (32, 8), (0, 0, 0, 0))
d = ImageDraw.Draw(im)
d.polygon([(3.5, 0), (7, 3.5), (3.5, 7), (0, 3.5)], fill=(255, 255, 255, 255)); d.point([(2, 3), (3, 2)], fill=(200, 220, 255, 255))   # cristal de acucar
d.ellipse([8, 0, 15, 7], fill=(255, 255, 255, 255)); d.arc([9, 1, 14, 6], 0, 270, fill=(170, 170, 170, 255)); d.point([(11, 3), (12, 4)], fill=(170, 170, 170, 255))  # bala
pts = [(16 + 3.5 + math.cos(math.radians(a)) * (3.6 if k % 2 == 0 else 1.5), 3.5 + math.sin(math.radians(a)) * (3.6 if k % 2 == 0 else 1.5)) for k, a in enumerate(range(-90, 270, 36))]
d.polygon(pts, fill=(255, 255, 255, 255))   # estrela
for k in range(8): d.point([(24 + k, 3), (24 + k, 4), (27, k), (28, k)], fill=(255, 255, 255, 200 if k in (0, 7) else 255))   # brilho
im.save(A + "/textures/particle/candy.png")

def effect(name, comps):
    return {"format_version": "1.10.0", "particle_effect": {
        "description": {"identifier": "binoschristmas:" + name,
                        "basic_render_parameters": {"material": "particles_blend", "texture": "textures/particle/candy"}},
        "components": comps}}

def billboard(size):
    return {"size": [size, size], "facing_camera_mode": "rotate_xyz",
            "uv": {"texture_width": 32, "texture_height": 8, "uv": ["math.floor(v.particle_random_1 * 4) * 8", 0], "uv_size": [8, 8]}}

RED_WHITE_GREEN = ["v.particle_random_2 < 0.45 ? 0.95 : (v.particle_random_2 < 0.85 ? 1 : 0.3)",
                   "v.particle_random_2 < 0.45 ? 0.15 : (v.particle_random_2 < 0.85 ? 1 : 0.8)",
                   "v.particle_random_2 < 0.45 ? 0.2 : (v.particle_random_2 < 0.85 ? 1 : 0.35)",
                   "1 - math.pow(v.particle_age / v.particle_lifetime, 3)"]

files = {
    # carregando: acucar brilhante sendo puxado para a ponta da bengala
    "candy_charge": effect("candy_charge", {
        "minecraft:emitter_rate_steady": {"spawn_rate": 30, "max_particles": 40},
        "minecraft:emitter_lifetime_expression": {"activation_expression": 1, "expiration_expression": 0},
        "minecraft:emitter_shape_sphere": {"radius": 0.4, "surface_only": True, "direction": "inwards"},
        "minecraft:particle_lifetime_expression": {"max_lifetime": 0.45},
        "minecraft:particle_initial_speed": 0.9,
        "minecraft:particle_initial_spin": {"rotation": "math.random(0, 360)", "rotation_rate": 180},
        "minecraft:particle_motion_dynamic": {"linear_drag_coefficient": 1.5},
        "minecraft:particle_appearance_billboard": billboard("0.05 * (1 - v.particle_age / v.particle_lifetime) + 0.015"),
        "minecraft:particle_appearance_tinting": {"color": RED_WHITE_GREEN}}),
    # rastro da bola: docinhos caindo atras dela
    "candy_trail": effect("candy_trail", {
        "minecraft:emitter_rate_steady": {"spawn_rate": 45, "max_particles": 90},
        "minecraft:emitter_lifetime_expression": {"activation_expression": 1, "expiration_expression": 0},
        "minecraft:emitter_shape_sphere": {"radius": 0.18, "direction": "outwards"},
        "minecraft:particle_lifetime_expression": {"max_lifetime": "math.random(0.5, 0.9)"},
        "minecraft:particle_initial_speed": 0.4,
        "minecraft:particle_initial_spin": {"rotation": "math.random(0, 360)", "rotation_rate": "math.random(-200, 200)"},
        "minecraft:particle_motion_dynamic": {"linear_acceleration": [0, -4, 0], "linear_drag_coefficient": 1},
        "minecraft:particle_appearance_billboard": billboard(0.06),
        "minecraft:particle_appearance_tinting": {"color": RED_WHITE_GREEN}}),
    # explosao doce quando a bola cai: chuva de docinhos que quica no chao
    "candy_burst": effect("candy_burst", {
        "minecraft:emitter_rate_instant": {"num_particles": 130},
        "minecraft:emitter_lifetime_once": {"active_time": 0.1},
        "minecraft:emitter_shape_sphere": {"radius": 0.4, "direction": "outwards"},
        "minecraft:particle_lifetime_expression": {"max_lifetime": "math.random(0.7, 1.4)"},
        "minecraft:particle_initial_speed": "math.random(3, 8)",
        "minecraft:particle_initial_spin": {"rotation": "math.random(0, 360)", "rotation_rate": "math.random(-400, 400)"},
        "minecraft:particle_motion_dynamic": {"linear_acceleration": [0, -10, 0], "linear_drag_coefficient": 2.2},
        "minecraft:particle_motion_collision": {"coefficient_of_restitution": 0.35, "collision_drag": 4},
        "minecraft:particle_appearance_billboard": billboard("math.lerp(0.09, 0.03, v.particle_age / v.particle_lifetime)"),
        "minecraft:particle_appearance_tinting": {"color": RED_WHITE_GREEN}}),
}
for n, j in files.items():
    json.dump(j, open(f"{A}/snowstorm/{n}.particle.json", "w"), indent=2)
    print("ok", n)
