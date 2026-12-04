# Christmas+ — onde editar a arte

Tudo aqui é rascunho meu para você refinar. Depois de editar um arquivo, **não rode mais o script que gerou ele** (ele sobrescreve).

| O quê | Arquivo para editar | Onde aparece |
|---|---|---|
| Bengala doce (item) | `christmas/src/main/resources/assets/binoschristmas/textures/item/candy_cane.png` (16x16) | inventário e na mão (segurada como espada) |
| Pisca-pisca (item) | `.../textures/item/christmas_lights.png` (16x16) | inventário |
| Fio, nó e lâmpada | `.../textures/entity/lights.png` (16x16): fio em (0-3, 0-3), nó em (4-7, 0-3), lâmpada em (8-15, 0-7). A lâmpada fica **branca/cinza**: a cor vem do código | o cabo no mundo |
| Brilho da lâmpada | `.../textures/entity/bulb_glow.png` | a aura colorida em volta de cada lâmpada acesa |
| Círculo da mira | `.../textures/misc/aim_ring.png` (da esquerda para a direita = de dentro para fora do anel) | o círculo branco no chão da habilidade |
| Ícone do efeito | `.../textures/mob_effect/gingerbread.png` (18x18) | lista de efeitos |
| Biscoito de gengibre | `tools/blockbench/christmas/gingerbread.bbmodel` (Blockbench, Modded Entity) | quem é atingido pela bola |

## Biscoito no Blockbench
1. Abra `tools/blockbench/christmas/gingerbread.bbmodel`, edite modelo e textura.
2. Mantenha os nomes dos ossos: `root` > `body` > `head`, `arm_l`, `arm_r`; `root` > `leg_l`, `leg_r` (o código mexe neles para correr e balançar os braços).
3. Exporte a textura para `christmas/src/main/resources/assets/binoschristmas/textures/entity/gingerbread.png`.
4. Gere o Java (na raiz do repo):
   `python3 tools/blockbench/bbmodel_to_java.py tools/blockbench/christmas/gingerbread.bbmodel com.bino.binoschristmas.client Gingerbread christmas/src/main/java/com/bino/binoschristmas/client`
   e apague o `GingerbreadAnimations.java` que ele cria (o biscoito anima pelo código).
5. Altura: o modelo tem 24 px (1,5 bloco). O jogo estica para a altura de cada mob.

## Cores das lâmpadas
Em `LightsKnotRenderer.PALETTE` (vermelho, verde, azul, amarelo, laranja). Jeitos de piscar em `brightness()`.
