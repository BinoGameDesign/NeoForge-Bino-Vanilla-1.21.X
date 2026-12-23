# Leva a cena do Blender para o mod: movimento dos ossos, camera (planos), brilho do nariz e eventos -> um .json que o jogo toca.
# No Blender: aba Scripting > "exportar_cena.py" > Run Script. Num terminal: blender -b rudolph_cena.blend -P exportar_cena.py
# O que ele le:
#   - RIG (armature): qualquer osso, com chaves, IK ou restricoes, tanto faz: vale a pose final de cada quadro;
#   - RIG["nariz"]: brilho do nariz, 0 a 1;
#   - marcadores da linha do tempo com camera (Ctrl+B) = cortes entre planos. Camera filha de RUDOLPH: presa a ele.
#     Camera filha de JOGADOR: e a visao de quem joga (lente de 70 graus = a visao normal dele);
#   - marcadores "evt:nome" = eventos (sons, particulas e o titulo; a lista esta em RudolphCinematic.event).
import bpy, json, math, os
from mathutils import Euler, Matrix, Vector

TO_BB = Matrix(((1, 0, 0, 0), (0, 0, 1, 0), (0, -1, 0, 0), (0, 0, 0, 1)))   # Blender (z para cima, frente +y) -> Blockbench (y para cima, frente -z)
MAX_TICKS = 180   # ReindeerEntity.DISCOVERY_TICKS menos uma folga de 10: quanto o servidor segura o Rudolph parado

def group_matrix(b):   # osso parado, no espaco do pai, em blocos
    return Matrix.Translation(Vector(b["bb_offset"])) @ euler(b["bb_rot"])

def euler(deg):
    return (Matrix.Rotation(math.radians(deg[2]), 4, "Z") @ Matrix.Rotation(math.radians(deg[1]), 4, "Y") @ Matrix.Rotation(math.radians(deg[0]), 4, "X"))

def export(path):
    sc, rig = bpy.context.scene, bpy.data.objects["RIG"]
    fps = sc.render.fps / sc.render.fps_base
    first, last = sc.frame_start, sc.frame_end
    ticks = round((last - first) / fps * 20)
    if ticks > MAX_TICKS: raise Exception(f"A cena tem {ticks} ticks. Aumente ReindeerEntity.DISCOVERY_TICKS e MAX_TICKS.")
    cuts = sorted((m for m in sc.timeline_markers if m.camera), key=lambda m: m.frame)
    if not cuts or cuts[0].frame > first: raise Exception("Falta um marcador com camera no primeiro quadro")
    bones = {b.name: [] for b in rig.data.bones}
    camera, nose = [], []
    for fr in range(first, last + 1):
        sc.frame_set(fr)
        dg = bpy.context.evaluated_depsgraph_get()
        r = rig.evaluated_get(dg)
        for b in rig.data.bones:
            rest = group_matrix(b)
            pb = r.pose.bones[b.name]
            # os eixos do osso sao os do grupo no Blockbench, entao a matriz local e a do grupo
            parent = r.pose.bones[b.parent.name].matrix if b.parent else TO_BB.inverted()
            local = parent.inverted() @ pb.matrix
            prev = bones[b.name][-1] if bones[b.name] else [0] * 6
            compat = [math.radians(prev[i] + b["bb_rot"][i]) for i in range(3)]
            e = local.to_euler("XYZ", Euler(compat, "XYZ"))
            d = local.translation - rest.translation
            bones[b.name].append([round(math.degrees(e[i]) - b["bb_rot"][i], 2) + 0.0 for i in range(3)] + [round(v * 16, 3) + 0.0 for v in d])
        shot = max(i for i, m in enumerate(cuts) if m.frame <= fr)
        cam = cuts[shot].camera.evaluated_get(dg)
        m = cuts[shot].camera.parent.evaluated_get(dg).matrix_world.inverted() @ cam.matrix_world
        f, up = -m.col[2].xyz.normalized(), m.col[1].xyz
        side = f.cross(Vector((0, 0, 1))).normalized()
        roll = math.degrees(math.atan2(up.dot(side), up.dot(side.cross(f))))
        fov = math.degrees(2 * math.atan(cam.data.sensor_height / 2 / cam.data.lens))
        camera.append([shot] + [round(v, 3) + 0.0 for v in (*m.translation, math.degrees(math.atan2(f.x, f.y)), -math.degrees(math.asin(f.z)), roll, fov)])
        nose.append(round(float(r["nariz"]), 3))
    events = []
    for mk in sorted((m for m in sc.timeline_markers if m.name.startswith("evt:")), key=lambda m: m.frame):
        events.append({"tick": round((mk.frame - first) / fps * 20), "name": mk.name[4:]})
    data = {"fps": fps, "ticks": ticks, "shots": ["player" if c.camera.parent.name == "JOGADOR" else "rudolph" for c in cuts],
            "bones": {k: v for k, v in bones.items() if any(abs(x) > 0.011 for row in v for x in row)}, "camera": camera, "nose": nose, "events": events}
    with open(path, "w") as out: json.dump(data, out, separators=(",", ":"))
    print("ok:", path, "-", ticks, "ticks,", len(cuts), "planos,", len(data["bones"]), "ossos")
    return data

def target():   # dentro do repositorio vai direto para o mod; fora dele, ao lado do .blend
    here = os.path.dirname(bpy.data.filepath)
    mod = os.path.join(here, "..", "..", "christmas", "src", "main", "resources", "assets", "binoschristmas", "cinematics")
    return os.path.join(os.path.normpath(mod) if os.path.isdir(mod) else here, "rudolph.json")

if __name__ == "__main__": export(target())
