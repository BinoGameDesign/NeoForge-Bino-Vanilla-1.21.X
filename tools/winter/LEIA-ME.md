# Inverno (Christmas+ e Natural+)

O mesmo código está nos dois mods: `christmas/.../winter/` (original) e `natural/.../winter/` (cópia).
Com os dois instalados, só o do Natural+ funciona (`WinterGate.OWNER`); o do Christmas+ se desliga sozinho.

- Mudou algo no inverno do Christmas+? Rode `python3 tools/winter/sync_winter.py` para copiar para o Natural+.
- Texturas (rascunhos, `gen_winter_art.py`; depois de editar, não rode de novo):
  - `textures/particle/snowflake_0..3.png` (8x8): flocos de neve (o jogo sorteia um por floco);
  - `textures/winter/frost_glass_0..4.png` (80x16 cada): gelo no vidro, um arquivo por estado (1 = começando, 5 = congelado). Cada arquivo tem 5 pedaços de 16x16 lado a lado: 0 = bordas e cantos de fora, 1 = meio da janela, 2 = bordas de cima e de baixo, 3 = bordas dos lados, 4 = cantinhos de dentro. O jogo corta cada pedaço em 4 quartos (8x8) e monta a janela inteira, então as bordas precisam emendar entre os pedaços;
  - `textures/winter/footprint_boot.png` / `footprint_hoof.png` (16x16): pegadas de bota e de casco (a ponta do pé é o topo da imagem);
  - `textures/winter/frost_overlay.png` (256x256): gelo nas bordas da tela quando o corpo está com frio;
  - `textures/winter/cold_icon.png` (11x11): floco do sinal de frio, acima da barra de itens.
- Sons (`sounds.json`, eventos `winter.wind` e `winter.teeth`): por enquanto sons do jogo (vento do élitro mais grave; clique bem agudo para os dentes). Para trocar por áudio próprio, coloque o `.ogg` em `sounds/winter/` e troque o `"name"`.

- A respiração usa a nuvenzinha do próprio jogo, igual às renas (não tem textura própria).
- Onda de frio (`ColdSnap`): de vez em quando a chuva vira neve em quase todos os biomas (menos os quentes). Mixins em `winter/mixin/` (`<mod>.winter.mixins.json`).
