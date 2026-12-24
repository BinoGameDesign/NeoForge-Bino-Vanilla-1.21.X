# (18/12) Animacoes do treno e do jogador no treno, para o Bino editar no Blockbench.
#   - acrescenta em sleigh.bbmodel (osso "body"): bump, land, takeoff, fly  (so as que ainda nao existem)
#   - cria player_sleigh.bbmodel (boneco do jogador com a skin do Bino), so se o arquivo ainda nao existir
#     board, sit, swap e reins_grab|hold|idle|trot|fly|snap|pull|turn
# Nao apaga nem muda nada que ja esteja la: pode rodar de novo sem perder o que o Bino editou.
# Depois de editar no Blockbench, gerar o Java (ver tools/christmas/LEIA-ME.md, secao Treno).
# Uso: python3 tools/blockbench/christmas/sleigh_anims.py <skin 64x64 .png>
import json, sys, os, uuid, base64

HERE = os.path.dirname(os.path.abspath(__file__))
U = lambda: str(uuid.uuid4())

def anim(owner, name, length, loop, tracks, gid):
    """tracks: {osso: {canal: [(t, (x, y, z)), ...]}} em valores do Blockbench"""
    animators = {}
    for bone, chans in tracks.items():
        kfs = [{"channel": ch, "data_points": [{"x": str(v[0]), "y": str(v[1]), "z": str(v[2])}], "uuid": U(), "time": t,
                "color": -1, "interpolation": "catmullrom"} for ch, keys in chans.items() for t, v in keys]
        animators[gid[bone]] = {"name": bone, "type": "bone", "rotation_global": False, "quaternion_interpolation": False, "keyframes": kfs}
    return {"uuid": U(), "name": f"animation.{owner}.{name}", "loop": loop, "override": False, "length": length, "snapping": 20,
            "selected": False, "anim_time_update": "", "blend_weight": "", "start_delay": "", "loop_delay": "", "animators": animators}

def add_missing(m, owner, new):
    have = {a["name"] for a in m["animations"]}
    added = [a for a in new if a["name"] not in have]
    m["animations"] += added
    return [a["name"].split(".")[-1] for a in added]

# ---------------------------------------------------------------- treno (x positivo = nariz para cima; y em px, para cima)
p = os.path.join(HERE, "sleigh.bbmodel")
m = json.load(open(p))
gid = {g["name"]: g["uuid"] for g in m["groups"]}
S = [
    anim("sleigh", "bump", 0.55, "once", {"body": {
        "rotation": [(0, (0, 0, 0)), (0.1, (6, 0, 0)), (0.25, (-2, 0, 0)), (0.4, (0.8, 0, 0)), (0.55, (0, 0, 0))],
        "position": [(0, (0, 0, 0)), (0.1, (0, 1, 0)), (0.3, (0, -0.4, 0)), (0.55, (0, 0, 0))]}}, gid),
    anim("sleigh", "land", 0.7, "once", {"body": {
        "rotation": [(0, (0, 0, 0)), (0.1, (-5, 0, 0)), (0.3, (2, 0, 0)), (0.5, (-0.5, 0, 0)), (0.7, (0, 0, 0))],
        "position": [(0, (0, 0, 0)), (0.1, (0, -2, 0)), (0.3, (0, 0.6, 0)), (0.5, (0, -0.2, 0)), (0.7, (0, 0, 0))]}}, gid),
    anim("sleigh", "takeoff", 0.9, "once", {"body": {
        "rotation": [(0, (0, 0, 0)), (0.2, (10, 0, 0)), (0.5, (4, 0, 0)), (0.9, (0, 0, 0))],
        "position": [(0, (0, 0, 0)), (0.15, (0, -1, 0)), (0.45, (0, 1, 0)), (0.9, (0, 0, 0))]}}, gid),
    anim("sleigh", "fly", 8, "loop", {"body": {
        "rotation": [(0, (0, 0, 2.5)), (2, (1.5, 0, 0)), (4, (0, 0, -2.5)), (6, (-1.5, 0, 0)), (8, (0, 0, 2.5))],
        "position": [(t, (0, [0, 0.5, 0, -0.5][t % 4], 0)) for t in range(9)]}}, gid),
]
print("treno:", add_missing(m, "sleigh", S) or "nada novo")
json.dump(m, open(p, "w"))

# ---------------------------------------------------------------- jogador
p = os.path.join(HERE, "player_sleigh.bbmodel")
# --troca nome1,nome2: troca so essas animacoes no player_sleigh.bbmodel que ja existe (o resto fica como esta)
redo = sys.argv[sys.argv.index("--troca") + 1].split(",") if "--troca" in sys.argv else []
exists = os.path.exists(p)
if exists and not redo:
    print("jogador: player_sleigh.bbmodel ja existe, nao mexi")
    sys.exit()
skin = None if exists else sys.argv[1]
# ossos com os nomes do PlayerModel do jogo (o Java procura por esses nomes). Coordenadas do Blockbench.
BONES = [("head", (0, 24, 0), (-4, 24, -4), (4, 32, 4), (0, 0)),
         ("body", (0, 24, 0), (-4, 12, -2), (4, 24, 2), (16, 16)),
         ("right_arm", (5, 22, 0), (4, 12, -2), (8, 24, 2), (40, 16)),
         ("left_arm", (-5, 22, 0), (-8, 12, -2), (-4, 24, 2), (32, 48)),
         ("right_leg", (1.9, 12, 0), (-0.1, 0, -2), (3.9, 12, 2), (0, 16)),
         ("left_leg", (-1.9, 12, 0), (-3.9, 0, -2), (0.1, 12, 2), (16, 48))]
def faces(u, v, w, h, d):
    f = {"up": (u + d, v, w, d), "down": (u + d + w, v, w, d), "east": (u, v + d, d, h), "north": (u + d, v + d, w, h),
         "west": (u + d + w, v + d, d, h), "south": (u + 2 * d + w, v + d, w, h)}
    return {k: {"uv": [a, b, a + c, b + e], "texture": 0} for k, (a, b, c, e) in f.items()}
groups, elements, outliner = [], [], []
for name, piv, fr, to, (u, v) in BONES:
    g = {"name": name, "uuid": U(), "export": True, "locked": False, "scope": 0, "selected": False, "visibility": True, "origin": list(piv),
         "rotation": [0, 0, 0], "color": 0, "children": [], "reset": False, "shade": True, "mirror_uv": False, "autouv": 0, "isOpen": True}
    e = {"name": name, "box_uv": True, "render_order": "default", "locked": False, "export": True, "scope": 0, "allow_mirror_modeling": True,
         "from": list(fr), "to": list(to), "autouv": 0, "color": 0, "inflate": 0, "rotation": [0, 0, 0], "origin": list(piv),
         "uv_offset": [u, v], "faces": faces(u, v, *(int(to[i] - fr[i]) for i in range(3))), "type": "cube", "uuid": U()}
    groups.append(g); elements.append(e)
    outliner.append({"uuid": g["uuid"], "isOpen": True, "children": [e["uuid"]]})
# (24/12) osso "root" (o corpo inteiro, girando no quadril): inclinar, virar e o sobe e desce. Pivo a 0,6 bloco do pe.
root = {"name": "root", "uuid": U(), "export": True, "locked": False, "scope": 0, "selected": False, "visibility": True, "origin": [0, 10.24, 0],
        "rotation": [0, 0, 0], "color": 0, "children": [], "reset": False, "shade": True, "mirror_uv": False, "autouv": 0, "isOpen": True}
old = json.load(open(p)) if exists else None
have = {g["name"]: g["uuid"] for g in (old["groups"] if exists else groups)}
if "root" not in have:
    (old["groups"] if exists else groups).append(root)
    have["root"] = root["uuid"]
    if exists: old["outliner"] = [{"uuid": root["uuid"], "isOpen": True, "children": old["outliner"]}]
    else: outliner = [{"uuid": root["uuid"], "isOpen": True, "children": outliner}]
gid = have   # as animacoes usam os ossos do arquivo que ja existe

# Valores do Blockbench (graus). Braco/perna: x positivo = para a frente. Cabeca: x negativo = olha para baixo.
# root: x negativo = inclina para a frente, y positivo = vira para a esquerda, z negativo = tomba para a direita.
def k(*pairs): return {"rotation": [(t, v) for t, v in pairs]}
def both(*pairs):   # os dois bracos iguais, espelhados (os valores sao do direito)
    return {"right_arm": k(*pairs), "left_arm": k(*[(t, (x, -y, -z)) for t, (x, y, z) in pairs])}
SIT_R, SIT_L = (74, -12, 3), (74, 12, -3)
HOLD = (72, 5, 0)
# subida (2,2 s; os lugares por onde o pe passa estao no SleighEntity.boardPath, nos mesmos tempos). Chaves do lado
# ESQUERDO do treno (o jogador comeca virado para a direita, de frente para o treno); do outro lado o jogo espelha.
#   0-0,55 dois passos | 0,8 pe esquerdo no patim, maos na borda | 1,1 em pe no patim | 1,4 perna direita la dentro
#   1,6 em pe na frente do banco, ja virado | 1,85 cai sentado | 2,0 balanca para tras | 2,2 assenta
board = {
    "root": {"rotation": [(0, (-4, -90, 0)), (0.27, (-6, -90, 0)), (0.55, (-4, -86, 0)), (0.8, (-14, -80, 0)), (1.1, (-22, -70, 0)),
                          (1.4, (-16, -35, 4)), (1.6, (-10, -8, 3)), (1.8, (-15, 0, 0)), (1.95, (7, 0, 0)), (2.08, (-2, 0, 0)), (2.2, (0, 0, 0))],
             "position": [(0, (0, 0, 0)), (0.14, (0, 0.6, 0)), (0.27, (0, 0, 0)), (0.41, (0, 0.6, 0)), (0.55, (0, 0, 0)), (0.68, (0, -0.8, 0)),
                          (0.95, (0, 0.4, 0)), (1.1, (0, 0, 0)), (1.85, (0, -0.7, 0)), (2.02, (0, 0.3, 0)), (2.2, (0, 0, 0))]},
    "left_leg": k((0, (0, 0, 0)), (0.14, (28, 0, 0)), (0.27, (0, 0, 0)), (0.41, (-24, 0, 0)), (0.55, (4, 0, 0)), (0.68, (68, 0, 0)), (0.8, (54, 0, 0)),
                  (1.1, (22, 0, 0)), (1.25, (4, 0, 0)), (1.4, (-28, 0, 0)), (1.5, (30, 0, -4)), (1.6, (12, 0, -3)), (1.8, (52, 4, -3)),
                  (1.95, (88, 10, -3)), (2.2, SIT_L)),
    "right_leg": k((0, (0, 0, 0)), (0.14, (-24, 0, 0)), (0.27, (0, 0, 0)), (0.41, (28, 0, 0)), (0.55, (4, 0, 0)), (0.8, (14, 0, 0)),
                   (1.0, (-10, 0, 0)), (1.12, (20, 0, 4)), (1.26, (80, 0, 6)), (1.4, (44, 0, 3)), (1.6, (10, 0, 3)), (1.8, (48, -4, 3)),
                   (1.95, (92, -10, 3)), (2.2, SIT_R)),
    "left_arm": k((0, (0, 0, -3)), (0.14, (-22, 0, -4)), (0.27, (0, 0, -3)), (0.41, (22, 0, -4)), (0.55, (30, 0, -3)), (0.75, (88, 12, 0)), (0.9, (80, 14, 0)),
                  (1.1, (60, 15, 0)), (1.4, (52, 10, -4)), (1.6, (34, 0, -6)), (1.8, (-14, 0, -14)), (1.95, (24, 0, -8)), (2.2, (36, 0, 0))),
    "right_arm": k((0, (0, 0, 3)), (0.14, (22, 0, 4)), (0.27, (0, 0, 3)), (0.41, (-22, 0, 4)), (0.55, (24, 0, 3)), (0.78, (80, -12, 0)), (0.9, (74, -14, 0)),
                   (1.1, (48, -15, 2)), (1.4, (26, -10, 10)), (1.6, (28, 0, 8)), (1.8, (-16, 0, 14)), (1.95, (26, 0, 8)), (2.2, (36, 0, 0))),
    "head": k((0, (-4, 0, 0)), (0.55, (-14, 0, 0)), (0.8, (-28, 6, 0)), (1.1, (-10, 25, 0)), (1.4, (-22, 20, 0)), (1.6, (-6, 4, 0)), (1.95, (-6, 0, 0)), (2.2, (0, 0, 0))),
}
P = [anim("player_sleigh", n, *rest, gid) for n, *rest in [
    ("board", 2.2, "once", board),
    # sentado (as pernas valem para todo jogador sentado no treno; os bracos so para quem dirige)
    ("sit", 1, "loop", {"right_leg": k((0, SIT_R)), "left_leg": k((0, SIT_L))}),
    # trocando de banco (0,7 s), para a esquerda; para a direita o jogo espelha: apoia as maos, levanta agachado e senta
    ("swap", 0.7, "once", {
        "root": {"rotation": [(0, (0, 0, 0)), (0.18, (-20, 6, 4)), (0.42, (-14, 4, 7)), (0.58, (6, 0, -2)), (0.7, (0, 0, 0))]},
        "right_leg": k((0, SIT_R), (0.2, (46, -4, 8)), (0.42, (36, 0, -4)), (0.58, (86, -10, 3)), (0.7, SIT_R)),
        "left_leg": k((0, SIT_L), (0.2, (30, 4, -14)), (0.42, (52, 4, -6)), (0.58, (82, 10, -3)), (0.7, SIT_L)),
        "right_arm": k((0, (36, 0, 0)), (0.16, (-10, 0, 14)), (0.4, (20, 0, 18)), (0.58, (4, 0, 10)), (0.7, (36, 0, 0))),
        "left_arm": k((0, (36, 0, 0)), (0.16, (6, 0, -24)), (0.4, (40, 0, -20)), (0.58, (6, 0, -10)), (0.7, (36, 0, 0)))}),
    # depois de sentar, quem dirige se inclina, pega as redeas na borda do painel (0,42 s: a redea passa a sair da mao),
    # levanta as duas, estica e assenta na pose de dirigir. Termina igual ao reins_hold
    ("reins_grab", 1.1, "once", {
        "root": {"rotation": [(0, (0, 0, 0)), (0.32, (-16, 0, 0)), (0.46, (-16, 0, 0)), (0.7, (5, 0, 0)), (0.9, (-4, 0, 0)), (1.1, (-3, 0, 0))]},
        **both((0, (36, 0, 0)), (0.16, (58, 2, 4)), (0.32, (67, 4, 0)), (0.46, (66, 5, 0)), (0.64, (94, 2, 3)), (0.8, (62, 6, 0)), (0.95, (77, 5, 0)), (1.1, HOLD))}),
    # dirigindo: pose parada
    ("reins_hold", 1, "loop", {"root": k((0, (-3, 0, 0))), **both((0, HOLD))}),
    # soma em cima do reins_hold, sempre: respiracao
    ("reins_idle", 3.2, "loop", {"root": k((0, (0, 0, 0)), (0.8, (0.7, 0, 0)), (1.6, (0, 0, 0)), (2.4, (-0.5, 0, 0)), (3.2, (0, 0, 0))),
                                 **both((0, (0, 0, 0)), (0.9, (1.8, 0, 0.6)), (1.7, (0, 0, 0)), (2.5, (-1.2, 0, 0)), (3.2, (0, 0, 0)))}),
    # soma: no chao, mais forte quanto mais rapido. As maos dao e puxam alternando, o corpo quica no ritmo
    ("reins_trot", 0.9, "loop", {
        "root": {"rotation": [(0, (0, 0, 0)), (0.225, (-1.2, 0, 0.8)), (0.45, (0, 0, 0)), (0.675, (-1.2, 0, -0.8)), (0.9, (0, 0, 0))],
                 "position": [(0, (0, 0, 0)), (0.225, (0, 0.25, 0)), (0.45, (0, 0, 0)), (0.675, (0, 0.25, 0)), (0.9, (0, 0, 0))]},
        "left_arm": k((0, (0, 0, 0)), (0.225, (7, -1, 0)), (0.45, (0, 0, 0)), (0.675, (-5, 2, 0)), (0.9, (0, 0, 0))),
        "right_arm": k((0, (0, 0, 0)), (0.225, (-5, -2, 0)), (0.45, (0, 0, 0)), (0.675, (7, 1, 0)), (0.9, (0, 0, 0)))}),
    # soma: voando. Maos mais altas, corpo balancando devagar
    ("reins_fly", 3, "loop", {"root": k((0, (3, 0, 1.2)), (0.75, (4, 0, 0)), (1.5, (3, 0, -1.2)), (2.25, (2, 0, 0)), (3, (3, 0, 1.2))),
        "left_arm": k((0, (5, 0, 0)), (0.75, (9, 0, -2)), (1.5, (6, 0, 0)), (2.25, (3, 0, 0)), (3, (5, 0, 0))),
        "right_arm": k((0, (6, 0, 0)), (0.75, (3, 0, 0)), (1.5, (5, 0, 0)), (2.25, (9, 0, 2)), (3, (6, 0, 0)))}),
    # soma: estalo (arrancar, decolar e de vez em quando embalado): levanta as redeas, desce com forca e volta
    ("reins_snap", 0.55, "once", {"root": k((0, (0, 0, 0)), (0.15, (5, 0, 0)), (0.27, (-8, 0, 0)), (0.4, (1.5, 0, 0)), (0.55, (0, 0, 0))),
                                  **both((0, (0, 0, 0)), (0.15, (30, 0, 4)), (0.27, (-22, 0, 0)), (0.4, (7, 0, 0)), (0.55, (0, 0, 0)))}),
    # soma: freando. O corpo joga para tras e as maos puxam para baixo e para fora
    ("reins_pull", 1, "loop", {"root": k((0, (13, 0, 0))), **both((0, (-26, -8, 3)))}),
    # soma: virando para a DIREITA (para a esquerda o jogo espelha): a mao de dentro puxa, a de fora cede
    ("reins_turn", 1, "loop", {"root": k((0, (0, -6, -5))), "right_arm": k((0, (-13, -12, 4))), "left_arm": k((0, (9, -8, 0)))}),
]]
if exists:
    m = old
    keep = lambda a: a["name"].split(".")[-1] not in redo
    m["animations"] = [x for x in m["animations"] if keep(x)] + [x for x in P if not keep(x)]
    json.dump(m, open(p, "w"))
    print("jogador: trocadas", redo)
    sys.exit()
src = json.load(open(os.path.join(HERE, "sleigh.bbmodel")))
tex = dict(src["textures"][0])
tex.update({"name": "player", "folder": "", "namespace": "", "width": 64, "height": 64, "uv_width": 64, "uv_height": 64, "uuid": U(),
            "source": "data:image/png;base64," + base64.b64encode(open(skin, "rb").read()).decode()})
out = {k: src[k] for k in ("meta", "modded_entity_version", "modded_entity_flip_y", "visible_box", "variable_placeholders",
                           "multi_file_ruleset", "variable_placeholder_buttons", "timeline_setups", "unhandled_root_fields") if k in src}
out.update({"name": "player_sleigh", "model_identifier": "player_sleigh", "modded_entity_entity_class": "", "resolution": {"width": 64, "height": 64},
            "elements": elements, "groups": groups, "outliner": outliner, "textures": [tex], "animations": P})
json.dump(out, open(p, "w"))
print("jogador: criado player_sleigh.bbmodel com", len(P), "animacoes")
