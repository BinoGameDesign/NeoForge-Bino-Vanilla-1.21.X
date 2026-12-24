# (18/12) Animacoes do treno e do jogador no treno, para o Bino editar no Blockbench.
#   - acrescenta em sleigh.bbmodel (osso "body"): bump, land, takeoff, fly  (so as que ainda nao existem)
#   - cria player_sleigh.bbmodel (boneco do jogador com a skin do Bino): board, reins_hold, reins_trot, reins_snap, reins_pull
#     (so se o arquivo ainda nao existir)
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
# arquivo que ja existe (--troca): as animacoes novas usam os ossos dele
gid = {g["name"]: g["uuid"] for g in (json.load(open(p))["groups"] if exists else groups)}

# Valores do Blockbench (graus). No jogo x e y trocam de sinal: x positivo aqui = braco/perna para a frente.
SIT = {"right_leg": (81, -18, 4.5), "left_leg": (81, 18, -4.5), "right_arm": (36, 0, 0), "left_arm": (36, 0, 0)}   # sentado (pose do jogo)
# (24/12) subida refeita, 1,7 s, com as fases do SleighEntity (B_STEP 0,3 / B_OVER 0,45 / B_SIT 0,72 / B_SETTLE 0,88):
#   0 a 0,51 s dois passos ate o banco | 0,51 a 0,77 maos na lateral, pe esquerdo no patim, cabeca olha o patim
#   0,77 a 1,22 perna direita por cima da lateral (aberta), bracos empurram | 1,22 a 1,5 afunda no banco | ate 1,7 assenta
# Chaves do lado +X do treno; do outro lado o jogo espelha.
def k(*pairs): return {"rotation": [(t, v) for t, v in pairs]}
board = {
    "right_leg": k((0, (0, 0, 0)), (0.13, (-25, 0, 0)), (0.26, (25, 0, 0)), (0.39, (-25, 0, 0)), (0.51, (0, 0, 0)), (0.64, (10, 0, 0)),
                   (0.765, (0, 0, 0)), (0.9, (55, 0, -15)), (1.05, (100, 0, -25)), (1.224, (70, -10, 5)), (1.496, SIT["right_leg"]), (1.7, SIT["right_leg"])),
    "left_leg": k((0, (0, 0, 0)), (0.13, (25, 0, 0)), (0.26, (-25, 0, 0)), (0.39, (25, 0, 0)), (0.51, (0, 0, 0)), (0.6, (70, 0, 0)),
                  (0.765, (15, 0, 0)), (0.9, (5, 0, 0)), (1.05, (-5, 0, 5)), (1.224, (40, 10, -5)), (1.496, SIT["left_leg"]), (1.7, SIT["left_leg"])),
    "right_arm": k((0, (0, 0, 0)), (0.13, (20, 0, 0)), (0.26, (-20, 0, 0)), (0.39, (20, 0, 0)), (0.51, (10, 0, 0)), (0.64, (45, 8, 0)),
                   (0.765, (55, 8, 0)), (0.9, (30, 5, 0)), (1.05, (20, 0, 8)), (1.224, (40, 0, 0)), (1.496, SIT["right_arm"]), (1.7, SIT["right_arm"])),
    "left_arm": k((0, (0, 0, 0)), (0.13, (-20, 0, 0)), (0.26, (20, 0, 0)), (0.39, (-20, 0, 0)), (0.51, (10, 0, 0)), (0.64, (45, -8, 0)),
                  (0.765, (55, -8, 0)), (0.9, (30, -5, 0)), (1.05, (20, 0, -8)), (1.224, (40, 0, 0)), (1.496, SIT["left_arm"]), (1.7, SIT["left_arm"])),
    "head": k((0, (0, 0, 0)), (0.51, (5, 0, 0)), (0.64, (25, 0, 0)), (0.765, (15, 0, 0)), (1.05, (-5, 0, 0)), (1.3, (0, 0, 0))),
}
HOLD_R, HOLD_L = (54.4, 11.5, 2.9), (54.4, -11.5, -2.9)
P = [
    anim("player_sleigh", "board", 1.7, "once", board, gid),
    # segurando as redeas (pose parada de quem dirige)
    anim("player_sleigh", "reins_hold", 1, "loop", {"right_arm": {"rotation": [(0, HOLD_R)]}, "left_arm": {"rotation": [(0, HOLD_L)]}}, gid),
    # trote: as maos sobem e descem alternando (no jogo, mais forte quanto mais rapido; soma em cima do reins_hold)
    anim("player_sleigh", "reins_trot", 0.9, "loop", {
        "left_arm": {"rotation": [(0, (0, 0, 0)), (0.225, (4, 0, 0)), (0.45, (0, 0, 0)), (0.675, (-4, 0, 0)), (0.9, (0, 0, 0))]},
        "right_arm": {"rotation": [(0, (0, 0, 0)), (0.225, (-4, 0, 0)), (0.45, (0, 0, 0)), (0.675, (4, 0, 0)), (0.9, (0, 0, 0))]}}, gid),
    # estalo das redeas (arrancar, decolar e de vez em quando embalado)
    anim("player_sleigh", "reins_snap", 0.5, "once", {
        b: {"rotation": [(0, (0, 0, 0)), (0.25, (31.5, 0, 0)), (0.5, (0, 0, 0))]} for b in ("right_arm", "left_arm")}, gid),
    # freando: puxa as redeas para tras (no jogo, misturado aos poucos)
    anim("player_sleigh", "reins_pull", 1, "loop", {b: {"rotation": [(0, (-23, 0, 0))]} for b in ("right_arm", "left_arm")}, gid),
]
if exists:
    m = json.load(open(p))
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
