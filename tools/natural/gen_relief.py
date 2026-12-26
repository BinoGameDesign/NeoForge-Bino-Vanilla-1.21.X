#!/usr/bin/env python3
"""Relevo por bioma do Natural+: escreve o datapack embutido natural/src/main/resources/relevo.
Para mudar o relevo, mexa nos numeros daqui (alturas em blocos) e rode:  python3 tools/natural/gen_relief.py
Depois:  gradlew :natural:reliefCheck

O bioma de um lugar sai de quatro mapas do jogo (continente, erosao, vale/pico, temperatura e umidade). O relevo novo le os
mesmos mapas, entao muda junto com o bioma, sem corte na divisa. So a costa troca bioma de lugar, para a praia ser larga."""
import json, pathlib, shutil

OUT = pathlib.Path(__file__).resolve().parents[2] / 'natural/src/main/resources/relevo'
DF = 'worldgen/density_function/'

CONT, EROSION, FOLD = (f'minecraft:overworld/{n}' for n in ('continents', 'erosion', 'ridges_folded'))   # FOLD: -1 rio, 1 pico
TEMP, WET = 'binosnatural:relief/temperature', 'binosnatural:relief/humidity'


def curve(of, *points):
    """valor em cada ponto, com passagem suave entre eles; o valor pode ser outra curva"""
    return {'type': 'minecraft:spline', 'spline': inner(of, points)}

def inner(of, points):
    return {'coordinate': of, 'points': [{'location': l, 'value': inner(*v) if isinstance(v, tuple) else v, 'derivative': 0.0} for l, v in points]}

def noise(name): return {'type': 'minecraft:noise', 'noise': f'binosnatural:relief/{name}', 'xz_scale': 1.0, 'y_scale': 0.0}

def join(op, items):
    *rest, last = items
    for i in reversed(rest): last = {'type': f'minecraft:{op}', 'argument1': i, 'argument2': last}
    return last

def times(*items): return join('mul', items)   # a primeira que der zero dispensa a conta das outras
def plus(*items): return join('add', items)

def climate(name): return {'type': 'minecraft:flat_cache', 'argument': {'type': 'minecraft:shifted_noise', 'noise': f'minecraft:{name}',
    'shift_x': 'minecraft:shift_x', 'shift_y': 0.0, 'shift_z': 'minecraft:shift_z', 'xz_scale': 0.25, 'y_scale': 0.0}}


LAND = curve(CONT, (-0.1, 0.0), (-0.02, 1.0))         # a praia tem a sua propria curva
OFF_RIVER = curve(FOLD, (-0.8, 0.0), (-0.4, 1.0))     # rio tambem
MILD = curve(TEMP, (0.45, 1.0), (0.55, 0.0))
HOT = curve(TEMP, (0.48, 0.0), (0.55, 1.0))         # o jogo troca de bioma em 0.55

SANDY = curve(EROSION, (-0.3, 0.0), (-0.2, 1.0))      # costa de pedra (erosao baixa) nao e' praia

parts = {
    # serras: cristas compridas com passagens no meio
    'mountains': times(curve(EROSION, (-0.9, 0.5), (-0.6, 1.0), (-0.35, 1.0), (-0.15, 0.0)),
                       curve(CONT, (-0.05, 0.0), (0.15, 1.0)),
                       curve(FOLD, (-0.7, 0.0), (0.0, 1.0), (1.0, 0.8)),
                       curve(noise('range'), (-0.45, -12.0), (-0.16, 8.0), (0.0, 48.0), (0.16, 8.0), (0.45, -12.0))),
    # colinas: planicie e savana quase planas, floresta ondulada, selva cheia de morros
    'hills': times(curve(EROSION, (-0.3, 0.0), (-0.1, 1.0), (0.45, 1.0), (0.55, 0.0)), LAND, OFF_RIVER,
                   curve(TEMP, (-0.45, 9.0),
                         (-0.3, (WET, ((0.0, 10.0), (0.2, 20.0)))),
                         (0.05, (WET, ((-0.2, 9.0), (0.15, 22.0)))),
                         (0.35, (WET, ((0.0, 6.0), (0.2, 34.0)))),
                         (0.55, 0.0)),
                   curve(noise('hills'), (-0.35, -0.2), (0.0, 0.15), (0.35, 1.1))),
    # deserto: dunas
    'dunes': times(HOT, curve(EROSION, (-0.05, 0.0), (0.1, 1.0), (0.48, 1.0), (0.55, 0.0)), LAND, OFF_RIVER,
                   curve(noise('dunes'), (-0.5, 0.0), (-0.2, 2.0), (0.0, 15.0), (0.2, 2.0), (0.5, 0.0))),
    # badlands: mesas de topo reto e canions
    'mesas': times(HOT, curve(EROSION, (-0.8, 0.0), (-0.65, 1.0), (-0.05, 1.0), (0.08, 0.0)),
                   curve(CONT, (0.0, 0.0), (0.12, 1.0)), OFF_RIVER,
                   curve(noise('mesa'), (-0.38, 30.0), (-0.32, 12.0), (-0.1, 12.0), (-0.04, -18.0), (0.04, -18.0), (0.1, 12.0), (0.32, 12.0), (0.38, 30.0))),
    # campinas de altitude, cerejeiras e planalto da savana: um degrau alto de topo reto
    'plateaus': times(MILD, curve(EROSION, (-0.4, 0.0), (-0.34, 1.0), (-0.16, 1.0), (-0.08, 0.0)), LAND,
                      curve(FOLD, (-0.4, 0.0), (0.0, 1.0)), curve(noise('mesa'), (0.0, 0.0), (0.08, 20.0))),
    # praia: areia seca por mais tempo e raso comprido, sem o degrau do jogo na beira da agua
    'beach': times(SANDY, OFF_RIVER,
                   curve(CONT, (-0.3, 0.0), (-0.22, 4.0), (-0.185, 6.0), (-0.16, 2.0), (-0.14, 3.0), (-0.11, 2.0), (-0.05, 0.0))),
    # mar: fundo mais longe e fossas. A ilha de cogumelo (continente < -1.05) fica como esta
    'ocean': times(curve(CONT, (-1.04, 0.0), (-0.95, 1.0), (-0.55, 1.0), (-0.44, 0.2), (-0.3, 0.0)),
                   curve(noise('range'), (-0.12, -14.0), (0.0, -36.0), (0.12, -14.0))),
}

# praia larga: o mapa de continente anda mais devagar perto da costa. O jogo tira dele o bioma e a altura, entao os dois
# acompanham. A faixa da praia no jogo vai de -0.19 a -0.11
COAST = [(-0.46, -0.46, 1.0), (-0.28, -0.19, 0.25), (0.04, -0.11, 0.25), (0.25, 0.25, 1.0)]
raw = 'binosnatural:relief/raw_continents'
continents = {'type': 'minecraft:spline', 'spline': {'coordinate': raw, 'points': [{'location': a, 'value': b, 'derivative': d}
    for a, b, d in [(-1.0, -1.0, 1.0), *COAST, (1.0, 1.0, 1.0)]]}}

files = {
    'minecraft/' + DF + 'overworld/continents.json': {'type': 'minecraft:flat_cache', 'argument': continents},
    'binosnatural/' + DF + 'relief/raw_continents.json': climate('continentalness'),
    'minecraft/' + DF + 'overworld/depth.json': plus(
        {'type': 'minecraft:y_clamped_gradient', 'from_value': 1.5, 'from_y': -64, 'to_value': -1.5, 'to_y': 320},
        'minecraft:overworld/offset', 'binosnatural:relief/total'),
    'binosnatural/' + DF + 'relief/temperature.json': climate('temperature'),
    'binosnatural/' + DF + 'relief/humidity.json': climate('vegetation'),
    # 1 na conta do jogo = 128 blocos
    'binosnatural/' + DF + 'relief/total.json': {'type': 'minecraft:flat_cache', 'argument': {'type': 'minecraft:cache_2d',
        'argument': times(1 / 128, plus(*(f'binosnatural:relief/{n}' for n in parts)))}},
}
files |= {f'binosnatural/{DF}relief/{n}.json': f for n, f in parts.items()}
# tamanho do desenho: 2 elevado a -firstOctave blocos
for n, octave, amp in (('range', -9, [1.0, 0.5, 0.25]), ('hills', -7, [1.0, 0.6, 0.2]), ('dunes', -6, [1.0, 0.3]), ('mesa', -8, [1.0, 0.5, 0.2])):
    files[f'binosnatural/worldgen/noise/relief/{n}.json'] = {'firstOctave': octave, 'amplitudes': amp}

shutil.rmtree(OUT, ignore_errors=True)
for name, content in files.items():
    f = OUT / 'data' / name
    f.parent.mkdir(parents=True, exist_ok=True)
    f.write_text(json.dumps(content, indent=1) + '\n')
(OUT / 'pack.mcmeta').write_text(json.dumps({'pack': {'pack_format': 48, 'description': {'translate': 'binosnatural.relief.description'}}}, indent=1) + '\n')
