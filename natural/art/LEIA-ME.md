# Artes editáveis do mar (Natural+)

| Arquivo | O que é | Como editar |
|---|---|---|
| `ondinhas_relevo.png` | O relevo das ondinhas pequenas (a água "picada") | Cinza, 256×256. Claro = alto, escuro = baixo. **Tem que repetir nas bordas:** o lado esquerdo continua no direito e o de cima no de baixo |
| `espuma_renda.png` | A renda da espuma nas cristas e na beira | Cinza, 256×256, também repete nas bordas. Branco = linha de espuma. Quanto mais grossa a linha, mais cheia a espuma |
| `respingo_0..3.png` | Os 4 quadros do respingo (partícula) | Com transparência. 0 = começo, 3 = sumindo |

Depois de editar, rode `python3 tools/natural/montar_detalhe.py` na raiz do repositório (ou me peça). Ele monta a textura do jogo e copia os respingos.
