"""Modelos e texturas dos bichos do Ambient+.

    python3 tools/ambient/gen_critters.py            # nao apaga texturas ja pintadas
    python3 tools/ambient/gen_critters.py --force    # refaz todas (use se mudar o tamanho de uma peca)

Os modelos vao para critters.json (lido por client/Models.java): uma medida so, usada pelo jogo e pela pintura.
Medidas em pixels do Blockbench: x = direita, y = para BAIXO, z negativo = frente. O chao fica em y = 0.
"""
import json, math, os, random, sys
from PIL import Image

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "../../ambient/src/main/resources/assets/binosambient")
FORCE = "--force" in sys.argv


def rgb(h): return (h >> 16 & 255, h >> 8 & 255, h & 255)
def mix(a, b, k): return tuple(a[i] + (b[i] - a[i]) * k for i in range(3))


def write(img, path):
    path = os.path.join(ROOT, "textures", path)
    if os.path.exists(path) and not FORCE: return
    os.makedirs(os.path.dirname(path), exist_ok=True)
    img.save(path)


class Model:
    def __init__(self, size):
        self.size, self.parts, self.boxes, self.x, self.y, self.row = size, [], [], 0, 0, 0

    def part(self, name, parent, pivot, rot=(0, 0, 0)):
        self.parts.append({"name": name, "parent": parent, "pivot": pivot, "rot": rot, "boxes": []})

    def box(self, at, size, tag=None, same=None):
        """caixa na ultima peca; same = usa a textura de outra caixa, espelhada (lado direito)"""
        w, h, d = size
        if same is None:
            wide, high = 2 * (w + d), h + d
            if self.x + wide > self.size: self.x, self.y, self.row = 0, self.y + self.row, 0
            uv = (self.x, self.y)
            assert self.y + high <= self.size, "nao cabe na textura"
            self.x += wide
            self.row = max(self.row, high)
            self.boxes.append((tag or self.parts[-1]["name"], uv, size))
        else: uv = next(b[1] for b in self.boxes if b[0] == same)
        self.parts[-1]["boxes"].append([*uv, 1 if same else 0, *at, *size])

    def paint(self, color, seed):
        """color(peca, face, x, y, z) -> cor ou None (transparente); x, y, z de 0 a 1 dentro da caixa (y 0 = cima, z 0 = frente)"""
        img, r = Image.new("RGBA", (self.size, self.size)), random.Random(seed)
        for tag, (u, v), (w, h, d) in self.boxes:
            faces = [("top", u + d, v, w, d, lambda a, b: (a, 0, 1 - b)), ("bottom", u + d + w, v, w, d, lambda a, b: (a, 1, 1 - b)),
                     ("side", u, v + d, d, h, lambda a, b: (0, b, 1 - a)), ("front", u + d, v + d, w, h, lambda a, b: (a, b, 0)),
                     ("side", u + d + w, v + d, d, h, lambda a, b: (1, b, a)), ("back", u + 2 * d + w, v + d, w, h, lambda a, b: (1 - a, b, 1))]
            for face, px, py, pw, ph, at in faces:
                for i in range(pw):
                    for j in range(ph):
                        c = color(tag, face, *at((i + .5) / pw, (j + .5) / ph))
                        if c is None: continue
                        k = 1 + r.uniform(-0.055, 0.055)
                        img.putpixel((px + i, py + j), tuple(max(0, min(255, round(q * k))) for q in c) + (255,))
        return img

    def data(self): return {"size": self.size, "parts": self.parts}


# ---------------------------------------------------------------- passaros
def bird(body, head, beak, tail, wing, leg, neck=0, neck_wide=1):
    """pecas: body (tail, foldL/R = asa fechada, wingL/R + tipL/R = asa aberta, neck > head > beak), legL/R"""
    (w, h, l), (hw, hh, hl), (bw, bh, bl), (tw, tl), (inner, outer, chord) = body, head, beak, tail, wing
    m = Model(64)
    m.part("body", "", (0, -leg - h / 2, 0));                       m.box((-w / 2, -h / 2, -l / 2), body)
    m.part("tail", "body", (0, -h / 2 + 0.6, l / 2 - 0.5));         m.box((-tw / 2, 0, 0), (tw, 1, tl))
    m.part("foldL", "body", (w / 2 - 0.3, -h / 2 + 0.1, -l / 2 + 1)); m.box((0, 0, 0), (1, max(2, h - 1), l), "fold")
    m.part("foldR", "body", (-w / 2 + 0.3, -h / 2 + 0.1, -l / 2 + 1)); m.box((-1, 0, 0), (1, max(2, h - 1), l), same="fold")
    m.part("wingL", "body", (w / 2 - 0.2, -h / 2 + 0.8, -l / 2 + 0.6)); m.box((0, 0, 0), (inner, 0, chord), "wing")
    m.part("tipL", "wingL", (inner, 0, 0));                         m.box((0, 0, 0), (outer, 0, chord), "tip")
    m.part("wingR", "body", (-w / 2 + 0.2, -h / 2 + 0.8, -l / 2 + 0.6)); m.box((-inner, 0, 0), (inner, 0, chord), same="wing")
    m.part("tipR", "wingR", (-inner, 0, 0));                        m.box((-outer, 0, 0), (outer, 0, chord), same="tip")
    m.part("neck", "body", (0, -h / 2 + 1, -l / 2 + (0.8 if not neck else 1)))
    if neck: m.box((-neck_wide / 2, -neck, -neck_wide / 2), (neck_wide, neck, neck_wide))
    m.part("head", "neck", (0, -neck, 0));                          m.box((-hw / 2, -hh + 1, -hl + 1), head)
    m.box((-bw / 2, -hh / 2 + 1 - bh / 2 + 0.3, -hl + 1 - bl), beak, "beak")
    gap = max(0.8, w / 2 - 1)
    m.part("legL", "", (gap, -leg, 0.5));  m.box((-0.5, 0, -0.5), (1, leg, 1), "leg"); m.box((-0.5, leg - 0.05, -2), (1, 0, 2), "foot")
    m.part("legR", "", (-gap, -leg, 0.5)); m.box((-0.5, 0, -0.5), (1, leg, 1), same="leg"); m.box((-0.5, leg - 0.05, -2), (1, 0, 2), same="foot")
    m.wing = inner / (inner + outer)
    return m


# formato da asa aberta: quanto da largura existe em cada ponto (s: 0 = ombro, 1 = ponta)
def round_wing(s, z): return z < (1 if s < .45 else 1 - (s - .45) * 1.1)
def pointed_wing(s, z): return (s - .35) * .45 * (s > .35) < z < 1 - s * .75
def finger_wing(s, z, rows): return z < 1 - max(0, s - .7) * .5 and not (s > .78 and int(z * rows) % 2 == 1)


def plumage(m, back, belly, wing, flight, beak, leg, shape="round", head=None, face=None, throat=None, bar=None, tail=None, tail_tip=None, eye=0x101010,
            belly_from=.55, rows=6, cap=None, under=None, eye_z=.45, extra=None):
    C = {k: rgb(v) for k, v in dict(back=back, belly=belly, wing=wing, flight=flight, beak=beak, leg=leg, head=head if head is not None else back,
                                    tail=tail if tail is not None else flight, eye=eye).items()}
    opt = lambda v: None if v is None else rgb(v)
    face, throat, bar, tail_tip, cap, under = map(opt, (face, throat, bar, tail_tip, cap, under))

    def color(tag, f, x, y, z):
        if extra:
            c = extra(tag, f, x, y, z)
            if c is not None: return rgb(c)
        if tag == "body":
            if f == "bottom" or y > belly_from: return mix(C["belly"], (0, 0, 0), .10 if f == "bottom" else 0)
            return mix(C["back"], C["belly"], max(0, y - belly_from + .25)) if f != "top" else mix(C["back"], (255, 255, 255), .05)
        if tag == "neck": return C["head"]
        if tag == "head":
            if f == "side" and abs(z - eye_z) < .5 / 3 and .2 < y < .55: return C["eye"]
            if cap and (f == "top" or y < .3): return cap
            if throat and (f == "bottom" or y > .66): return throat
            if face and (f == "side" or f == "front") and y > .3: return face
            return C["head"]
        if tag == "beak": return mix(C["beak"], (0, 0, 0), .18 if f == "bottom" or y > .6 else 0)
        if tag in ("leg", "foot"): return C["leg"]
        if tag == "tail":
            if tail_tip and z > .75: return tail_tip
            return mix(C["tail"], (0, 0, 0), .12 * (int(x * 6) % 2))
        if tag == "fold":
            if bar and .30 < z < .48: return bar
            return mix(C["wing"], C["flight"], min(1, max(0, z * 1.5 - .35) + (.25 if y > .7 else 0)))
        s = x * m.wing if tag == "wing" else m.wing + x * (1 - m.wing)
        if not {"round": lambda: round_wing(s, z), "pointed": lambda: pointed_wing(s, z), "finger": lambda: finger_wing(s, z, rows)}[shape](): return None
        if f == "bottom" and under: return mix(under, C["flight"], max(0, s - .7) * 2.5 if z < .8 else .7)
        if bar and .34 < z < .55 and s < .7: return bar
        c = mix(C["wing"], C["flight"], min(1, max(0, (z - .3) * 1.6) + max(0, s - .6)))
        return mix(c, (0, 0, 0), .10 * (int(s * 16) % 2) * (z > .4))
    return color


SONG = dict(body=(3, 3, 5), head=(3, 3, 3), beak=(1, 1, 1), tail=(2, 4), wing=(3, 4, 4), leg=2)
BIRDS = {
    "sparrow":   (SONG, dict(back=0x8A6238, belly=0xCFC4B2, wing=0x94643A, flight=0x4C3826, beak=0x3A332C, leg=0xB98A6A, cap=0x7C7266, face=0xD8D2C6, throat=0x2A2420, bar=0xE8DFCF)),
    "robin":     ({**SONG, "body": (4, 4, 6), "wing": (4, 4, 5), "tail": (2, 5), "beak": (1, 1, 2)},
                  dict(back=0x5B5147, belly=0xD9702B, wing=0x5F554A, flight=0x3B342E, beak=0xE7B53C, leg=0x7A5A44, head=0x3A3430, throat=0xE9E2D6, belly_from=.4)),
    "thrush":    ({**SONG, "body": (4, 4, 6), "wing": (4, 4, 5), "tail": (2, 5), "beak": (1, 1, 2)},
                  dict(back=0x4F6478, belly=0xE58A33, wing=0x3F4C5A, flight=0x2C353F, beak=0x2B2B2B, leg=0xC79A66, head=0x44586B, bar=0xE58A33, throat=0xE58A33, belly_from=.4,
                       extra=lambda t, f, x, y, z: 0xE58A33 if t == "head" and f == "side" and y < .3 and z > .4 else 0x23282E if t == "body" and f == "front" and .3 < y < .6 else None)),
    "chickadee": ({**SONG, "body": (3, 3, 4), "tail": (1, 4)},
                  dict(back=0x8D9490, belly=0xE9DCC3, wing=0x6E7678, flight=0x474D50, beak=0x1C1C1C, leg=0x4A5258, cap=0x17171A, face=0xF6F6F2, throat=0x17171A, bar=0xDADFDF)),
    "jay":       ({**SONG, "body": (4, 4, 6), "head": (3, 4, 4), "wing": (4, 5, 5), "tail": (3, 7), "beak": (1, 1, 2)},
                  dict(back=0x3C72C4, belly=0xDDE4EA, wing=0x2F6BD0, flight=0x1C3C86, beak=0x1E1E20, leg=0x2A2A2E, cap=0x2C63C8, face=0xEFF3F6, bar=0xF2F6FA, tail=0x2A5FC0, tail_tip=0xF2F6FA)),
    "swallow":   ({**SONG, "body": (3, 3, 5), "head": (3, 2, 3), "wing": (4, 7, 4), "tail": (3, 5), "leg": 1},
                  dict(back=0x1F3A78, belly=0xF1E3D0, wing=0x1C2F62, flight=0x15203E, beak=0x15151A, leg=0x3A3230, throat=0xB5532A, shape="pointed")),
    "crow":      (dict(body=(4, 4, 8), head=(4, 4, 4), beak=(1, 2, 3), tail=(4, 5), wing=(6, 7, 7), leg=3),
                  dict(back=0x1D1E26, belly=0x17181E, wing=0x20222E, flight=0x101117, beak=0x15151A, leg=0x15151A, shape="finger", eye=0x5A4632, rows=7)),
    "gull":      (dict(body=(4, 4, 8), head=(3, 3, 4), beak=(1, 1, 3), tail=(3, 3), wing=(7, 9, 5), leg=3),
                  dict(back=0xAAB6C2, belly=0xF8FAFA, wing=0xA8B4C0, flight=0xD6DDE3, beak=0xF1B434, leg=0xE8A46A, head=0xF8FAFA, tail=0xF8FAFA, under=0xF2F5F7, shape="pointed", belly_from=.3,
                       extra=lambda t, f, x, y, z: 0x1B1D22 if t == "tip" and x > .68 else 0xD0432E if t == "beak" and f != "top" and z < .3 and y > .5 else None)),
    "owl":       (dict(body=(6, 6, 7), head=(6, 5, 5), beak=(1, 1, 1), tail=(4, 3), wing=(6, 6, 8), leg=2),
                  dict(back=0x7B705F, belly=0xC9BDA6, wing=0x74685A, flight=0x4D4438, beak=0xD9A93A, leg=0xB9A88C, head=0x857965, shape="finger", rows=8, under=0xCBBFA8, eye_z=9,
                       extra=lambda t, f, x, y, z: (0xF2C53A if abs(abs(x - .5) - .25) < .09 and .3 < y < .5 else 0x2A241E if abs(abs(x - .5) - .25) < .09 and .5 < y < .7 else
                                                    0xD8CDB6 if y < .85 else 0x6A5F50) if t == "head" and f == "front" else
                                                   0x5A5044 if t in ("body", "fold", "wing", "tip") and (int(z * 7) + int(y * 6)) % 3 == 0 and f != "bottom" and (t != "wing" and t != "tip") else None)),
    "macaw":     (dict(body=(4, 4, 8), head=(4, 4, 4), beak=(2, 3, 2), tail=(2, 11), wing=(6, 6, 6), leg=2),
                  dict(back=0xD3222A, belly=0xC81F28, wing=0xD3222A, flight=0x1F55C4, beak=0xEDE3CC, leg=0x4A4644, face=0xF5EFE6, bar=0xF4C22B, tail=0xCE2028, tail_tip=0x2A5FC8, shape="finger")),
    "macaw_blue": (None, dict(back=0x1F7FD0, belly=0xF6B71E, wing=0x1E78CC, flight=0x15499C, beak=0x1C1C1E, leg=0x3A3836, face=0xF7F5EE, cap=0x3E9A56, throat=0x202022, under=0xF0B428, tail=0x1C6CC0, shape="finger", belly_from=.45)),
    "toucan":    (dict(body=(4, 4, 7), head=(4, 4, 4), beak=(2, 3, 7), tail=(3, 5), wing=(5, 5, 6), leg=2),
                  dict(back=0x16161A, belly=0x1A1A1E, wing=0x17171C, flight=0x0E0E12, beak=0xF28A1E, leg=0x4C7FB0, throat=0xFBF8EE, face=0xFBF8EE, cap=0x16161A, shape="finger", eye=0x1C4FA8,
                       extra=lambda t, f, x, y, z: 0x121214 if t == "beak" and (z < .15 or z > .9) else 0xF9B233 if t == "beak" and y < .3 else 0xC8262C if t == "tail" and f == "bottom" and z < .4 else None)),
    "vulture":   (dict(body=(6, 5, 10), head=(3, 3, 4), beak=(1, 2, 2), tail=(5, 5), wing=(10, 11, 9), leg=4),
                  dict(back=0x2C2420, belly=0x2A221E, wing=0x33291F, flight=0x1C1714, beak=0xE9DCC4, leg=0xC9B4A2, head=0xB5483E, shape="finger", rows=9, under=0x4A4038,
                       extra=lambda t, f, x, y, z: 0xA29A90 if t in ("wing", "tip") and f == "bottom" and z > .45 and not finger_gap(t, x, z) else None)),
    "eagle":     (dict(body=(6, 5, 10), head=(4, 4, 5), beak=(1, 2, 3), tail=(5, 6), wing=(10, 11, 8), leg=3),
                  dict(back=0x4E3622, belly=0x46301E, wing=0x55391F, flight=0x2B1E14, beak=0x3B3730, leg=0xE8B838, head=0x9A6B30, cap=0xB07F3C, shape="finger", rows=8, eye_z=.3, tail=0x5A4228, tail_tip=0x2B1E14, under=0x5B432B)),
    "egret":     (dict(body=(4, 4, 7), head=(2, 2, 3), beak=(1, 1, 4), tail=(2, 2), wing=(6, 6, 6), leg=8, neck=7),
                  dict(back=0xFAFBFB, belly=0xF2F5F6, wing=0xFBFCFC, flight=0xE6ECEF, beak=0xEDB52E, leg=0x26262A, head=0xFAFBFB, tail=0xF2F5F6)),
    "crane":     (dict(body=(4, 5, 8), head=(2, 2, 3), beak=(1, 1, 4), tail=(3, 3), wing=(8, 9, 7), leg=8, neck=7),
                  dict(back=0x9AA0A6, belly=0xB0B4B6, wing=0x9EA4A9, flight=0x4A4E54, beak=0x4B4A44, leg=0x2A2B2E, head=0xA9ADB0, cap=0xC23A30, face=0xF0F0EC, shape="finger", rows=7)),
}


def finger_gap(tag, x, z):
    s = x * 10 / 21 if tag == "wing" else 10 / 21 + x * 11 / 21
    return not finger_wing(s, z, 9)


models = {}
for name, (shape, paint) in BIRDS.items():
    if shape: models[name] = bird(**shape)
    m = models["macaw" if shape is None else name]
    img = m.paint(plumage(m, **paint), name)
    if name == "swallow":   # cauda em forquilha
        u, v = next(b[1] for b in m.boxes if b[0] == "tail")
        for face in (0, 1):
            for j in range(3): img.putpixel((u + 5 + face * 3 + 1, v + j), (0, 0, 0, 0))
    write(img, f"critter/{name}.png")

# ---------------------------------------------------------------- insetos
m = Model(32)
m.part("body", "", (0, 0, 0));        m.box((-0.5, -0.5, -2.5), (1, 1, 5))
m.part("wingL", "body", (0.3, -0.4, -2.5)); m.box((0, 0, 0), (7, 0, 8), "wing")
m.part("wingR", "body", (-0.3, -0.4, -2.5)); m.box((-7, 0, 0), (7, 0, 8), same="wing")
models["butterfly"] = m


def butterfly(top, edge, under=None, spot=None, body=0x241C18, vein=None, tails=False):
    def color(tag, f, x, y, z):
        if tag == "body": return rgb(body)
        X, Z = x * 7, z * 8
        fore = Z < 4.6 and X < 7 - max(0, Z - 1.5) * .7 and Z > max(0, (3 - X)) * .35 - .2   # asa da frente, mais comprida
        hind = Z >= 3.6 and (X - 1.6) ** 2 / 11 + (Z - 5.2) ** 2 / 7.5 < 1
        tail = tails and 2 <= X < 3 and Z > 6.5
        if not (fore or hind or tail): return None
        rim = fore and (X > 5.4 - max(0, Z - 1.5) * .7 or Z < .9) or hind and (X - 1.6) ** 2 / 11 + (Z - 5.2) ** 2 / 7.5 > .55 or tail
        base = under if f == "bottom" and under is not None else top
        if rim: return rgb(spot) if spot is not None and (int(X) + int(Z)) % 3 == 0 else rgb(edge)
        if vein is not None and (int(X * 1.01) + 2 * int(Z)) % 5 == 0: return rgb(vein)
        return mix(rgb(base), rgb(edge), .06 * X)
    return color


for name, look in {
    "monarch": dict(top=0xF08A24, edge=0x1C1412, spot=0xF6F2E6, vein=0x3A2014, under=0xF2B062),
    "morpho": dict(top=0x2A8CF4, edge=0x0C1430, under=0x7A5A3C, spot=None),
    "sulphur": dict(top=0xF6DE4C, edge=0xD8A62A, under=0xF4EA9A),
    "white": dict(top=0xF7F7F2, edge=0xB9BCB4, under=0xEDEFD2),
    "swallowtail": dict(top=0xF4D84A, edge=0x191714, spot=0x3E78D0, vein=0x191714, tails=True),
    "violet": dict(top=0xC48CF0, edge=0x5E3A9C, under=0xE4C8F4, spot=0xF8E8FC),
    "moth": dict(top=0xBFAE90, edge=0x7C6B52, under=0xCFC2A8, spot=0x5C4C3A, vein=0x9C8A6C, body=0x9C8C72),
}.items(): write(m.paint(butterfly(**look), name), f"critter/butterfly_{name}.png")

m = Model(32)
m.part("body", "", (0, 0, 0))
m.box((-1, -1, -3), (2, 2, 3), "thorax"); m.box((-0.5, -0.8, 0), (1, 1, 8), "tail"); m.box((-1, -1.2, -4.6), (2, 2, 1), "head")
for n, z in (("front", -2.6), ("back", -0.8)):
    m.part("wingL_" + n, "body", (0.6, -1, z)); m.box((0, 0, 0), (8, 0, 2), "wing") if n == "front" else m.box((0, 0, 0), (8, 0, 2), "wing2")
    m.part("wingR_" + n, "body", (-0.6, -1, z)); m.box((-8, 0, 0), (8, 0, 2), same="wing" if n == "front" else "wing2")
models["dragonfly"] = m


def dragonfly(main, dark, eye):
    def color(tag, f, x, y, z):
        if tag.startswith("wing"):   # asa quase transparente: so as nervuras e a mancha da ponta
            if x > .8 and z < .5: return rgb(0x33302A) if x < .93 else rgb(0xCFE3EA)
            return rgb(0xCFE3EA) if z < .5 or int(x * 8) % 3 == 0 else None
        if tag == "head": return rgb(eye)
        return mix(rgb(main), rgb(dark), 1 if tag == "tail" and int(z * 8) % 3 == 2 else .35 if f == "bottom" else 0)
    return color


for name, look in {"blue": (0x2C8CE8, 0x14305C, 0x3AC0E0), "red": (0xD83A2C, 0x6A1814, 0x8C2018), "green": (0x58B048, 0x20402A, 0x9AD84A)}.items():
    write(m.paint(dragonfly(*look), name), f"critter/dragonfly_{name}.png")

# ---------------------------------------------------------------- bichinhos que andam no chao, na parede e no teto
def sided(x, side): return x if side == "L" else -x

m = Model(64)   # aranha: perna = coxa que sobe + ponta que desce ate o chao; thread = o fio de quem desce do teto
m.part("body", "", (0, -3, 0));      m.box((-1.5, -1, -3), (3, 2, 3), "chest")
m.part("back", "body", (0, -.5, 0)); m.box((-2, -2, 0), (4, 3, 5))
for side in "LR":
    for i, turn in enumerate((.75, .28, -.28, -.75)):
        first, x0 = side == "L" and i == 0, lambda n: 0 if side == "L" else -n
        m.part(f"leg{side}{i}", "body", (sided(1.3, side), 0, -2.5 + i * .8), (0, sided(turn, side), sided(-.7, side)))
        m.box((x0(4), -.5, -.5), (4, 1, 1), "leg") if first else m.box((x0(4), -.5, -.5), (4, 1, 1), same="leg")
        m.part(f"tip{side}{i}", f"leg{side}{i}", (sided(4, side), 0, 0), (0, 0, sided(1.9, side)))
        m.box((x0(6), -.5, -.5), (6, 1, 1), "tip") if first else m.box((x0(6), -.5, -.5), (6, 1, 1), same="tip")
m.part("thread", "", (0, -3, 4)); m.box((-.5, 0, 0), (1, 0, 16)); m.box((0, -.5, 0), (0, 1, 16), "thread2")
models["spider"] = m


def spider(main, dark, mark, eyes):
    def color(tag, f, x, y, z):
        if tag.startswith("thread"): return rgb(0xDDE2E4)
        if tag in ("leg", "tip"): return rgb(dark) if int(x * (4 if tag == "leg" else 6)) % 3 == 2 else rgb(main)
        if tag == "chest": return rgb(eyes) if f == "front" and y < .5 and abs(x - .5) > .2 else mix(rgb(main), rgb(dark), .3 if f == "top" and abs(x - .5) < .2 else 0)
        if f == "top" and abs(x - .5) < .26 and int(z * 5) % 2 == 1: return rgb(mark)
        return mix(rgb(main), rgb(dark), .8 if f == "bottom" else .5 * y)
    return color


for name, look in {"brown": (0x6B5138, 0x3A2A1C, 0xB79A6C, 0x0E0C0C), "black": (0x2A272C, 0x141216, 0xA8261E, 0x6E1A16), "pale": (0xB9A88C, 0x7E6C54, 0xE2D6BE, 0x2A2020)}.items():
    write(m.paint(spider(*look), name), f"critter/spider_{name}.png")

m = Model(32)   # besouro e joaninha
m.part("body", "", (0, -2, 0));     m.box((-2, -1.5, -1), (4, 3, 5))
m.part("head", "body", (0, .2, -1)); m.box((-1.5, -1, -2), (3, 2, 2))
for side in "LR":
    for i, turn in enumerate((.6, 0, -.6)):
        m.part(f"leg{side}{i}", "body", (sided(1.6, side), .8, -.4 + i * 1.7), (0, sided(turn, side), sided(.35, side)))
        at = (0 if side == "L" else -3, -.5, -.5)
        m.box(at, (3, 1, 1), "leg") if side == "L" and i == 0 else m.box(at, (3, 1, 1), same="leg")
models["beetle"] = m


def beetle(shell, dark, shine=None, dots=None):
    def color(tag, f, x, y, z):
        if tag == "leg": return rgb(dark)
        if tag == "head": return rgb(0xF2EFE6) if dots is not None and f == "side" and y < .5 and z > .5 else rgb(dark)
        if f == "bottom" or y > .8: return rgb(dark)
        if f == "top" and .5 < z < .9 and shine is not None and x < .5: return rgb(shine)
        if dots is not None and (f == "top" and (int(x * 4), int(z * 5)) in ((0, 1), (3, 1), (0, 3), (3, 3), (1, 0), (2, 0)) or f == "side" and int(z * 5) == 2 and y < .5): return rgb(dots)
        return mix(rgb(shell), rgb(dark), .35 * y + (.35 if f == "top" and .25 < x < .5 else 0))
    return color


for name, look in {"black": (0x2C2A33, 0x121116, 0x5C6078), "green": (0x2E8C4A, 0x12261C, 0x9BE08A), "ladybug": (0xD0281E, 0x16120F, 0xEE6A50, 0x16120F)}.items():
    write(m.paint(beetle(*look), name), f"critter/beetle_{name}.png")

m = Model(32)   # centopeia: cada anel e' filho do anterior, entao a onda corre pelo corpo
for i in range(7):
    m.part(f"seg{i}", f"seg{i - 1}" if i else "", (0, 0, 3) if i else (0, -1.2, -10))
    if i < 2: m.box((-1.5, -1, 0), (3, 2, 3), "ring" if i else "head"); m.box((-4.5, .8, 0), (9, 0, 3), "legs" if i else "horns")
    else: m.box((-1.5, -1, 0), (3, 2, 3), same="ring"); m.box((-4.5, .8, 0), (9, 0, 3), same="legs")
models["centipede"] = m


def centipede(tag, f, x, y, z):
    if tag in ("legs", "horns"): return rgb(0xD9A03C) if int(z * 3) == 1 else None
    if tag == "head": return rgb(0x101010) if f == "front" and y < .5 and abs(x - .5) > .2 else rgb(0xA8401E)
    return mix(rgb(0x5A2A1C), rgb(0x24100C), .9 if z > .66 or f == "bottom" else .4 * y)


write(m.paint(centipede, "centipede"), "critter/centipede.png")

m = Model(32)   # gafanhoto: coxa para cima e para tras, canela de volta ao chao
m.part("body", "", (0, -2.5, 0)); m.box((-1, -1, -3), (2, 2, 7))
m.box((.8, .5, -2.5), (1, 2, 1), "arm"); m.box((-1.8, .5, -2.5), (1, 2, 1), same="arm"); m.box((.8, .5, -.5), (1, 2, 1), same="arm"); m.box((-1.8, .5, -.5), (1, 2, 1), same="arm")
m.part("head", "body", (0, -.3, -3)); m.box((-1, -1, -2), (2, 2, 2)); m.box((-1, -1.1, -6), (2, 0, 4), "antenna")
for side in "LR":
    m.part("thigh" + side, "body", (sided(1.4, side), 0, .5), (.7, 0, 0)); m.box((-.5, -.5, 0), (1, 1, 5), "thigh") if side == "L" else m.box((-.5, -.5, 0), (1, 1, 5), same="thigh")
    m.part("shin" + side, "thigh" + side, (0, 0, 4.6), (-1.9, 0, 0));       m.box((-.5, -.5, 0), (1, 1, 6), "shin") if side == "L" else m.box((-.5, -.5, 0), (1, 1, 6), same="shin")
models["grasshopper"] = m


def grasshopper(main, dark, light):
    def color(tag, f, x, y, z):
        if tag == "antenna": return rgb(dark)
        if tag == "head" and f == "side" and y < .5 and z < .5: return rgb(0x1A1410)
        if tag in ("shin", "arm"): return rgb(dark) if z > .8 else mix(rgb(main), rgb(dark), .4)
        if tag == "body" and f == "side" and y < .5: return rgb(light)
        return mix(rgb(main), rgb(dark), .5 if f == "bottom" or tag == "body" and f == "top" and int(z * 7) % 3 == 2 else 0)
    return color


for name, look in {"green": (0x6FA83A, 0x3E5E22, 0xA6CC5C), "brown": (0x9A7A48, 0x5A4428, 0xC8AA70)}.items():
    write(m.paint(grasshopper(*look), name), f"critter/grasshopper_{name}.png")

# ---------------------------------------------------------------- peixes
m = Model(32)
m.part("body", "", (0, 0, 0)); m.box((-1, -2, -4), (2, 4, 7)); m.box((0, -3.5, -1.5), (0, 2, 3), "fin")
m.part("tail", "body", (0, 0, 3)); m.box((0, -2, 0), (0, 4, 3), "tail")
models["fish"] = m


def fish(back, side, belly, fin, band=None):
    def color(tag, f, x, y, z):
        if tag == "tail": return None if z > .6 and .25 < y < .75 else rgb(fin)
        if tag == "fin": return None if y < .5 and z < .34 else rgb(fin)
        if f == "side" and z < .3 and .2 < y < .5 and z > .12: return rgb(0x101014)
        if f == "front" and (y < .2 or y > .8): return rgb(belly if y > .5 else back)
        if band is not None and .38 < z < .55: return rgb(band)
        return rgb(back) if f == "top" or y < .25 else rgb(belly) if f == "bottom" or y > .75 else rgb(side)
    return color


for name, look in {"silver": (0x4E6A7C, 0xB9CBD4, 0xEEF4F4, 0x7C94A0), "salmon": (0x5C6A58, 0xD07A6A, 0xE8D8CC, 0x8C5A50),
                   "tropical": (0xF07818, 0xF8902A, 0xFBB45A, 0x2A2420, 0xFAF6EC)}.items():
    write(m.paint(fish(*look), name), f"critter/fish_{name}.png")

# ---------------------------------------------------------------- arbusto seco que rola
m = Model(64)
m.part("body", "", (0, 0, 0)); m.box((-6, -6, -6), (12, 12, 12), "out")
m.part("core", "body", (0, 0, 0), (0.6, 0.8, 0.3)); m.box((-4, -4, -4), (8, 8, 8), "in")
models["tumbleweed"] = m
img, r = Image.new("RGBA", (64, 64)), random.Random(7)
for tag, (u, v), (w, h, d) in m.boxes:   # galhos finos: linhas curvas que atravessam cada face
    for fx, fy in ((u + d, v), (u + d + w, v), (u, v + d), (u + d, v + d), (u + d + w, v + d), (u + 2 * d + w, v + d)):
        for _ in range(w):
            x, y, a = r.uniform(0, w), r.uniform(0, h), r.uniform(0, 6.28)
            tone = r.choice([0xA88452, 0x8E6C40, 0xC09C66, 0x745634])
            for _ in range(w):
                i, j = int(x), int(y)
                corner = min(i, w - 1 - i) + min(j, h - 1 - j)
                if 0 <= i < w and 0 <= j < h and corner > w / 6: img.putpixel((fx + i, fy + j), rgb(tone) + (255,))   # sem os cantos: fica redondo
                x += math.cos(a); y += math.sin(a); a += r.uniform(-.5, .5)
write(img, "critter/tumbleweed.png")

os.makedirs(ROOT, exist_ok=True)
json.dump({k: v.data() for k, v in models.items()}, open(os.path.join(ROOT, "critters.json"), "w"), separators=(",", ":"))


# ---------------------------------------------------------------- particulas e pegadas
def sprite(path, n, alpha, color=(255, 255, 255)):
    img = Image.new("RGBA", (n, n))
    for i in range(n):
        for j in range(n):
            a = alpha((i + .5) / n * 2 - 1, (j + .5) / n * 2 - 1)
            if a > .02: img.putpixel((i, j), color + (round(min(1, a) * 255),))
    write(img, path)


sprite("particle/glow.png", 32, lambda x, y: max(0, 1 - math.hypot(x, y)) ** 2.6 * .75 + (math.hypot(x, y) < .13))
for k in range(4):   # anel na agua, abrindo
    R = .25 + k * .2
    sprite(f"particle/ring_{k}.png", 32, lambda x, y: max(0, 1 - abs(math.hypot(x, y) - R) / .09) * (.8 - k * .15) + (max(0, 1 - abs(math.hypot(x, y) - R * .5) / .07) * .4 if k else 0))
r = random.Random(3)
sprite("particle/dust.png", 16, lambda x, y: max(0, 1 - math.hypot(x, y * 2.4)) ** 1.3 * r.uniform(.5, 1))
LEAF = [lambda x, y: x * x / .30 + y * y / .85 < 1, lambda x, y: (x + y * .3) ** 2 / .16 + y * y / .8 < 1, lambda x, y: abs(x) + abs(y) * .7 < .7 + .25 * math.sin(y * 9)]
for k, inside in enumerate(LEAF):   # cinza: a cor vem da folha de verdade
    img = Image.new("RGBA", (16, 16))
    for i in range(16):
        for j in range(16):
            x, y = (i + .5) / 8 - 1, (j + .5) / 8 - 1
            if inside(x, y): img.putpixel((i, j), ((150,) * 3 if abs(x) < .1 else (205 + (i * 7 + j * 5) % 40,) * 3) + (255,))
    write(img, f"particle/leaf_{k}.png")

# pegadas: a frente aponta para cima da imagem; o alfa e' a fundura
sprite("block/print_boot.png", 16, lambda x, y: .85 * (x * x / .20 + (y + .35) ** 2 / .30 < 1 or x * x / .13 + (y - .62) ** 2 / .09 < 1))
sprite("block/print_paw.png", 16, lambda x, y: .85 * (x * x / .16 + (y - .3) ** 2 / .14 < 1 or any((x - a) ** 2 + (y - b) ** 2 < .035 for a, b in ((-.5, -.2), (-.18, -.5), (.18, -.5), (.5, -.2)))))
sprite("block/print_bird.png", 16, lambda x, y: .85 * (y < .2 and min(abs(x), abs(x - (y - .2) * .8), abs(x + (y - .2) * .8)) < .09 or abs(x) < .09 and y < .7))
sprite("block/print_hoof.png", 16, lambda x, y: .85 * (x * x / .25 + y * y / .45 < 1 and abs(x) > .08))
print(len(models), "modelos")
