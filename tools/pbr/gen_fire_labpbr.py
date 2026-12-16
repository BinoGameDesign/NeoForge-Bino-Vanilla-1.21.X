# labPBR da lareira (15/12): o fogo e as brasas brilham pixel a pixel (mais no claro/amarelo, menos no vermelho escuro).
# Gera <textura>_s.png (+ .mcmeta igual, porque sao animadas). Rodar na raiz: python3 tools/pbr/gen_fire_labpbr.py
import shutil, os
from PIL import Image
D = 'christmas/src/main/resources/assets/binoschristmas/textures/block/'
for name, lo, hi, minlum in [('fireplace_flame', 110, 254, 0.0), ('fp_ember', 40, 230, 0.35)]:
    src = Image.open(D + name + '.png').convert('RGBA')
    out = Image.new('RGBA', src.size)
    for y in range(src.height):
        for x in range(src.width):
            r, g, b, a = src.getpixel((x, y))
            lum = (0.3 * r + 0.59 * g + 0.11 * b) / 255
            warm = r > g and r > b                      # so pixel de fogo (vermelho/laranja/amarelo) brilha
            if a < 10 or not warm or lum < minlum: em = 255   # 255 = sem brilho
            else: em = int(lo + (hi - lo) * min(1, (lum - minlum) / (1 - minlum)))
            out.putpixel((x, y), (0, 0, 0, em))          # R suavidade 0, G F0 0, B porosidade 0
    out.save(D + name + '_s.png')
    if os.path.exists(D + name + '.png.mcmeta'): shutil.copy(D + name + '.png.mcmeta', D + name + '_s.png.mcmeta')
    print(name, src.size)
