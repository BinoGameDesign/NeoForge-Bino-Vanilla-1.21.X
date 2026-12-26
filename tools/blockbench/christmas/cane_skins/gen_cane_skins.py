# ATENCAO (21/12): as skins agora sao as do Bino (azevinho, sino, pisca-pisca). NAO rodar: apagaria o trabalho dele.
# Skins da bengala doce forjada (16/12): +4 gelo, +7 ouro com laco de azevinho, +10 estrela (verde-esmeralda e ouro).
# Recolore a textura (icone 2D e a do bbmodel 3D) pela cor de cada pixel: listra vermelha -> cor da listra,
# creme -> cor clara, contorno escuro -> escuro da skin. +7 ganha um laco; +10 ganha uma estrela na curva.
# Saidas: textures/item/candy_cane_f{4,7,10}.png, models/item/candy_cane_f*.json, bbmodel/candy_cane_3d_f*.bbmodel
# e copias dos bbmodel aqui para o Bino editar.
import json, base64, io, copy, colorsys, uuid, shutil
from PIL import Image
A = 'christmas/src/main/resources/assets/binoschristmas'
SK = {
    4: dict(stripe=(70, 165, 235), light=(225, 242, 252), dark=(20, 50, 95), sparkle=(255, 255, 255)),
    7: dict(stripe=(235, 180, 45), light=(250, 238, 215), dark=(95, 55, 10), sparkle=(255, 245, 190)),
    10: dict(stripe=(30, 170, 95), light=(250, 228, 150), dark=(10, 60, 35), sparkle=(255, 236, 120)),
}

def recolor(im, sk, seed):
    im = im.convert('RGBA'); px = im.load(); w, h = im.size
    out = Image.new('RGBA', im.size); po = out.load()
    for y in range(h):
        for x in range(w):
            r, g, b, a = px[x, y]
            if a == 0: continue
            hh, l, s = colorsys.rgb_to_hls(r / 255, g / 255, b / 255)
            if s > 0.35 and (hh < 0.06 or hh > 0.9):   # vermelho da listra
                k = min(1.25, l / 0.5); c = tuple(min(255, int(v * k)) for v in sk['stripe'])
            elif l > 0.62:   # creme
                k = l / 0.9; c = tuple(min(255, int(v * k)) for v in sk['light'])
            else:   # contorno/sombra
                k = l / 0.2 if l > 0 else 0; c = tuple(min(255, int(v * max(0.5, min(1.4, k)))) for v in sk['dark'])
            po[x, y] = c + (a,)
    # brilhinhos
    import random; rnd = random.Random(seed)
    pts = [(x, y) for y in range(h) for x in range(w) if po[x, y][3] and sum(po[x, y][:3]) > 400]
    for (x, y) in rnd.sample(pts, min(len(pts), max(2, len(pts) // 18))):
        po[x, y] = sk['sparkle'] + (255,)
    return out

# ---------------- icone 2D
icon = Image.open(f'{A}/textures/item/candy_cane.png')
for lv, sk in SK.items():
    im = recolor(icon, sk, lv)
    p = im.load()
    if lv == 7:   # laco de azevinho (verde + bolinha vermelha) na curva
        for (x, y, c) in [(6, 2, (40, 140, 60)), (7, 2, (30, 110, 50)), (8, 2, (40, 140, 60)), (7, 1, (210, 30, 40))]:
            p[x, y] = c + (255,)
    if lv == 10:  # estrela em cima da curva
        for (x, y) in [(7, 0), (6, 1), (7, 1), (8, 1), (7, 2)]:
            p[x, y] = (255, 230, 90, 255)
        p[7, 1] = (255, 255, 220, 255)
    im.save(f'{A}/textures/item/candy_cane_f{lv}.png')
    json.dump({"parent": "minecraft:item/handheld", "textures": {"layer0": f"binoschristmas:item/candy_cane_f{lv}"}},
              open(f'{A}/models/item/candy_cane_f{lv}.json', 'w'), indent=2)

# overrides no icone base (o nivel vem do predicado binoschristmas:forge = nivel/10)
base = {"parent": "minecraft:item/handheld", "textures": {"layer0": "binoschristmas:item/candy_cane"},
        "overrides": [{"predicate": {"binoschristmas:forge": lv / 10 - 0.001}, "model": f"binoschristmas:item/candy_cane_f{lv}"} for lv in (4, 7, 10)]}
json.dump(base, open(f'{A}/models/item/candy_cane.json', 'w'), indent=2)

# ---------------- 3D
src = json.load(open(f'{A}/bbmodel/candy_cane_3d.bbmodel'))
tex = Image.open(io.BytesIO(base64.b64decode(src['textures'][0]['source'].split(',')[1])))

def cube(name, frm, to, uv, rot=None, origin=None, glow=0):
    u0, v0 = uv
    e = {"name": name, "box_uv": False, "render_order": "default", "rescale": False, "locked": False, "shade": True,
         "light_emission": glow, "export": True, "scope": 0, "allow_mirror_modeling": True, "from": frm, "to": to,
         "autouv": 0, "color": 0, "inflate": 0, "origin": origin or [(frm[i] + to[i]) / 2 for i in range(3)],
         "faces": {d: {"uv": [u0, v0, u0 + 2, v0 + 2], "texture": 0} for d in ("north", "east", "south", "west", "up", "down")},
         "type": "cube", "uuid": str(uuid.uuid4())}
    if rot: e["rotation"] = rot
    return e

for lv, sk in SK.items():
    d = copy.deepcopy(src)
    t = recolor(tex, sk, lv + 100); p = t.load()
    extra = []
    if lv == 7:   # laco: duas folhas verdes e uma bolinha vermelha no alto da curva
        for (x, y, c) in [(16, 0, (40, 140, 60)), (17, 0, (40, 140, 60)), (16, 1, (30, 110, 50)), (17, 1, (30, 110, 50)),
                          (18, 0, (220, 35, 45)), (19, 0, (220, 35, 45)), (18, 1, (170, 20, 30)), (19, 1, (170, 20, 30))]:
            p[x, y] = c + (255,)
        extra += [cube("folha_1", [2.3, 18.4, 7.4], [4.3, 19.2, 8.6], (16, 0), [0, 0, 25]),
                  cube("folha_2", [3.9, 18.4, 7.4], [5.9, 19.2, 8.6], (16, 0), [0, 0, -25]),
                  cube("bolinha", [3.5, 18.6, 7.1], [4.5, 19.6, 8.9], (18, 0))]
    if lv == 10:  # estrela dourada brilhando em cima da curva
        for (x, y) in [(20, 0), (21, 0), (20, 1), (21, 1)]:
            p[x, y] = (255, 228, 90, 255)
        extra += [cube("estrela_v", [3.4, 18.2, 7.6], [4.4, 21.2, 8.4], (20, 0), glow=15),
                  cube("estrela_h", [2.4, 19.2, 7.6], [5.4, 20.2, 8.4], (20, 0), glow=15),
                  cube("estrela_d1", [3.4, 19.2, 7.7], [4.4, 20.2, 8.3], (20, 0), [0, 0, 45], [3.9, 19.7, 8], 15)]
    buf = io.BytesIO(); t.save(buf, 'PNG')
    d['textures'][0]['source'] = 'data:image/png;base64,' + base64.b64encode(buf.getvalue()).decode()
    d['textures'][0]['name'] = f'candy_cane_f{lv}_texture'
    d['name'] = f'candy_cane_3d_f{lv}'
    d['elements'] += extra
    d['outliner'][0]['children'] += [e['uuid'] for e in extra]
    out = f'{A}/bbmodel/candy_cane_3d_f{lv}.bbmodel'
    json.dump(d, open(out, 'w'))
    shutil.copy(out, f'tools/blockbench/christmas/cane_skins/candy_cane_3d_f{lv}.bbmodel')
    t.resize((256, 256), Image.NEAREST).save(f'/tmp/cane3d_f{lv}.png')
print('ok')
