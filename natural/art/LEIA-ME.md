# Artes editáveis do mar (Natural+)

São só 3 artes. Tudo o mais (cor, ondas grandes, brilho do sol) é calculado no shader.

| Arquivo | Tamanho | Onde aparece no jogo | Como editar |
|---|---|---|---|
| `espuma_renda.png` | 256×256, cinza | **Toda espuma do mar:** a renda nas cristas que quebram, os veios de espuma velha espalhados no mar, a espuma da tempestade. É a que mais muda o visual (se a espuma parece "teia de aranha", é aqui). | Branco = linha de espuma, preto = água. Linhas mais grossas = espuma mais cheia. **Tem que repetir nas bordas.** |
| `ondinhas_relevo.png` | 256×256, cinza | **As ondinhas pequenas por cima das ondas grandes** (a água "picada", o reflexo do céu quebrado, a purpurina do sol). Também é o ruído que corta a espuma da praia em pedaços. Liso demais = mar "gelatinoso". | Claro = alto, escuro = baixo. Contraste forte e formas pequenas = água mais picada. **Tem que repetir nas bordas.** |
| `respingo_0..5.png` | 16×16, com transparência | **Os respingos** (partícula): na quebra das ondas da costa (grandes), nas cristas quase quebrando e na proa do barco (pequenos). | 6 quadros: 0 = começo (água junta), 5 = virando névoa. |

O `ocean_detail.png` (na pasta do jogo) **não se edita**: é montado das duas artes cinza.

## Depois de editar
Coloque os arquivos de volta em `natural/art/` e rode `python3 tools/natural/montar_detalhe.py` na raiz do repositório (ou me mande os arquivos que eu monto). Ele monta o `ocean_detail.png` e copia os respingos.

## Dica: "repetir nas bordas"
A textura é colada lado a lado no mar inteiro. Se a borda esquerda não continuar na direita, aparece uma grade de linhas retas no mar.
- **Krita:** aperte **W** (modo "Wrap Around"): você pinta e vê a textura repetida em volta.
- **Aseprite:** View > Tiled Mode > Tiled in Both Axes.
- **Photoshop:** Filtro > Outros > Deslocamento (metade da largura e da altura, "Dar a volta"), conserte a cruz do meio e desloque de volta.

# Artes do céu de anime

Ficam direto em `natural/src/main/resources/assets/binosnatural/textures/environment/`. Pinte por cima e salve no mesmo lugar.

| Arquivo | Tamanho | Onde aparece | Como editar |
|---|---|---|---|
| `sky_cumulus.png` | 8192×768 | Nuvens grandes em volta do horizonte (360 graus) | Embaixo da imagem = horizonte. A borda esquerda precisa continuar na direita. |
| `sky_clouds.png` | 4096×2048 | As 16 nuvens soltas do alto | 4 colunas × 4 linhas de 1024×512, uma nuvem em cada; as 10 primeiras têm corpo e as 6 últimas são fiapos. As fotos de base estão em `nuvens/`. Desenhe de pé e deixe a borda de cada quadro transparente. |

As duas são em cinza com transparência: branco = luz, escuro = sombra. A cor de cada hora do dia vem do shader `natural_sky`. `python3 tools/natural/gen_sky.py --force` gera as originais de novo e apaga o que foi pintado.
