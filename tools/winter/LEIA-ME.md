# Inverno (Christmas+ e Natural+)

O mesmo código está nos dois mods: `christmas/.../winter/` (original) e `natural/.../winter/` (cópia).
Com os dois instalados, só o do Natural+ funciona (`WinterGate.OWNER`); o do Christmas+ se desliga sozinho.

- Mudou algo no inverno do Christmas+? Rode `python3 tools/winter/sync_winter.py` para copiar para o Natural+.
- Texturas (rascunhos, `gen_winter_art.py`; depois de editar, não rode de novo):
  - `textures/particle/snowflake_0..3.png` (8x8): flocos de neve (o jogo sorteia um por floco);
  - `textures/particle/breath.png` (8x8): baforada da respiração;
  - `textures/winter/frost_glass.png` (32x32): gelo nos cantos do vidro (transparente no meio);
  - `textures/winter/footprint_boot.png` / `footprint_hoof.png` (16x16): pegadas de bota e de casco (a ponta do pé é o topo da imagem);
  - `textures/winter/frost_overlay.png` (256x256): gelo nas bordas da tela quando o corpo está com frio;
  - `textures/winter/cold_icon.png` (11x11): floco do sinal de frio, acima da barra de itens.
- Sons (`sounds.json`, eventos `winter.wind` e `winter.teeth`): por enquanto sons do jogo (vento do élitro mais grave; clique bem agudo para os dentes). Para trocar por áudio próprio, coloque o `.ogg` em `sounds/winter/` e troque o `"name"`.
