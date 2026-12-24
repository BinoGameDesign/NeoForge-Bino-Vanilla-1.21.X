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
- Nasceu no `gen_reindeer.py`, que está obsoleto e **não deve ser rodado**: ele sobrescreve o modelo do Bino (junto com as texturas `textures/entity/reindeer/reindeer_brown|grey|pale.png`, `rudolph.png` e `rudolph_glow.png`).
- Ossos que o código usa (não renomeie): `root`, `body`, `neck`, `head`, `ear_l`, `ear_r`, `antler_l`, `antler_r`, `nose`, `tail`, `harness`, `leg_fl/fr/bl/br`, `shin_fl/fr/bl/br`.
- `harness` (coleira vermelha com sinos) só aparece quando a rena está atrelada ao trenó. As galhadas são escaladas pelo código conforme a idade.
- Animações usadas pelo código (pode mudar à vontade, mas mantenha os nomes): walk, trot (desde 23/12), run, swim, idle, head_down, head_up, chew, paw, lie_down, breathe, stand_up, alert_in, alert_look, alert_out, shake, nuzzle, spar, discovery.
  - Desde 23/12 elas saem de `reindeer_anims.py` (só cria as que faltam; com o nome da animação ele refaz e apaga o que foi editado nela). As pernas são filhas do `body`.
  - `walk`, `trot`, `run` e `swim` andam pela distância: a animação inteira cobre 24, 38, 58 e 22 px de chão. Se mudar o tamanho da passada, mude o número em `ReindeerModel.setupAnim`.
  - `paw` dura 84 ticks no jogo e solta neve a cada patada (`ReindeerGoals`, `DIG_TICKS`).
  - `head_down`, `lie_down` e `alert_in` são "once" e ficam paradas na última pose; `head_up`, `stand_up` e `alert_out` voltam dessa pose para o normal.
- `rudolph_glow.png`: só o que for pintado aqui brilha no escuro (hoje é só o nariz).
- Java: `python3 tools/blockbench/bbmodel_to_java.py tools/blockbench/christmas/reindeer.bbmodel com.bino.binoschristmas.client.reindeer Reindeer christmas/src/main/java/com/bino/binoschristmas/client/reindeer`

### Animações da rena atrelada ao trenó
- Desde 18/12 ficam no mesmo `reindeer.bbmodel` das outras (e também no `reindeer_male.bbmodel`), e o Java sai todo em `ReindeerAnimations`.
- Animações: `head_toss` (sacode a cabeça), `stomp` (bate a pata), `look` (olha para o lado), `takeoff` (decola), `fly` (galope no ar), `hover` (paira no ar).

## Trenó (`tools/blockbench/christmas/sleigh.bbmodel`)
- O jogo desenha o trenó **1,6x maior** que o modelo (`SleighEntity.SCALE`). Lugares e renas já estão nessa escala.
- Gerado por `gen_sleigh.py` (textura `textures/entity/sleigh.png`, 256x128).
- Bancos: frente em z -8..-2 px, trás em z 4..10 px, assento a 10 px de altura; a vara dos arreios vai até z -30. Se mudar isso, ajuste `SleighEntity.SEATS` e `SleighEntity.POLE_TIP`.
- Java: `python3 tools/blockbench/bbmodel_to_java.py tools/blockbench/christmas/sleigh.bbmodel com.bino.binoschristmas.client.sleigh Sleigh christmas/src/main/java/com/bino/binoschristmas/client/sleigh`. Desde 18/12 o `SleighAnimations.java` fica (o jogo usa).
- **Animações do trenó** (18/12, no osso `body`): `bump` (subiu um bloco), `land` (pousou ou caiu), `takeoff` (decolou) e `fly` (balanço voando, em loop). O jogo usa só altura (posição y), nariz (rotação x, positivo = nariz para cima) e lado (rotação z) do `body`, e leva junto quem está sentado e as rédeas. O tremor do chão continua no código (depende da velocidade e do bloco). Os nomes não podem mudar.
- **Jogador no trenó** (refeito em 24/12, `player_sleigh.bbmodel`, boneco com a skin do Bino). Não mude os nomes dos ossos nem das animações:
  - Osso `root`: o corpo inteiro, girando no quadril (inclinar, virar, subir e descer). Os outros têm os nomes do jogo.
  - `board` (2,2 s): subir pelo lado esquerdo; do outro lado o jogo espelha. O fim tem que ser igual ao `sit`. Os lugares por onde o pé passa ficam em `SleighEntity.PATH_T` e `boardPath`: se mudar os tempos dos passos, mude lá também.
  - `swap` (0,7 s): troca de banco para a esquerda (espelhada para a direita).
  - `sit`: pernas de quem está sentado.
  - `reins_grab` (1,1 s): pegar as rédeas. A mão fecha em 0,42 s (`SleighEntity.GRIP`) e o fim tem que ser igual ao `reins_hold`.
  - `reins_hold`: pose de dirigir. As outras somam nela: `reins_idle` (respirar), `reins_trot` (andando), `reins_fly` (voando), `reins_snap` (estalo), `reins_pull` (freando), `reins_turn` (virando para a direita, espelhada para a esquerda).
  - Braço ou perna: x positivo = para a frente. Cabeça: x negativo = olha para baixo. `root`: x negativo = inclina para a frente, y positivo = vira para a esquerda.
  - `client/sleigh/SleighRider` faz a conta do corpo, da câmera, dos braços em 1ª pessoa e da ponta das rédeas, tudo pela mesma pose.
  - Java: `python3 tools/blockbench/bbmodel_to_java.py tools/blockbench/christmas/player_sleigh.bbmodel com.bino.binoschristmas.client.sleigh PlayerSleigh christmas/src/main/java/com/bino/binoschristmas/client/sleigh` e apague o `PlayerSleighModelData.java` (o jogo usa o boneco de verdade do jogador).
- `sleigh_anims.py` criou essas animações uma vez. Rodar de novo só acrescenta o que estiver faltando, sem mexer no que foi editado.
- Correia: `textures/entity/harness.png`. Item: `textures/item/sleigh.png`.

## Sons
- **Rena** (23/12): os `.ogg` de `sounds/reindeer/` saem de `reindeer_audio.py`. Respiração, bufada e estalo da pata são gravações reais de caribu em domínio público (`tools/sounds/caribou_nps_notes.txt`); o resto é sintetizado com medidas de renas de verdade (fonte no topo do script). Para usar gravações suas, troque os `.ogg` e não rode mais o script.
- **Briga (`spar`)**: 80 ticks; as batidas de galhada tocam nos ticks 26, 55 e 64 (`ReindeerEntity.sparTick`). Se mudar o tempo delas na animação, mude lá também.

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

## Modelos 3D de item, lâmpada e nó (formato Java Block/Item) — `gen_item_models.py`
- `candy_cane_3d.bbmodel`: bengala doce na mão (o ícone do inventário continua o 2D `candy_cane.png`).
- `christmas_lights_3d.bbmodel`: rolo de pisca-pisca na mão (o ícone continua 2D).
- `light_bulb.bbmodel`: cada lâmpada do cabo. **Feito 4x maior** (o jogo diminui). O soquete fica em cima, encostando no y 16 (é ali que prende no fio). As faces marcadas com **tint 0** (o vidro) recebem a cor da lâmpada (colorido ou a cor do corante); o resto fica com a cor da textura.
- `lights_knot.bbmodel`: o nó onde o cabo prende. Também 4x maior; o centro do bloco é o ponto do cabo.
- Para passar para o jogo depois de editar (na raiz do repo):
  - `python3 tools/blockbench/bbmodel_block_to_json.py tools/blockbench/christmas/candy_cane_3d.bbmodel christmas/src/main/resources/assets/binoschristmas/models/item/candy_cane_3d.json binoschristmas:item/candy_cane_3d`
  - `... christmas_lights_3d.bbmodel .../models/item/christmas_lights_3d.json binoschristmas:item/christmas_lights_3d`
  - `... light_bulb.bbmodel .../models/block/light_bulb.json binoschristmas:block/light_bulb`
  - `... lights_knot.bbmodel .../models/block/lights_knot.json binoschristmas:block/lights_knot`
  - e exporte a textura com o mesmo nome em `textures/item/` (itens) ou `textures/block/` (lâmpada e nó).
- Lembrete do formato: cada cubo só pode girar em **um eixo**, de 22,5 em 22,5 graus até 45.

## Carta do Papai Noel aberta (`textures/entity/santa_letter.png`, 256x256)
- Rascunho gerado por `gen_letter.py`. Edite o PNG direto e não rode mais o script.
- **Frente** (0,0) 128x160: o texto é escrito pelo jogo entre x 15–113 e y 21–130. Os últimos 12 px de baixo ficam enrolados.
- **Verso** (128,0) 128x160: aparece por fora do rolo.
- **Fita** em volta do rolo (0,160) 12x64 e **laço** (16,160) 28x20.
- Câmera, tempos e mãos: `client/scene/LetterScene`. O ícone do inventário continua em `textures/item/santa_letter.png`.

## Krampus e crânio do Rudolph (23/12)
- Modelo e animações: `assets/binoschristmas/bbmodel/krampus.bbmodel`. O jogo lê direto dele: salve no Blockbench e aperte F3+T. Não mude nomes de ossos nem de animações.
- `tools/blockbench/christmas/krampus_anims.py` só cria animações que faltam. Com o nome de uma, refaz essa e perde o que foi editado nela. `krampus_v2.py` refaz o modelo inteiro.
- Crânio: `bbmodel/rudolph_skull_3d.bbmodel` (bloco, item e cabeça do boneco da invocação).
- Câmeras: `cinematics/krampus_arrival.json` e `krampus_death.json`, em blocos a partir dele [direita, frente, cima]. Também recarregam com F3+T.
- Vida, dano e tempos: começo de `krampus/KrampusEntity.java`. Sons: `krampus.*` no `sounds.json` (por enquanto são sons do jogo mais graves).

## Ícones 32x32 do inventário (24/12)

- `textures/item/fireplace.png`, `christmas_leaves.png` e `rudolph_skull.png`. Rascunhos de `gen_icons.py`: edite os PNGs direto e não rode mais o script.
- No inventário aparece o ícone; na mão, no chão e na cabeça, o 3D (`models/item/<nome>_3d.json`).
- `blank.png` é transparente de propósito: sem ela o ícone das folhas sairia pintado de verde.
