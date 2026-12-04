# Monta um .bbmodel (Blockbench, Modded Entity, box UV) a partir de listas de ossos, cubos e animacoes.
# Usado por gen_reindeer.py e gen_sleigh.py. Cubos: (osso, nome, from, to, cor[, opcoes]). Opcoes: {"paint": funcao}
import json, uuid, base64, io, math, random
from PIL import Image

U = lambda: str(uuid.uuid4())

def dims(c):
    f, t = c[2], c[3]
    return [max(1, math.ceil(t[i] - f[i] - 1e-6)) for i in range(3)]

def faces(u, v, w, h, d):
    return {"up": (u + d, v, w, d), "down": (u + d + w, v, w, d), "east": (u, v + d, d, h), "north": (u + d, v + d, w, h),
            "west": (u + d + w, v + d, d, h), "south": (u + 2 * d + w, v + d, w, h)}

def build(name, bones, cubes, tex_w, tex_h, anims, seed=1, noise=0.07, visible_box=(1, 1.5, 0)):
    rnd = random.Random(seed)
    placed = {}
    x = y = shelf = 0
    for c in sorted(cubes, key=lambda c: -(dims(c)[2] + dims(c)[1])):
        w, h, d = dims(c)
        fw, fh = 2 * (w + d), d + h
        if x + fw > tex_w: x, y, shelf = 0, y + shelf, 0
        placed[c[1]] = (x, y)
        x += fw; shelf = max(shelf, fh)
    assert y + shelf <= tex_h, f"textura cheia ({y + shelf} > {tex_h})"
    img = Image.new("RGBA", (tex_w, tex_h), (0, 0, 0, 0))

    def shade(col, k): return tuple(max(0, min(255, int(v * k))) for v in col[:3]) + (255,)
    painter = {"img": img, "shade": shade, "rnd": rnd}
    for c in cubes:
        w, h, d = dims(c)
        u, v = placed[c[1]]
        fz = faces(u, v, w, h, d)
        kk = {"up": 1.1, "down": 0.72, "north": 1.0, "south": 0.92, "east": 0.88, "west": 0.88}
        nz = c[5].get("noise", noise) if len(c) > 5 else noise
        for fname, (fu, fv, fw, fh) in fz.items():
            for j in range(fh):
                for i in range(fw):
                    n = 1 + (rnd.random() - 0.5) * 2 * nz
                    img.putpixel((fu + i, fv + j), shade(c[4], kk[fname] * n))
        if len(c) > 5 and "paint" in c[5]: c[5]["paint"](painter, fz)

    groups, gid = [], {}
    for bname, parent, piv, rot in bones:
        g = {"name": bname, "uuid": U(), "export": True, "locked": False, "scope": 0, "selected": False, "visibility": True,
             "origin": list(piv), "rotation": list(rot), "color": 0, "children": [], "reset": False, "shade": True,
             "mirror_uv": False, "autouv": 0, "isOpen": True}
        groups.append(g); gid[bname] = g
    elements = []
    for c in cubes:
        bone, cname, f, t = c[0], c[1], c[2], c[3]
        u, v = placed[cname]
        w, h, d = dims(c)
        fz = faces(u, v, w, h, d)
        fj = {k: {"uv": [fu, fv, fu + fw, fv + fh], "texture": 0} for k, (fu, fv, fw, fh) in fz.items()}
        e = {"name": cname, "box_uv": True, "render_order": "default", "locked": False, "export": True, "scope": 0,
             "allow_mirror_modeling": True, "from": list(f), "to": list(t), "autouv": 0, "color": 0, "inflate": 0,
             "rotation": [0, 0, 0], "origin": list(gid[bone]["origin"]), "uv_offset": [u, v], "faces": fj, "type": "cube", "uuid": U()}
        elements.append(e)
        gid[bone]["children"].append(e["uuid"])

    def outline(bname):
        g = gid[bname]
        return {"uuid": g["uuid"], "isOpen": True, "children": list(g["children"]) + [outline(b[0]) for b in bones if b[1] == bname]}
    outliner = [outline(b[0]) for b in bones if b[1] is None]
    for g in groups: g["children"] = []

    A = []
    for an_name, length, loop, tracks in anims:
        animators = {}
        for bname, chans in tracks.items():
            kfs = []
            for ch, keys in chans.items():
                for t, val in keys:
                    kfs.append({"channel": ch, "data_points": [{"x": val[0], "y": val[1], "z": val[2]}], "uuid": U(),
                                "time": t, "color": -1, "interpolation": "catmullrom" if ch == "rotation" else "linear"})
            animators[gid[bname]["uuid"]] = {"name": bname, "type": "bone", "keyframes": kfs}
        A.append({"uuid": U(), "name": "animation." + name + "." + an_name, "loop": loop, "override": False, "length": length,
                  "snapping": 20, "selected": False, "anim_time_update": "", "blend_weight": "", "start_delay": "",
                  "loop_delay": "", "animators": animators})

    def png64(im):
        b = io.BytesIO(); im.save(b, "PNG"); return "data:image/png;base64," + base64.b64encode(b.getvalue()).decode()

    model = {
        "meta": {"format_version": "5.0", "model_format": "modded_entity", "box_uv": True},
        "name": name, "model_identifier": name, "modded_entity_entity_class": "", "modded_entity_version": "1.17",
        "modded_entity_flip_y": True, "visible_box": list(visible_box), "variable_placeholders": "", "variable_placeholder_buttons": [],
        "timeline_setups": [], "unhandled_root_fields": {}, "resolution": {"width": tex_w, "height": tex_h},
        "elements": elements, "groups": groups, "outliner": outliner,
        "textures": [{"name": name + ".png", "path": "", "folder": "", "namespace": "", "id": "0", "group": "", "scope": 0,
                      "width": tex_w, "height": tex_h, "uv_width": tex_w, "uv_height": tex_h, "particle": False,
                      "use_as_default": False, "layers_enabled": False, "sync_to_project": "", "file_format": "png",
                      "render_mode": "default", "render_sides": "auto", "wrap_mode": "limited", "pbr_channel": "color",
                      "fps": 7, "force_translucent": False, "frame_time": 1, "frame_order_type": "loop", "frame_order": "",
                      "frame_interpolate": False, "visible": True, "internal": True, "saved": True, "uuid": U(),
                      "relative_path": name + ".png", "source": png64(img)}],
        "animations": A,
    }
    return model, img, placed
