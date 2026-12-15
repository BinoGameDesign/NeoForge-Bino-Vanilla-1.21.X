# Christmas+ (14/12): lareira, tubo e topo da chamine "trabalhados" (pedido do Bino), formato "Java Block".
#   python3 tools/blockbench/christmas/chimney/gen_chimney_v2.py   (sobrescreve os .bbmodel desta pasta)
# Depois de editar no Blockbench: bbmodel_to_block_json.py <arquivo> christmas/src/main/resources/assets/binoschristmas <nome>
# Ideia: os tijolos tem relevo de verdade. Cada fileira de tijolos e uma caixa 1,5 px de altura um pouco para fora,
# com 0,5 px de vao entre as fileiras mostrando a argamassa (caixa de dentro). As juntas verticais e as cores de
# cada tijolo estao pintadas (cada fileira usa uma faixa diferente da textura, entao nao se repete).
# Texturas 32x32 (2 texels por pixel do modelo), todas desenhadas aqui; a chama animada e a mesma de antes.
import base64, io, json, math, os, random, uuid
from PIL import Image
D = os.path.dirname(os.path.abspath(__file__))
R = random.Random(14)
def U(): return str(uuid.uuid4())
def n(c, a=8): return tuple(max(0, min(255, v + R.randint(-a, a))) for v in c) + (255,)

def img(w, h, fn):
    im = Image.new("RGBA", (w, h)); px = im.load()
    for y in range(h):
        for x in range(w): px[x, y] = fn(x, y)
    return im

def courses(base_cols, mortar, soot=0.0):
    # 8 fileiras de 4 texels (3 de tijolo + 1 de argamassa); tijolo de 8 texels, junta de 1; fileiras alternadas
    im = Image.new("RGBA", (32, 32)); px = im.load()
    for row in range(8):
        off = 4 if row % 2 else 0
        cols = {}
        for y in range(4):
            for x in range(32):
                b = (x + off) // 8
                if y == 3 or (x + off) % 8 == 7: c = n(mortar, 5)
                else:
                    if b not in cols: cols[b] = R.choice(base_cols)
                    c = cols[b]
                    shade = -18 if y == 2 else (10 if y == 0 else 0)   # borda de cima clara, de baixo escura
                    c = n(tuple(v + shade for v in c), 7)
                if soot: c = tuple(int(v * (1 - soot)) for v in c[:3]) + (255,)
                px[x, row * 4 + y] = c
    return im

BRICK = [(152, 62, 46), (138, 54, 42), (166, 74, 54), (124, 48, 38), (158, 84, 60)]
T = {
    "fp_brick": courses(BRICK, (196, 186, 172)),
    "fp_brick_soot": courses(BRICK, (120, 112, 104), soot=0.62),
    "fp_mortar": img(32, 32, lambda x, y: n((190, 180, 166), 6)),
    "fp_soot": img(32, 32, lambda x, y: n((34, 27, 25), 5)),
    "fp_stone": img(32, 32, lambda x, y: n((84, 82, 80), 4) if x % 16 == 15 or y % 12 == 11 else n((132, 128, 124) if ((x // 16) + (y // 12)) % 2 else (118, 114, 110), 7)),
    "fp_planks": img(32, 32, lambda x, y: n((70, 42, 22), 4) if y % 8 == 7 else n((118, 76, 42) if (y // 8) % 2 else (104, 66, 36), 6) if (x * 7 + y * 3) % 23 else n((86, 54, 28), 4)),
    "fp_bark": img(32, 32, lambda x, y: n((78, 56, 36) if (x + (y // 3)) % 5 else (58, 40, 26), 6)),
    "fp_log_end": img(32, 32, lambda x, y: (lambda r: n((96, 66, 40), 4) if r > 14 else n((178, 140, 92) if int(r) % 4 else (148, 110, 70), 5))(math.hypot(x - 15.5, y - 15.5))),
    "fp_iron": img(32, 32, lambda x, y: n((52, 52, 56), 5)),
    "fp_ash": img(32, 32, lambda x, y: n((96, 92, 90) if (x + y * 3) % 7 else (60, 56, 54), 8)),
    "fp_ember": img(32, 32, lambda x, y: n((255, 120, 30) if (x * 3 + y) % 5 else (255, 200, 80), 12)),
    "ch_brick": courses(BRICK, (200, 190, 176)),
    "ch_mortar": img(32, 32, lambda x, y: n((194, 184, 170), 6)),
    "ch_stone": img(32, 32, lambda x, y: n((112, 110, 108) if (x // 4 + y // 4) % 3 else (98, 96, 94), 5)),
    "ch_flue": img(32, 32, lambda x, y: n((20, 16, 16), 3)),
    # (15/12) ponta do tubo (em cima e embaixo): borda de tijolo/argamassa e o buraco escuro da fumaca no meio
    "ch_pipe_end": img(32, 32, lambda x, y: n((24, 18, 18), 3) if 12 <= x < 20 and 12 <= y < 20 else
                       (n((70, 50, 44), 4) if 11 <= x < 21 and 11 <= y < 21 else n((150, 66, 48) if (x // 4 + y // 4) % 2 else (136, 58, 44), 6))),
    "ch_pot": img(32, 32, lambda x, y: n((176, 98, 62) if y % 10 else (140, 74, 46), 6)),
}
fl = Image.new("RGBA", (16, 64), (0, 0, 0, 0)); fp = fl.load()   # chama animada (4 quadros), igual a de antes
for k in range(4):
    for y in range(16):
        for x in range(16):
            cx = 8 + ((k * 3 + y) % 5 - 2) * 0.4
            w = (y / 15) * 6.5 * (0.85 + 0.15 * ((k + x) % 3) / 2)
            if abs(x + 0.5 - cx) < w and y > 2 + (k % 2):
                t = abs(x + 0.5 - cx) / max(0.1, w)
                c = (255, 240, 150) if t < 0.35 and y > 8 else ((255, 160, 40) if t < 0.7 else (220, 70, 20))
                fp[x, y + 16 * k] = c + (255,)
T["fireplace_flame"] = fl

def auto_uv(f, fr, to):
    x0, y0, z0 = fr; x1, y1, z1 = to
    uv = {"north": [16 - x1, 16 - y1, 16 - x0, 16 - y0], "south": [x0, 16 - y1, x1, 16 - y0],
          "east": [16 - z1, 16 - y1, 16 - z0, 16 - y0], "west": [z0, 16 - y1, z1, 16 - y0],
          "up": [x0, z0, x1, z1], "down": [x0, 16 - z1, x1, 16 - z0]}[f]
    return [round(max(0, min(16, v)), 3) for v in uv]

class M:
    def __init__(self, name): self.name, self.els, self.groups, self.tex = name, [], {}, []
    def t(self, name):
        if name not in self.tex: self.tex.append(name)
        return self.tex.index(name)
    def box(self, group, name, fr, to, faces, light=0, shade=True, uvs=None):
        fs = {}
        for f in ("north", "east", "south", "west", "up", "down"):
            tn = faces.get(f, faces.get("all"))
            if tn is None: fs[f] = {"uv": [0, 0, 0, 0], "texture": None}; continue   # Blockbench precisa das 6 faces
            uv = (uvs or {}).get(f) or auto_uv(f, fr, to)
            if tn == "fireplace_flame": uv = [0, 0, 16, 16]
            fs[f] = {"uv": uv, "texture": self.t(tn)}
        e = {"name": name, "box_uv": False, "rescale": False, "locked": False, "shade": shade, "export": True,
             "from": [round(v, 3) for v in fr], "to": [round(v, 3) for v in to], "autouv": 0, "color": len(self.groups) % 8,
             "origin": [8, 8, 8], "faces": fs, "type": "cube", "uuid": U()}
        if light: e["light_emission"] = light
        self.els.append(e); self.groups.setdefault(group, []).append(e["uuid"])
    def courses(self, group, name, x0, x1, z0, z1, y0, y1, out, tex, inner_tex=None, inner=(), end_tex=None):
        # fileiras de tijolo de 1,5 px (vao de 0,5) de y0 ate y1; "out" = lados que saltam 0,3 px para fora
        k = 0; y = y0
        while y < y1 - 0.01:
            top = min(y + 1.5, y1)
            # lado de fora salta 0,3; lado de dentro da boca 0,15 (para nao ficar no mesmo plano do miolo)
            ex = lambda sd: 0.3 if sd in out else (0.15 if sd in inner else 0)
            fx0 = x0 - ex("w"); fx1 = x1 + ex("e"); fz0 = z0 - ex("n"); fz1 = z1 + ex("s")
            v0 = (k % 8) * 2; v1 = v0 + (top - y)
            faces = {}; uvs = {}
            for f, side, (a, b) in (("north", "n", (fx0, fx1)), ("south", "s", (fx0, fx1)), ("west", "w", (fz0, fz1)), ("east", "e", (fz0, fz1))):
                faces[f] = (inner_tex if side in inner and inner_tex else tex)
                uvs[f] = [round(a % 16, 3), v0, round(a % 16 + (b - a), 3), round(v1, 3)] if (b - a) <= 16 else [0, v0, 16, round(v1, 3)]
                if uvs[f][2] > 16: uvs[f] = [round(16 - (b - a), 3), v0, 16, round(v1, 3)]
            faces["up"] = end_tex or tex; faces["down"] = end_tex or tex   # end_tex: textura propria da ponta (buraco da fumaca)
            self.box(group, f"{name}_{k + 1}", [fx0, y, fz0], [fx1, top, fz1], faces, uvs=uvs)
            y += 2; k += 1
    def save(self):
        textures = []
        for i, tn in enumerate(self.tex):
            im = T[tn]; b = io.BytesIO(); im.save(b, "PNG")
            textures.append({"name": tn + ".png", "path": "", "folder": "block", "namespace": "binoschristmas", "id": str(i),
                             "width": im.width, "height": im.height, "uv_width": 16, "uv_height": 16 if tn != "fireplace_flame" else 16,
                             "particle": i == 0, "render_mode": "default", "render_sides": "auto",
                             "frame_time": 2 if tn == "fireplace_flame" else 1, "visible": True, "internal": True, "saved": True,
                             "uuid": U(), "source": "data:image/png;base64," + base64.b64encode(b.getvalue()).decode()})
        gl, outl = [], []
        for g, ids in self.groups.items():
            u = U(); gl.append({"name": g, "uuid": u, "export": True, "locked": False, "origin": [8, 8, 8], "rotation": [0, 0, 0],
                                "color": 0, "visibility": True, "isOpen": False, "children": []})
            outl.append({"uuid": u, "isOpen": False, "children": ids})
        m = {"meta": {"format_version": "5.0", "model_format": "java_block", "box_uv": False}, "name": self.name, "parent": "",
             "ambientocclusion": True, "front_gui_light": False, "visible_box": [1, 1, 0], "resolution": {"width": 16, "height": 16},
             "elements": self.els, "groups": gl, "outliner": outl, "textures": textures,
             "display": {"gui": {"rotation": [30, 225, 0], "scale": [0.6, 0.6, 0.6]},
                         "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.375, 0.375, 0.375]},
                         "firstperson_righthand": {"rotation": [0, 45, 0], "scale": [0.4, 0.4, 0.4]},
                         "ground": {"translation": [0, 3, 0], "scale": [0.25, 0.25, 0.25]}, "fixed": {"scale": [0.5, 0.5, 0.5]}}}
        json.dump(m, open(os.path.join(D, self.name + ".bbmodel"), "w"))
        print(self.name, len(self.els), "cubos")

def fireplace(lit):
    m = M("fireplace_lit" if lit else "fireplace")
    B, BS, MO, S = "fp_brick", "fp_brick_soot", "fp_mortar", "fp_soot"
    # base de pedra (sai 1,5 px para a frente)
    m.box("base", "pedra_da_base", [-0.3, 0, -1.5], [16.3, 1.5, 16.3], {"all": "fp_stone"})
    # paredes: miolo de argamassa (aparece nos vaos) + fileiras de tijolo. Boca da lareira: x 3.5..12.5, y 1.5..10, z 0..12
    m.box("paredes", "miolo_esq", [0, 1.5, 0], [3.5, 14, 12], {"all": MO, "east": S})
    m.box("paredes", "miolo_dir", [12.5, 1.5, 0], [16, 14, 12], {"all": MO, "west": S})
    m.box("paredes", "miolo_fundo", [0, 1.5, 12], [16, 14, 16], {"all": MO, "north": S})
    m.box("paredes", "miolo_verga", [3.5, 10, 0], [12.5, 14, 12], {"all": MO, "down": S})
    m.courses("paredes", "tijolo_esq", 0, 3.5, 0, 12, 1.5, 14, "wn", B, BS, inner="e")
    m.courses("paredes", "tijolo_dir", 12.5, 16, 0, 12, 1.5, 14, "en", B, BS, inner="w")
    m.courses("paredes", "tijolo_fundo", 0, 16, 12, 16, 1.5, 14, "wes", B, BS, inner="n")
    m.courses("paredes", "tijolo_verga", 3.5, 12.5, 0, 12, 9.5, 14, "n", B)
    # arco: dois tijolos em pe nos cantos de cima da boca
    m.box("paredes", "arco_esq", [3.5, 8.5, -0.3], [4.5, 10, 1], {"all": B})
    m.box("paredes", "arco_dir", [11.5, 8.5, -0.3], [12.5, 10, 1], {"all": B})
    m.box("paredes", "pedra_chave", [7, 9, -0.5], [9, 11, 1], {"all": "fp_stone"})
    # prateleira de madeira com duas mao-francesas
    m.box("prateleira", "tampo", [-1, 14, -2], [17, 15.5, 16.3], {"all": "fp_planks"})
    m.box("prateleira", "tabua_de_cima", [-0.5, 15.5, -1.5], [16.5, 16, 16], {"all": "fp_planks"})
    m.box("prateleira", "apoio_esq", [0.5, 11.5, -1.5], [2, 14, 0], {"all": "fp_planks"})
    m.box("prateleira", "apoio_dir", [14, 11.5, -1.5], [15.5, 14, 0], {"all": "fp_planks"})
    # dentro: cinza, cavaletes de ferro e toras
    m.box("dentro", "cinzas", [3.5, 1.5, 2], [12.5, 1.8, 12], {"all": "fp_ash"})
    for x in (4.5, 10.5):
        m.box("dentro", "cavalete_pe", [x, 1.5, 3], [x + 1, 3.5, 4], {"all": "fp_iron"})
        m.box("dentro", "cavalete_barra", [x, 3, 3], [x + 1, 3.5, 10], {"all": "fp_iron"})
    for i, (y, z) in enumerate(((3.5, 4.5), (3.5, 7.5), (5.5, 6))):
        m.box("dentro", f"tora_{i + 1}", [4, y, z], [12, y + 2, z + 2], {"all": "fp_bark", "east": "fp_log_end", "west": "fp_log_end"})
    if lit:
        m.box("fogo", "brasa", [4.5, 1.8, 3.5], [11.5, 2.4, 10.5], {"all": "fp_ember"}, light=15)
        m.box("fogo", "chama_1", [3.8, 2.5, 4.2], [12.2, 11.5, 4.2], {"north": "fireplace_flame", "south": "fireplace_flame"}, light=15, shade=False)
        m.box("fogo", "chama_2", [8, 3, 3.5], [8, 11, 9.5], {"east": "fireplace_flame", "west": "fireplace_flame"}, light=15, shade=False)
    m.save()

def pipe():
    # (14/12) mais fino: 8 px de miolo (antes 11,4)
    m = M("chimney_pipe")
    m.box("tubo", "miolo", [4.3, 0, 4.3], [11.7, 16, 11.7], {"north": "ch_mortar", "south": "ch_mortar", "east": "ch_mortar", "west": "ch_mortar",
                                                              "up": "ch_pipe_end", "down": "ch_pipe_end"})
    m.courses("tubo", "fileira", 4.3, 11.7, 4.3, 11.7, 0.25, 16, "nswe", "ch_brick", end_tex="ch_pipe_end")
    m.save()

def top():
    m = M("chimney_top")
    m.box("tubo", "miolo", [4.3, 0, 4.3], [11.7, 11, 11.7], {"north": "ch_mortar", "south": "ch_mortar", "east": "ch_mortar", "west": "ch_mortar"})
    m.courses("tubo", "fileira", 4.3, 11.7, 4.3, 11.7, 0.25, 10.25, "nswe", "ch_brick")
    # cinta de tijolo que vai abrindo (2 degraus) e laje de pedra com o buraco da fumaca
    m.courses("coroa", "cinta_1", 3.8, 12.2, 3.8, 12.2, 10.5, 12, "nswe", "ch_brick")
    m.courses("coroa", "cinta_2", 3.2, 12.8, 3.2, 12.8, 12, 13.5, "nswe", "ch_brick")
    for nm, fr, to in (("laje_n", [2.8, 13.5, 2.8], [13.2, 14.5, 6.25]), ("laje_s", [2.8, 13.5, 9.75], [13.2, 14.5, 13.2]),
                       ("laje_o", [2.8, 13.5, 6.25], [6.25, 14.5, 9.75]), ("laje_l", [9.75, 13.5, 6.25], [13.2, 14.5, 9.75])):
        m.box("coroa", nm, fr, to, {"all": "ch_stone"})
    m.box("coroa", "chamine_por_dentro", [6.25, 11, 6.25], [9.75, 13.6, 9.75], {"up": "ch_flue"})
    # pote de barro em cima
    for nm, fr, to in (("pote_n", [6.25, 14.5, 6.25], [9.75, 17, 7]), ("pote_s", [6.25, 14.5, 9], [9.75, 17, 9.75]),
                       ("pote_o", [6.25, 14.5, 7], [7, 17, 9]), ("pote_l", [9, 14.5, 7], [9.75, 17, 9])):
        m.box("pote", nm, fr, to, {"all": "ch_pot"})
    m.box("pote", "borda", [5.9, 17, 5.9], [10.1, 17.5, 10.1], {"north": "ch_pot", "south": "ch_pot", "east": "ch_pot", "west": "ch_pot", "down": "ch_pot"})
    m.box("pote", "borda_cima_n", [5.9, 17.5, 5.9], [10.1, 17.6, 7], {"up": "ch_pot"})
    m.box("pote", "borda_cima_s", [5.9, 17.5, 9], [10.1, 17.6, 10.1], {"up": "ch_pot"})
    m.box("pote", "borda_cima_o", [5.9, 17.5, 7], [7, 17.6, 9], {"up": "ch_pot"})
    m.box("pote", "borda_cima_l", [9, 17.5, 7], [10.1, 17.6, 9], {"up": "ch_pot"})
    m.box("pote", "fundo_escuro", [7, 14.5, 7], [9, 15, 9], {"up": "ch_flue"})
    m.save()

import sys
# (14/12) a lareira agora e a do Bino (fireplace.bbmodel; a acesa sai de make_lit.py): so roda a lareira com --lareira
if "--lareira" in sys.argv: fireplace(False); fireplace(True)
pipe()   # (15/12) o topo agora e o do Bino (chimney_top.bbmodel): nao gerar de novo
