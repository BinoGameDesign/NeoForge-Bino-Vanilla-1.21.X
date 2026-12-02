# Facções: DESLIGADAS (02/12/2026)

Pedido do Bino: tirar as Facções do jogo por enquanto (como o Natural+), até melhorar.

- Os arquivos das Facções estão aqui, com o mesmo caminho de antes (`src/main/...`), fora do que o jogo compila e carrega:
  - código: `faction/`, `entity/faction/`, `client/faction/`;
  - mixins dos villagers;
  - pacotes de rede;
  - ovo do civil;
  - estruturas (vilas pillager, mansão, posto e cabana da bruxa villager) e as tags delas.
- No código que ficou, as linhas das Facções estão comentadas com `// FACTION-OFF`:
  - registros das entidades, ovos, aba do criativo, renderizadores, atributos e regras de spawn;
  - rede;
  - gancho do Combat;
  - aliado/inimigo no "olhando para" (o "hostil" continua).
- Os dados salvos dos jogadores (facção escolhida, civis) **não** foram apagados: os registros em `ModAttachments` continuam.
- Mobs de facção que já existiam em mundos antigos somem ao carregar.

**Religar:** `python3 disabled/faction/religar.py` (na raiz do repositório), depois conferir e compilar.
