# Monta rudolph_cena.blend do zero: modelo do Blockbench com ossos, 5 cameras e a primeira versao da cena.
# ATENCAO: sobrescreve o .blend. Depois que o Bino editar o .blend, a fonte da cena e ele, e este script so serve de referencia.
# Uso: python3.11 -m venv v && v/bin/pip install "bpy==4.5.18" "numpy<2" && v/bin/python tools/blender/montar_rudolph.py
import bpy, json, math, os, sys
from math import pi, sin, cos
from mathutils import Euler, Matrix, Vector

HERE = os.path.dirname(os.path.abspath(__file__)); ROOT = os.path.normpath(os.path.join(HERE, "..", ".."))
sys.path[:0] = [HERE, os.path.join(ROOT, "tools/blockbench/christmas")]
import exportar_cena as X
import reindeer_anims as R
K, add = R.K, R.add
FPS, END = 30, 9.0
TEX = os.path.join(ROOT, "christmas/src/main/resources/assets/binoschristmas/textures/entity/reindeer/rudolph_male.png")

bpy.ops.wm.read_factory_settings(use_empty=True)
sc = bpy.context.scene
sc.render.fps, sc.frame_start, sc.frame_end = FPS, 0, int(END * FPS)
sc.render.resolution_x, sc.render.resolution_y = 1920, 1080
FROM_BB = X.TO_BB.inverted()
def link(o, parent=None):
    sc.collection.objects.link(o); o.parent = parent; return o

# ---------------------------------------------------------------- modelo: um osso por grupo do Blockbench, com os mesmos eixos
m = json.load(open(os.path.join(ROOT, "tools/blockbench/christmas/reindeer_male.bbmodel")))
groups, els = {g["uuid"]: g for g in m["groups"]}, {e["uuid"]: e for e in m["elements"]}
W, H = m["resolution"]["width"], m["resolution"]["height"]
RUDOLPH = link(bpy.data.objects.new("RUDOLPH", None)); RUDOLPH.empty_display_type = "ARROWS"
arm = bpy.data.armatures.new("RIG"); rig = link(bpy.data.objects.new("RIG", arm), RUDOLPH)
arm.display_type, rig.show_in_front = "STICK", True
rig["nariz"] = 1.0
rig.id_properties_ui("nariz").update(min=0, max=1, description="brilho do nariz")

def material(name, glow):
    mt = bpy.data.materials.new(name); mt.use_nodes = True; n = mt.node_tree.nodes; bs = n["Principled BSDF"]
    im = n.new("ShaderNodeTexImage"); im.image = bpy.data.images.load(TEX, check_existing=True); im.interpolation = "Closest"
    mt.node_tree.links.new(im.outputs[0], bs.inputs["Base Color"]); mt.node_tree.links.new(im.outputs[1], bs.inputs["Alpha"])
    bs.inputs["Roughness"].default_value = 1
    if glow:
        bs.inputs["Emission Color"].default_value = (1, 0.05, 0.03, 1); follow(bs.inputs["Emission Strength"], "default_value", 6)
    return mt
def follow(target, prop, k):   # segue RIG["nariz"]
    d = target.driver_add(prop).driver; v = d.variables.new(); v.name = "n"
    v.targets[0].id = rig; v.targets[0].data_path = '["nariz"]'; d.expression = f"n * {k}"

nodes = []   # (grupo, pai, matriz parada no espaco do Blockbench, filhos)
def walk(n, parent, pm, po):
    g = groups[n["uuid"]]
    if g["name"] == "harness": return   # arreio: so quando esta no treno
    off = [(a - b) / 16 for a, b in zip(g["origin"], po)]
    mt = pm @ Matrix.Translation(Vector(off)) @ X.euler(g["rotation"])
    nodes.append((g, parent, mt, off, [els[c] for c in n["children"] if isinstance(c, str)]))
    for c in n["children"]:
        if isinstance(c, dict): walk(c, g["name"], mt, g["origin"])
for n in m["outliner"]: walk(n, None, Matrix(), (0, 0, 0))

bpy.context.view_layer.objects.active = rig
bpy.ops.object.mode_set(mode="EDIT")
for g, parent, mt, off, _ in nodes:
    b = arm.edit_bones.new(g["name"]); b.head, b.tail = (0, 0, 0), (0, 0.15, 0)
    b.matrix = FROM_BB @ mt
    if parent: b.parent = arm.edit_bones[parent]
bpy.ops.object.mode_set(mode="OBJECT")
SKIN, NOSE = material("rudolph", False), material("nariz", True)
for g, parent, mt, off, cubes in nodes:
    b = arm.bones[g["name"]]; b["bb_rot"], b["bb_offset"] = [float(v) for v in g["rotation"]], off
    if not cubes: continue
    vs, fs, uvs = [], [], []
    for e in cubes:
        inf = e.get("inflate", 0) or 0
        a, c = [v - inf for v in e["from"]], [v + inf for v in e["to"]]
        eo = Vector(e["origin"]); er = X.euler(e.get("rotation", (0, 0, 0)))
        P = lambda x, y, z: er @ (Vector(((a, c)[x][0], (a, c)[y][1], (a, c)[z][2])) - eo) + eo - Vector(g["origin"])
        # cantos na ordem da textura: cima-esquerda, baixo-esquerda, baixo-direita, cima-direita (vista de fora)
        faces = {"north": [(1, 1, 0), (1, 0, 0), (0, 0, 0), (0, 1, 0)], "south": [(0, 1, 1), (0, 0, 1), (1, 0, 1), (1, 1, 1)],
                 "west": [(0, 1, 0), (0, 0, 0), (0, 0, 1), (0, 1, 1)], "east": [(1, 1, 1), (1, 0, 1), (1, 0, 0), (1, 1, 0)],
                 "up": [(0, 1, 0), (0, 1, 1), (1, 1, 1), (1, 1, 0)], "down": [(0, 0, 1), (0, 0, 0), (1, 0, 0), (1, 0, 1)]}
        for f, q in faces.items():
            u1, v1, u2, v2 = e["faces"][f]["uv"]
            fs.append(range(len(vs), len(vs) + 4)); vs += [P(*k) / 16 for k in q]
            uvs += [(u1, v1), (u1, v2), (u2, v2), (u2, v1)]
    me = bpy.data.meshes.new(g["name"]); me.from_pydata(vs, [], [list(f) for f in fs])
    uv = me.uv_layers.new().data
    for i, (u, v) in enumerate(uvs): uv[i].uv = (u / W, 1 - v / H)
    me.materials.append(NOSE if g["name"] == "nose" else SKIN)
    ob = link(bpy.data.objects.new("m_" + g["name"], me), rig)
    ob.parent_type, ob.parent_bone, ob.hide_select = "BONE", g["name"], True
    ob.matrix_parent_inverse = Matrix.Translation((0, -b.length, 0))   # o Blender prende na ponta do osso; aqui e no pivo
lamp = bpy.data.lights.new("luz_nariz", "POINT"); lamp.color = (1, 0.12, 0.08); follow(lamp, "energy", 25)
lo = link(bpy.data.objects.new("luz_nariz", lamp), rig); lo.parent_type, lo.parent_bone, lo.location = "BONE", "nose", (0, -0.2, -0.25)

# ---------------------------------------------------------------- atuacao (segundos). Mesma linguagem de reindeer_anims.py: px e graus do Blockbench
def pose(t):
    br = sin(2 * pi * t / 2.6)
    # 1: parado, olhando para o lado; percebe o jogador num golpe de cabeca
    away = K(t, (0, 1), (0.55, 1), (1.15, 1.12), (1.36, -0.06), (1.55, 0))
    seen = K(t, (1.12, 0), (1.42, 1), (2.6, 1), (3.0, 0.4), (6.6, 0.4), (7.2, 1), (8.4, 1), (9, 0))
    # 2: enche o peito, baixa a cabeca e bufa
    inhale = K(t, (2.3, 0), (2.95, 1), (3.12, 0), (9, 0))
    snort = K(t, (2.95, 0), (3.14, 1), (3.3, 0.55), (3.46, 0.85), (3.95, 0))
    # 3: agacha, empina e segura no alto remando, desce e amortece
    a = K(t, (4.45, 0), (4.82, -6.5), (5.36, 40), (5.75, 37), (6.02, 38), (6.42, -5), (6.75, 0))
    air = K(t, (4.86, 0), (5.06, 1), (6.14, 1), (6.38, 0))
    sq = K(t, (4.45, 0), (4.82, 1), (5.14, 0), (6.1, 0.1), (6.38, 0), (6.52, 1.1), (6.95, 0))
    c = 2 * pi * (t - 5.0) / 0.54
    F = lambda s: (air, 36 + a * 0.35 + 14 * sin(c + s), 0, -72 - 24 * cos(c + s), (0, 0, 0))
    # 4: peito aberto, um aceno lento
    proud = K(t, (6.6, 0), (7.15, 1), (8.3, 1), (9, 0))
    nod = K(t, (7.35, 0), (7.62, 1), (7.95, 0))
    r = (a + 0.2 * br, 0, 0)
    ear = 34 * seen - 30 * snort + 12 * air
    neck = 10 * seen + 0.8 * br - 9 * away + 7 * inhale - 20 * snort + K(t, (4.45, 0), (4.82, -16), (5.36, 5), (6.1, 2), (6.44, -13), (6.9, 0)) + 6 * proud - 9 * nod
    gaze = 3 * seen + 0.5 * br - 6 * away + 9 * inhale - 22 * snort + K(t, (4.45, 0), (4.82, -9), (5.36, 16), (6.1, 12), (6.44, -9), (6.9, 0)) + 3 * proud - 13 * nod
    huff = snort * sin(2 * pi * 7 * t)
    flick = R.flick(t, 0.7, 20) + R.flick(t, 7.95, 18)
    return dict(body=add(R.pivot((0, 15.7, 6.5), r), (0, 0.15 * br + 0.3 * inhale - 0.5 * snort - 2.4 * sq, -0.8 * K(t, (4.8, 0), (5.36, 1), (6.4, 0)))), rot=r,
                fold={"fl": F(0), "fr": F(pi)}, neck=(neck, 22 * away, 0), gaze=gaze, hy=24 * away + 0.6 * huff, hr=-6 * away + 5 * sin(c) * air + 5 * nod,
                el=(-6 * seen, 10 * seen + 18 * away, ear + flick), er=(-6 * seen, -10 * seen + 18 * away, -ear), tail=(-46 * K(t, (1.1, 0), (1.4, 0.8), (3.0, 0.5), (5.2, 1), (8.3, 0.7), (9, 0)), 0, 0))

frames = [i / 60 for i in range(int(END * 60) + 1)]
solved = [R.solve(pose(t)) for t in frames]
rig.animation_data_create(); act = bpy.data.actions.new("Rudolph_descoberta"); rig.animation_data.action = act
INFO = {g["name"]: g for g, *_ in nodes}
for bone in {k[0] for k in solved[0]}:
    pb = rig.pose.bones[bone]; pb.rotation_mode = "XYZ"
    r0 = INFO[bone]["rotation"]; inv = X.euler(r0).inverted(); last = Euler((0, 0, 0)); rs, ps = [], []
    for t, s in zip(frames, solved):
        dr, dp = s.get((bone, "rotation"), (0, 0, 0)), s.get((bone, "position"), (0, 0, 0))
        b = inv @ Matrix.Translation(Vector(dp) / 16) @ X.euler([p + q for p, q in zip(r0, dr)])
        last = b.to_euler("XYZ", last); rs.append((t, tuple(math.degrees(v) for v in last))); ps.append((t, tuple(b.translation * 16)))
    leg = bone[:3] in ("leg", "shi")
    for path, tr, tol, k in (("rotation_euler", rs, 0.8 if leg else 0.5, math.radians(1)), ("location", ps, 0.06, 1 / 16)):
        if max(abs(v) for _, k3 in tr for v in k3) < 0.02: continue
        # menos chaves possivel (para dar para editar): vai pondo chave onde a curva do Blender mais erra
        fcs = [act.fcurves.new(f'pose.bones["{bone}"].{path}', index=i, action_group=bone) for i in range(3)]
        todo = [0, len(tr) - 1]
        while todo:
            for j in todo:
                for i, fc in enumerate(fcs):
                    kp = fc.keyframe_points.insert(tr[j][0] * FPS, tr[j][1][i] * k); kp.interpolation = "BEZIER"; kp.handle_left_type = kp.handle_right_type = "AUTO_CLAMPED"
            for fc in fcs: fc.update()
            worst = max((max(abs(fc.evaluate(t * FPS) / k - v[i]) for i, fc in enumerate(fcs)), j) for j, (t, v) in enumerate(tr))
            todo = [worst[1]] if worst[0] > tol else []

for t, v in ((0, 0.55), (0.6, 1), (1.2, 0.55), (1.8, 1), (2.2, 0.9), (2.5, 0.12), (3.1, 0.12), (3.2, 1), (3.3, 0.45), (3.42, 1), (4.4, 0.85), (5.4, 1), (9, 1)):
    rig["nariz"] = float(v); rig.keyframe_insert('["nariz"]', frame=t * FPS)

# ---------------------------------------------------------------- cameras
JOGADOR = link(bpy.data.objects.new("JOGADOR", None)); JOGADOR.location, JOGADOR.rotation_euler = (0, 12, 1.62), (0, 0, pi)
JOGADOR.empty_display_type = "ARROWS"
def shot(name, start, parent, keys):
    """keys = (tempo, posicao, para onde olha, lente em graus, giro)"""
    cd = bpy.data.cameras.new(name); cd.sensor_fit = "VERTICAL"; cd.sensor_height = 24; cd.clip_start = 0.02
    o = link(bpy.data.objects.new(name, cd), parent); o.rotation_mode = "XYZ"; last = None
    for t, pos, look, fov, roll in keys:
        q = (Vector(look) - Vector(pos)).to_track_quat("-Z", "Y") @ Matrix.Rotation(math.radians(-roll), 3, "Z").to_quaternion()
        last = q.to_euler("XYZ", last) if last else q.to_euler("XYZ")
        o.location, o.rotation_euler = pos, last; cd.lens = 12 / math.tan(math.radians(fov / 2))
        for x, p in ((o, "location"), (o, "rotation_euler"), (cd, "lens")): x.keyframe_insert(p, frame=t * FPS)
    mk = sc.timeline_markers.new(name, frame=round(start * FPS)); mk.camera = o
def orbit(t0, t1, a0, a1, r0, r1, z0, z1, look0, look1, fov0, fov1, roll0, roll1, n=6):
    out = []
    for i in range(n + 1):
        u = i / n; e = u * u * (3 - 2 * u); L = lambda p, q: p + (q - p) * e; an = math.radians(L(a0, a1)); r = L(r0, r1)
        out.append((t0 + (t1 - t0) * u, (sin(an) * r, cos(an) * r, L(z0, z1)), (0, L(look0[0], look1[0]), L(look0[1], look1[1])), L(fov0, fov1), L(roll0, roll1)))
    return out
AHEAD = (0, 10, 0)
shot("1_ao_longe", 0, JOGADOR, [(0, (0, 0, 0), AHEAD, 70, 0), (0.5, (0, 0, 0), AHEAD, 69, 0), (2.2, (0, 0, 0), AHEAD, 38, 0)])
shot("2_focinho", 2.2, RUDOLPH, [(2.2, (0.95, 2.05, 1.62), (0.0, 0.95, 1.66), 46, -3), (3.0, (0.86, 1.95, 1.6), (0, 1.0, 1.6), 42, -2), (4.4, (0.62, 1.9, 1.52), (0, 1.0, 1.66), 38, 0)])
shot("3_empina", 4.4, RUDOLPH, orbit(4.4, 6.9, -62, 34, 3.7, 3.1, 0.42, 0.5, (0.2, 1.25), (0.35, 1.45), 60, 66, 5, -4))
shot("4_encara", 6.9, RUDOLPH, [(6.9, (-0.7, 3.5, 1.35), (0.0, 0.6, 1.5), 46, 0), (8.3, (-0.25, 2.95, 1.5), (0.0, 0.7, 1.6), 42, 0)])
shot("5_volta", 8.3, JOGADOR, [(8.3, (0, 0, 0), AHEAD, 46, 0), (9, (0, 0, 0), AHEAD, 70, 0)])
sc.camera = bpy.data.objects["1_ao_longe"]
for t, n in ((2.95, "bufa"), (3.2, "brilho"), (4.9, "empina"), (6.42, "casco"), (6.95, "titulo")): sc.timeline_markers.new("evt:" + n, frame=round(t * FPS))

# ---------------------------------------------------------------- cenario so de referencia (nao vai para o jogo)
me = bpy.data.meshes.new("chao"); me.from_pydata([(-30, -30, 0), (30, -30, 0), (30, 30, 0), (-30, 30, 0)], [], [(0, 1, 2, 3)])
snow = bpy.data.materials.new("neve"); snow.use_nodes = True; snow.node_tree.nodes["Principled BSDF"].inputs["Base Color"].default_value = (0.8, 0.86, 0.95, 1)
me.materials.append(snow); link(bpy.data.objects.new("chao", me)).hide_select = True
wd = bpy.data.worlds.new("noite"); sc.world = wd; wd.use_nodes = True; wd.node_tree.nodes["Background"].inputs[0].default_value = (0.04, 0.07, 0.16, 1)
sun = link(bpy.data.objects.new("lua", bpy.data.lights.new("lua", "SUN"))); sun.data.energy, sun.data.color, sun.rotation_euler = 1.2, (0.7, 0.8, 1), (0.7, 0.4, 0.5)
sc.render.engine = "BLENDER_EEVEE_NEXT"
bpy.data.images[os.path.basename(TEX)].pack()
txt = bpy.data.texts.new("exportar_cena.py"); txt.write(open(os.path.join(HERE, "exportar_cena.py")).read())
blend = os.path.join(HERE, "rudolph_cena.blend"); bpy.context.preferences.filepaths.save_version = 0
bpy.ops.wm.save_as_mainfile(filepath=blend, compress=True)

# ---------------------------------------------------------------- exporta e confere contra a pose pedida
os.makedirs(os.path.join(ROOT, "christmas/src/main/resources/assets/binoschristmas/cinematics"), exist_ok=True)
data = X.export(X.target())
err = {"rotation": (0, ""), "position": (0, "")}
for i in range(len(data["nose"])):
    s = solved[i * 2]
    for (bone, ch), v in s.items():
        got = data["bones"].get(bone, [[0] * 6] * (i + 1))[i][3 if ch == "position" else 0:][:3]
        if ch == "rotation": d = math.degrees((X.euler([p + q for p, q in zip(INFO[bone]["rotation"], got)]).to_quaternion().rotation_difference(X.euler([p + q for p, q in zip(INFO[bone]["rotation"], v)]).to_quaternion())).angle)
        else: d = max(abs(p - q) for p, q in zip(got, v))
        err[ch] = max(err[ch], (d, f"{bone} quadro {i}"))
print("diferenca maxima entre a pose pedida e a exportada:", err)
assert err["rotation"][0] < 2.5 and err["position"][0] < 0.2
assert data["camera"][0][4:7] == [0, 0, 0] and abs(data["camera"][-1][7] - 70) < 0.01, "a cena precisa comecar e acabar na visao normal do jogador"
print("chaves por curva:", sum(len(f.keyframe_points) for f in act.fcurves) // len(act.fcurves), "em media")
# enquadramento: onde cada ponto cai na tela (0..1; fora disso, cortado) e se a camera entra no corpo ou no chao
from bpy_extras.object_utils import world_to_camera_view as see
cuts = [mk for mk in sorted(sc.timeline_markers, key=lambda k: k.frame) if mk.camera]
for i, mk in enumerate(cuts):
    end = cuts[i + 1].frame - 1 if i + 1 < len(cuts) else sc.frame_end
    for fr in (mk.frame, (mk.frame + end) // 2, end):
        sc.frame_set(fr); bpy.context.view_layer.update(); at = lambda b: rig.matrix_world @ rig.pose.bones[b].matrix.translation
        cam = mk.camera.matrix_world.translation
        near = min((ob.matrix_world @ v.co - cam).length for ob in sc.objects if ob.name.startswith("m_") for v in ob.data.vertices)
        print(mk.name, fr, {b: tuple(round(v, 2) for v in see(sc, mk.camera, at(b))[:2]) for b in ("nose", "antler_l", "antler_r", "shin_fl", "shin_bl", "tail")}, "altura", round(cam.z, 2), "perto", round(near, 2))
