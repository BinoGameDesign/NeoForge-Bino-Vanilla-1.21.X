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

## Rena (`tools/blockbench/christmas/reindeer.bbmodel`)
- Gerada por `gen_reindeer.py` (junto com as texturas `textures/entity/reindeer/reindeer_brown|grey|pale.png`, `rudolph.png` e `rudolph_glow.png`). Depois de editar no Blockbench, **não rode mais o script**.
- Ossos que o código usa (não renomeie): `root`, `body`, `neck`, `head`, `ear_l`, `ear_r`, `antler_l`, `antler_r`, `nose`, `tail`, `harness`, `leg_fl/fr/bl/br`, `shin_fl/fr/bl/br`.
- `harness` (coleira vermelha com sinos) só aparece quando a rena está atrelada ao trenó. As galhadas são escaladas pelo código conforme a idade.
- Animações usadas pelo código (pode mudar à vontade, mas mantenha os nomes): walk, run, swim, idle, head_down, head_up, chew, paw, lie_down, breathe, stand_up, alert_in, alert_look, alert_out, shake, nuzzle, spar, discovery.
  - `head_down`, `lie_down` e `alert_in` são "once" e ficam paradas na última pose; `head_up`, `stand_up` e `alert_out` voltam dessa pose para o normal.
- `rudolph_glow.png`: só o que for pintado aqui brilha no escuro (hoje é só o nariz).
- Java: `python3 tools/blockbench/bbmodel_to_java.py tools/blockbench/christmas/reindeer.bbmodel com.bino.binoschristmas.client.reindeer Reindeer christmas/src/main/java/com/bino/binoschristmas/client/reindeer`

### Animações da rena atrelada ao trenó (04/12)
- Ficam num arquivo separado para não mexer no `reindeer.bbmodel` que você está editando: `tools/blockbench/christmas/reindeer_extra_anims.bbmodel` (gerado por `gen_reindeer_extra.py`).
- Animações: `head_toss` (sacode a cabeça), `stomp` (bate a pata), `look` (olha para o lado), `takeoff` (decola), `fly` (galope no ar).
- Para editar: abra esse arquivo no Blockbench, mexa nas animações e me mande. Se quiser juntar tudo no seu `reindeer.bbmodel`, copie as animações para lá e me avise que eu passo a ler de um arquivo só.

## Trenó (`tools/blockbench/christmas/sleigh.bbmodel`)
- O jogo desenha o trenó **1,6x maior** que o modelo (`SleighEntity.SCALE`). Lugares e renas já estão nessa escala.
- Gerado por `gen_sleigh.py` (textura `textures/entity/sleigh.png`, 256x128).
- Bancos: frente em z -8..-2 px, trás em z 4..10 px, assento a 10 px de altura; a vara dos arreios vai até z -30. Se mudar isso, ajuste `SleighEntity.SEATS` e `SleighEntity.POLE_TIP`.
- Java: `python3 tools/blockbench/bbmodel_to_java.py tools/blockbench/christmas/sleigh.bbmodel com.bino.binoschristmas.client.sleigh Sleigh christmas/src/main/java/com/bino/binoschristmas/client/sleigh` e apague o `SleighAnimations.java`.
- Correia: `textures/entity/harness.png`. Item: `textures/item/sleigh.png`.

## Sons
`assets/binoschristmas/sounds.json`: por enquanto todos apontam para sons do próprio jogo (lhama, cabra, cavalo, neve, sino do bloco musical, ametista). Para trocar por sons seus, coloque os .ogg em `assets/binoschristmas/sounds/` e troque o `"name"`.

## Toca de Natal (`tools/blockbench/christmas/santa_hat.bbmodel`)
- Gerada por `gen_santa_hat.py`. A cabeça do jogador no Blockbench vai de y 24 a 32 (x e z de -4 a 4); a toca fica em cima dela.
- Ossos: `hat` > `tip` > `tip2` (a ponta caída com o pompom). Pode mudar à vontade; o jogo desenha tudo preso à cabeça.
- Java: `python3 tools/blockbench/bbmodel_to_java.py tools/blockbench/christmas/santa_hat.bbmodel com.bino.binoschristmas.hat SantaHat christmas/src/main/java/com/bino/binoschristmas/hat` e apague o `SantaHatAnimations.java`.
- Textura no jogo: `textures/entity/santa_hat.png` (64x64). Ícone: `textures/item/santa_hat.png`.

## Árvore de Natal
- `textures/block/christmas_leaves.png`: folha de pinheiro com bolas de Natal (sem tinta de bioma: a cor é a da textura).
- `textures/block/christmas_leaves_lights.png`: só as luzinhas (transparente no resto); essa camada brilha no escuro.
- `textures/block/christmas_star.png`: a estrela (dois planos cruzados, brilha no escuro).

## Presentes
O presente é desenhado em código (o tamanho muda com o que tem dentro), então as texturas são **brancas/cinza** e a cor vem do embrulho:
- `textures/entity/present/paper.png`: papel (repete a cada 16 px).
- `textures/entity/present/pattern_<nome>.png`: estampas (branco = desenho, transparente = papel). Nomes: stripes, dots, stars, checks, snow, zigzag (plain = sem estampa).
- `textures/entity/present/ribbon.png`: fita e laço.
- Item: `textures/item/present_box.png` (camada pintada com a cor do papel) e `present_ribbon.png` (cor da fita).
- Partícula ao quebrar: `textures/block/present_particle.png`.
- Para criar estampa nova: desenhe `pattern_<nome>.png` e acrescente o nome em `Wrap.PATTERNS` (me avise).
