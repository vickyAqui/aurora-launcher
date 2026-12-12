# Aurora Studios Launcher

**Launcher oficial da Aurora Studios — a sua porta de entrada para a Terra dos Sonhos.**

Built with **Electron + Vite**, powered by [EML Lib](https://github.com/Electron-Minecraft-Launcher/EML-Lib-v2).

![Aurora Studios](.github/assets/screenshot.png)

[<p align="center"><img src="https://img.shields.io/badge/platforms-Windows,_macOS,_Linux-0077DA?style=for-the-badge&color=0077DA">](#plataformas)
[<img src="https://img.shields.io/badge/version-1.4.2-7c6cff?style=for-the-badge&color=7c6cff">](package.json)</p>

---

## Introduction

O **Aurora Studios Launcher** é um launcher moderno e rápido para o servidor Minecraft Aurora Studios, construído sobre **Electron + Vite** e **EML Lib**.

## Features

- **Performance**: Built on **Vite**, oferecendo inicialização instantânea e Hot-Module-Replacement (HMR).
- **Autenticação Microsoft**: Integração completa do fluxo oficial de login via EML Lib.
- **Gerenciamento de arquivos**: Download inteligente dos arquivos do jogo (Java, bibliotecas, assets, mods) com validação de hash via EML Lib.
- **Auto-update**: Sistema de atualização automática via GitHub Releases.
- **Skin & cape**: Visualize e equipe skins e capes diretamente no launcher.
- **Modelos CPM**: Escolha o modelo do Customizable Player Models na aba **Modelos**; a escolha fica salva no launcher e é reaplicada em `config/cpm.json` antes de cada inicialização, então o jogo já entra com ele.
- **Painel inicial**: A tela inicial mostra o servidor (status, ping, versão e jogadores online — sem mostrar o endereço), as novidades, o seu tempo de jogo e o menu lateral único, que leva direto para cada seção das Configurações (Jogo, Desempenho, Conta, Mods, Packs, Modelos e Logs). Aperte **Enter** para jogar.
- **Fechar o jogo pelo launcher**: depois de clicar em Jogar, a tela mostra que o jogo está rodando (com o tempo da sessão) e o botão **Fechar jogo** encerra a instância dali mesmo, com confirmação; o botão **JOGAR** volta sozinho quando o Minecraft fecha.
- **Tempo de jogo atualizado automaticamente para todo mundo**: o total anda sozinho na tela enquanto joga e é recarregado ao voltar para o início, sem precisar reiniciar. Vale também para quem usa a opção padrão de fechar o launcher ao abrir o jogo: um vigia grava o tempo quando o Minecraft fecha, a sessão é salva a cada 30 segundos durante a partida (uma queda perde no máximo esse intervalo, sem somar dias parados) e o total acumulado nunca é cortado quando as sessões antigas saem da lista.
- **Pronto para jogar e progresso honesto**: sob o botão Jogar aparece um resumo do que vai abrir (perfil, conta, RAM e tamanho da tela, atualizado ao voltar das Configurações); se o servidor parecer offline, um aviso aparece sem bloquear o Jogar. O ping ganha qualidade em palavras ("boa", "razoável", "alta"), a "última vez" vira "hoje/ontem/há N dias", o download mostra o tempo restante estimado além da velocidade, e as novidades começam com as três mais recentes atrás de um botão **Mostrar mais novidades**.
- **Achar o ajuste e saber o tamanho das coisas**: as Configurações ganharam busca no topo da página, que filtra o menu lateral e leva direto à aba (digite "RAM" ou "shader", sem acento mesmo); durante o download aparece "120 MB de 340 MB" sob a barra, além do percentual; e o cartão do servidor mostra as vagas livres ("restam 37 vagas" / "servidor cheio") com a barra de jogadores acessível por leitor de tela.
- **Tamanho do pack e espaço em disco antes de baixar**: o resumo sob o botão Jogar mostra quantos arquivos o pack tem e o tamanho total (ex.: "542 arquivos do pack · 1,25 GB"), e o Jogar confere o espaço livre no disco contra o que ainda falta baixar — se não couber, pergunta antes em vez de parar no meio do download. Na **primeira abertura** de quem nunca jogou, o perfil de desempenho **Equilibrado** é aplicado sozinho (configs dos mods de desempenho criados já afinados); quem já jogou não tem nada alterado, e dá para desfazer na aba Desempenho.
- **Modpack mais leve de abrir**: nove mods que ninguém é obrigado a usar vêm **desligados por padrão** — Axiom (ferramenta de construção, ~45 MB), JourneyMap (segundo mapa, o pack já tem o Xaero), XaeroPlus (extra do Xaero só de cliente), o plug-in de YouTube do WaterMedia, FpsReducer2 (duplicava o Dynamic FPS, que continua ligado), CustomLights (segundo sistema de luz dinâmica; o Sodium Dynamic Lights continua), GPU Memory Leak Fix (mesmo patch do GPUTape, que continua) e ItemEditor + BabelCore (~18 MB de editor de desenvolvedor duplicado pelo IBEEditor; os dois ligam e desligam **juntos**, porque um exige o outro). No total são ~82 MB que o jogo deixa de carregar na abertura, então abre mais rápido. Eles continuam no pack e dá para ligar de volta com um clique na aba **Mods** (mostra “vem desligado no pack · você pode ligar”); quem ligar uma vez continua com o mod ligado nas próximas aberturas. Nenhum deles registra conteúdo que o servidor exija, então desligar não barra ninguém do servidor. No manifesto eles já entram como `*.jar.disabled` (o download continua apontando para o arquivo que já está na release, então nada novo precisa ser enviado), e o launcher também mantém esse padrão por conta própria para quem ligar o mod de propósito continuar com ele ligado. Os perfis de desempenho também ganharam os ajustes de ModernFix que packs grandes como ATM9/BMC4 usam (`dynamic_resources` + `faster_item_rendering`; no Econômico, os extras de pouca memória da wiki do próprio ModernFix) — aplicados em `config/modernfix-mixins.properties` antes de cada abertura, sem sobrescrever o resto do arquivo.
- **Servidor sem expor o endereço e ajuda quando algo falha**: o cartão do servidor mostra só status, ping, jogadores e versão — o endereço não aparece na tela nem é enviado para ela, fica só no processo principal para a consulta de status; se o jogo não abrir, o botão **Ver logs e erros** aparece na mesma tela e leva direto à aba de Logs. Depois de atualizar, as novidades da versão são mostradas uma única vez, na primeira abertura.

## Instalação & Desenvolvimento

### Pré-requisitos

- **Node.js** (v18 ou superior)
- **npm** (ou Yarn/Pnpm)

### Setup

1.  Clone o repositório:

    ```bash
    git clone https://github.com/vickyAqui/aurora-launcher.git
    cd aurora-launcher
    ```

2.  Instale as dependências:

    ```bash
    npm install
    ```

    _Nota: instala automaticamente o `eml-lib` e as ferramentas de build._

3.  Inicie em modo desenvolvimento:

    ```bash
    npm run dev
    ```

    Uma janela do Electron abrirá com hot-reload ativado.

## Configuração

### Modpack

O manifest do modpack e os arquivos são distribuídos via GitHub Releases.

#### Como Atualizar o Modpack

O modpack é sincronizado entre o repositório e os clientes via `modpack.json` (manifest versionado). Cada arquivo tem SHA-1 e tamanho registrados, garantindo integridade. Os arquivos em si ficam na release `modpack`, não no Git (`./modpack` é ignorado).

**Fluxo rápido (dia a dia)**:

1.  Adicione/remova arquivos na pasta local `./modpack/` (ignorada pelo Git).
2.  Gere o manifest:

    ```bash
    npm run modpack:build
    ```

3.  Faça commit e push do `modpack.json`. O workflow **Sync modpack release** publica o manifesto na release automaticamente.
4.  Se o arquivo ainda não existe na release, coloque uma cópia em `release-assets/<nome do asset>` antes do push. O workflow envia só os assets que faltam.

> **Os mods precisam ficar em `modpack/mods/`.** O launcher baixa cada entrada do manifest em
> `<gameDir>/<path><nome>` e o Forge só carrega o que está em `<gameDir>/mods`. Um mod na raiz do
> `./modpack` geraria um `path` vazio e o jar seria baixado para a pasta do jogo, onde nunca é
> carregado. `modpack:build` e `modpack:publish` recusam publicar um manifest com esse problema.

**Fluxo completo (quando precisar subir novos mods)**:

1.  Configure o token (só na primeira vez):

    ```bash
    export GH_TOKEN="seu_token_aqui"
    ```

2.  Publique os mods + manifest no GitHub Releases:

    ```bash
    npm run modpack:publish
    ```

3.  O `modpack.json` gerado na raiz do repo entra no commit e é publicado pelo workflow.

> **Scripts disponíveis**:
>
> - `modpack:build` — gera `modpack.json` localmente (rápido, sem upload)
> - `modpack:publish` — sobe mods no GitHub Releases, gera e envia o manifest (lento, para novos mods)
> - `modpack:update` — recalcula hashes de mods já hospedados (sem reenviar arquivos)

#### Manifest

O `modpack.json` publicado no release é baixado pelo launcher por HTTPS e é o que decide quais jars
entram em `mods/`. Não há assinatura nem chave: o release `modpack` publica apenas o manifest e os
arquivos dos mods. Um `modpack.sig.json` de versões antigas, se existir, é removido no próximo
`modpack:publish`.

### Customização de ícones

Para alterar a identidade visual, substitua os arquivos da pasta `build/`:

- `icon.png`: Ícone padrão (512x512).
- `icon.ico`: Para Windows.
- `icon.icns`: Para macOS.
- `background.png`: Fundo do instalador DMG (macOS).

### Build (distribuição)

| Plataforma | Comando               | Formato de saída         |
| ---------- | --------------------- | ------------------------ |
| Windows    | `npm run release:win` | `.exe` (instalador NSIS) |
| macOS      | `npm run release:mac` | `.dmg` (imagem de disco) |
| Linux      | `npm run release:lin` | `.AppImage` e `.deb`     |

Os arquivos compilados ficam na pasta `release/`.

No Linux, se o AppImage não abrir, veja [`docs/linux-appimage.md`](docs/linux-appimage.md) — cobre
permissão de execução, `libfuse2`, sandbox do Electron e extração manual.

## Testes

```bash
npm test          # uma vez
npm run test:watch # durante o desenvolvimento
```

Suíte com [Vitest](https://vitest.dev), cobrindo a lógica de mods, o manifesto do modpack, a seleção
de modelos CPM (`config/cpm.json` e a escolha salva no launcher) e a pasta do jogo. Os testes usam a pasta de jogo real num diretório temporário (via `AURORA_APPDATA_DIR`), sem
mock de `fs`, e `tests/download-integration.test.ts` roda contra o `Downloader` do próprio `eml-lib`
para garantir que o manifesto entregue é interpretado como o launcher realmente lê.

Entre os testes está a validação do `modpack.json` versionado: ele impede que um `path` vazio — a
causa de mods serem baixados para o lugar errado e o jogo abrir sem eles — volte a ser publicado.

## Contribuindo

Contribuições são bem-vindas! Para mudanças grandes, abra uma issue primeiro para discutir o que deseja alterar.
