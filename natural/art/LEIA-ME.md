# Artes do céu de anime

Ficam direto em `natural/src/main/resources/assets/binosnatural/textures/environment/`. Pinte por cima e salve no mesmo lugar.

| Arquivo | Tamanho | Onde aparece | Como editar |
|---|---|---|---|
| `sky_cumulus.png` | 8192×768 | Nuvens grandes em volta do horizonte (360 graus) | Embaixo da imagem = horizonte. A borda esquerda precisa continuar na direita. |
| `sky_clouds.png` | 4096×2048 | As 16 nuvens soltas do alto | 4 colunas × 4 linhas de 1024×512, uma nuvem em cada; as 6 primeiras são grandes, as 5 seguintes médias e as 5 últimas grupos de pequenas. Desenhe de pé e deixe a borda de cada quadro transparente. |

As duas são em cinza com transparência: branco = luz, escuro = sombra. A cor de cada hora do dia vem do shader `natural_sky`. `python3 tools/natural/gen_sky.py --force` gera as originais de novo e apaga o que foi pintado.
