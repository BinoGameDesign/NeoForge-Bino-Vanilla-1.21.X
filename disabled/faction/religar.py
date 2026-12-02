# Religa as Faccoes (desligadas em 02/12 a pedido do Bino). Rodar na raiz do repositorio:
#   python3 disabled/faction/religar.py
# 1) devolve os arquivos desta pasta para os lugares de origem (mesmo caminho, sem o "disabled/faction/")
# 2) tira as marcas "// FACTION-OFF " do codigo (as linhas voltam a valer)
# 3) devolve os mixins das faccoes para o binosvanillaplus.mixins.json
# (a linha "// FACTION-OFF else" do BasicProviders precisa juntar com o "if" de baixo: o script faz isso)
import json, os, subprocess

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
HERE = os.path.join(ROOT, 'disabled', 'faction')
os.chdir(ROOT)
for base, _, files in os.walk(HERE):
    for f in files:
        if base == HERE and f in ('religar.py', 'LEIA-ME.md'): continue
        src = os.path.join(base, f)
        dst = os.path.relpath(src, HERE)
        os.makedirs(os.path.dirname(dst), exist_ok=True)
        subprocess.run(['git', 'mv', src, dst], check=True)
for base, _, files in os.walk('src/main/java'):
    for f in files:
        p = os.path.join(base, f)
        s = open(p, encoding='utf-8').read()
        if 'FACTION-OFF' not in s: continue
        s = s.replace('// FACTION-OFF else\n            if (', 'else if (')
        lines = [l for l in s.split('\n') if 'FACTION-OFF (02/12' not in l]
        s = '\n'.join(l.replace('// FACTION-OFF ', '', 1) for l in lines)
        open(p, 'w', encoding='utf-8').write(s)
p = 'src/main/resources/binosvanillaplus.mixins.json'
d = json.load(open(p))
for m in ['VillagerFactionPriceMixin', 'EntityFactionAllyMixin', 'VillagerBreedMixin', 'VillagerHostilesSensorMixin']:
    if m not in d['mixins']: d['mixins'].append(m)
for m in ['client.VillagerRendererMixin', 'client.VillagerProfessionLayerMixin']:
    if m not in d['client']: d['client'].append(m)
json.dump(d, open(p, 'w'), indent=4)
print('Faccoes religadas. Conferir com git diff e compilar.')
