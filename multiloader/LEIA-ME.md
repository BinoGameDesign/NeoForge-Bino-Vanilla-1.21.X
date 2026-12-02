# Bino's Mods — multiloader / multiversão

Começou em 02/12/2026, com o **Bino's Mining** de piloto. Um código só, em `src/`, gera um `.jar` para cada combinação de versão e loader.

| Versão do Minecraft | Fabric | Forge | NeoForge |
|---|---|---|---|
| 1.20.1 | ✅ | ✅ | — |
| 1.21.1 | ✅ | ✅ | ✅ (versão de trabalho) |
| 1.21.11 | fase 4 | fase 4 | fase 4 |
| 26.x | fase 5 (build à parte) | fase 5 | fase 5 |

## Como abrir
- **É um projeto Gradle separado** do projeto principal (NeoForge 1.21.1). No IntelliJ: **File → Open → pasta `multiloader`** (abre numa janela nova).
- Na primeira vez, o Gradle baixa o Java 17 e o 21 sozinho, além do Minecraft de cada versão. Demora.

## Como usar
- **Versão ativa:** o código em `src/` fica escrito do jeito do **1.21.1-neoforge**.
  - Para trabalhar em outra versão, rode a tarefa Gradle **"Set active project to 1.20.1-fabric"** (ou a versão que quiser) e recarregue o Gradle.
  - Para voltar, rode "Set active project to 1.21.1-neoforge".
- **Gerar um jar:** aba Gradle → a versão (ex.: `1.21.1-fabric`) → `build` → `build`. O arquivo sai em `versions/1.21.1-fabric/build/libs/`.
- **Testar no jogo:** "Run the Active Minecraft Client" roda a versão ativa.

## Como funciona o código
Partes que mudam de uma versão ou loader para outro ficam entre marcas do Stonecutter:
```java
//? if fabric {
/*codigo so do Fabric (comentado porque a versao ativa e' NeoForge)
*///?}
//? if neoforge {
codigo so do NeoForge
//?}
//? if <= 1.20.1 {
/*jeito antigo
*///?} else {
jeito novo
//?}
```
Não editar essas marcas à mão sem cuidado: o Stonecutter liga e desliga os comentários sozinho ao trocar a versão ativa.

## Ferramentas
- **Stonecutter 0.9.8:** várias versões num código.
- **Stonecraft 1.10.14:** monta o Architectury Loom de cada versão, com mapeamento oficial da Mojang em todos.
- **Gradle 9.8.1.**
- As versões de cada loader estão em `versions/dependencies/<versão>.properties`.
