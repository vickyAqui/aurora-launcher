# Otimização do modpack — auditoria e mudanças (11/12/2026)

Auditoria profunda dos 332 jars do pack + pesquisa em packs famosos 1.20.1 Forge, com
mudanças aplicadas **somente no repo** (nada foi enviado ao servidor, nenhum restart/reload
foi executado, sem bump de versão/tag/release — entra em vigor quando o usuário publicar o
modpack e, no servidor, copiar os arquivos preparados e reiniciar).

> **Atualização (v1.4.5):** a parte "mods desligados por padrão" descrita abaixo foi revertida.
> Todos os mods passaram a entrar ligados; o restante da auditoria (perfis de desempenho,
> ModernFix etc.) continua válido.

## Estado auditado

| Métrica | Valor |
| --- | --- |
| Jars em `modpack/mods/` | 332 (328 ligados / 4 desligados por padrão) |
| Tamanho total | 1.251 MB (1.188 MB ligados) |
| Classes Java somadas | ~121.900 (237 jars com mixins) |
| Mods com arquivo de config detectável no jar | 156/332 |
| Configs distribuídas em `modpack/config/` | 3 (craftpresence, scholar-client/common) |
| Decoração/móveis | 53 jars · 182 MB |
| Entidades/bosses | 16 jars · 330 MB |

Leitura: quase todos os mods rodavam com o default do próprio jar. O launcher compensa com os
perfis de desempenho (que mesclam chaves em 10 arquivos antes de cada abertura) — é esse o
mecanismo correto aqui, porque o downloader (`eml-lib`) **sobrescreve** qualquer arquivo do
manifesto cujo hash diverge: config solta em `modpack/config/` seria rebaixada a cada abertura,
apagando o ajuste do jogador. Por isso config de performance nova entra via **perfil**, não via
manifesto (mesmo raciocínio do commit `3084cf4`, que desligou Axiom/JourneyMap/XaeroPlus/YT).

## O que os packs famosos fazem (fontes primárias)

Examinados: **ATM9** (repo oficial `AllTheMods/ATM-9`, 435 jars), **Better MC [FORGE] BMC4**
v59 (`.mrpack` do Modrinth, 364 jars) e **Prominence II Fabric** v4.1.12 (contraste de loader).
DawnCraft/Prominence II RPG/FTB não foram confirmados (CurseForge retornou 403; sem lista
primária acessível — nada aqui depende deles).

Consenso dos três:

- **Núcleo de performance igual nos três:** FerriteCore + ModernFix + EntityCulling + spark +
  MemorySettings + Connectivity/Cupboard/PacketFixer + Clumps + um motor Sodium-like **sozinho**
  (Embeddium no ATM9, Xenon — fork do Embeddium — no BMC4) + **um** sistema de dynamic lights.
- **ModernFix tunado que eles embarcam em `config/modernfix-mixins.properties`:**
  `mixin.perf.dynamic_resources=true` (default `false` no jar; único override do ATM9) e
  `mixin.perf.faster_item_rendering=true` (BMC4/Prominence). O resto fica default.
- **Nenhum embarca:** FpsReducer, DynamicFPS, Client Tweaks, EBE (Fabric-only), C2ME (Fabric),
  Chloride, Rubidium. Ou seja: redundância client-only é o que mais separa o nosso pack do
  consenso — não falta mod, sobra duplicado.
- **Servidor:** spark sempre; ServerCore, quando presente, com features de gameplay **desligadas**
  e só `reduce_sync_loads`/`cache_ticking_chunks` ligados.

## Mudanças aplicadas — cliente

### 1. Perfis de desempenho (`src/performancePresets.ts` + `electron/performance.ts`)

- **Novo alvo `config/modernfix-mixins.properties`** (lido pelo ModernFix na fase early, antes
  dos mods carregarem; merge por chave preserva o resto do arquivo, e a linha comentada do
  default vira override no fim — igual ao arquivo do ATM9):
  - todos os perfis: `mixin.perf.dynamic_resources=true`, `mixin.perf.faster_item_rendering=true`;
  - Econômico também: `mixin.perf.clear_mixin_classinfo=true`,
    `mixin.feature.disable_unihex_font=true` (recomendação da wiki oficial "Ultra-Low Memory"
    do ModernFix — **não** ligamos `remove_spawn_chunks`, que muda o comportamento do spawn
    em servidor multiplayer).
- **AllTheLeaks completo** nos três perfis: as 8 chaves reais do mod (conferidas no fonte
  `ATLProperties.java` e no nosso `server-patch/config/alltheleaks.json`), incluindo
  `logIntervalInMinutes: 10 → 30` e os debug desligados. Antes o perfil só escrevia 2 chaves.

### 2. Desligados por padrão (reversível na aba Mods, mesmo padrão do commit `3084cf4`)

Entram no manifesto como `*.jar.disabled` (URL continua a do asset já publicado) **e** na lista
`DEFAULT_OFF_PREFIXES` do launcher. Critério aplicado: client-only/duplicado comprovado no
`mods.toml`/README do jar, nenhum outro mod do pack depende deles, nenhum registro conteúdo
que o servidor exija.

| Mod | Por que sai do caminho |
| --- | --- |
| FpsReducer2 | Mesmo trabalho do Dynamic FPS (continua ligado), os dois no gancho do loop de render |
| CustomLights | Segundo sistema de luz dinâmica; o Sodium Dynamic Lights (dirigido pelos perfis) continua |
| gpumemleakfix | Mesmo patch de vazamento de `RenderTarget` do GPUTape (que continua; `Cleaner` > `finalize()`) |
| itemeditor + babel_core | Editor de NBT de desenvolvedor (duplicado pelo IBEEditor, que continua); a lib carrega 908 classes + fonte CJK de 16 MB. **Ligam/desligam juntos** (um declara o outro obrigatório) — cascade no `mods:set_enabled` |

Total que o jogo deixa de carregar na abertura: ~64 MB → **~82 MB**.

## Mudanças preparadas — servidor (só valem após copiar + restart/reload manual)

- **`aurora_perf_apply.js`: bug corrigido.** Rodava `servercore reload`, que **não existe** no
  ServerCore 1.20.1 (falha silenciosa a cada boot). O comando certo é `/servercore config reload`
  (`ServerCoreCommand.java:80`). Se o servidor não tiver o ServerCore instalado, o comando
  continua falhando em silêncio — inofensivo, mas vale confirmar no host.
- **`server-patch/config/servercore.toml`** (novo, preparado): defaults oficiais com
  `[dynamic]` ligado mirando 35 mspt, `max_view_distance=12` (a nossa view atual) e piso
  `min_view_distance=6` para o terreno não sumir no pico. Activation range continua desligado
  (muda comportamento de mob distante — decisão de gameplay). Acompanhar com `/servercore status`.
  Divergência consciente: o BMC4 deixa o dynamic desligado; o nosso servidor roda com MSPT base
  ~50 ms (devlog de 26/11), então o preparado troca pico de lag por redução temporária de
  distância. Desligar é uma linha se o pop-in incomodar.
- **`user_jvm_args.txt`:** conjunto G1/Aikar completo (o mesmo que o launcher já aplica no
  cliente), adaptado ao heap 6–7 G do container. Antes eram 4 flags.

## Decisões NÃO tomadas (e por quê)

- **EntityCulling continua ligado.** A wiki do Embeddium lista o mod como "unsupported"
  (acesso inseguro à world em background thread), mas ATM9 e BMC4 o embarcam junto do
  Embeddium e o EMF o recomenda como complementar ao culling embutido. Sem evidência de crash
  nosso atribuída a ele, manter — e monitorar. Se aparecer `ConcurrentModificationException`
  ou entidade sumindo, desligar pela aba Mods.
- **Chloride × Rubidium Extra continuam juntos, com alerta:** nas versões atuais não há
  incompatibilidade declarada e o pack roda, mas o Chloride 2.x marca o Embeddium Extra como
  incompatível ("o jogo não abre com os dois"). **Não atualizar o Chloride para 2.x sem antes
  remover um dos dois.** Nenhum pack famoso embarca Chloride.
- **Enhanced Block Entities não foi adicionado:** o original é Fabric-only; o port Forge
  "Reloaded" não comprova compatibilidade com Embeddium 0.3.31 e o fork do Mr.Toad está
  descontinuado. O Fast Chests do Chloride já cobre parte do ganho.
- **CullLessLeaves continua:** é complementar ao Embeddium (não há culling por profundidade
  nele), mas sobrepõe o leaves-culling do Chloride. Se surgirem "buracos" na copa das árvores,
  desligar um dos dois pela aba Mods.
- **FastSuite + FastFurnace + FastWorkbench ficam os três:** o autor declara que são
  complementares e recomenda os três (é o que o ATM9 faz).
- **BadOptimizations fica:** client-only, sem auto-disable com ModernFix (a lista built-in dele
  não cita o ModernFix) e co-embarcado pelo BMC4/Prominence com o ModernFix ativo.
- **AI-Improvements:** as 4 chaves que importam já são aplicadas no servidor via reflection
  (`aurora_runtime_configs.js`); o arquivo canônico seria `config/aiimprovements-common.toml`
  (seção `[entity.fish]`/`[entity.squid]`/`[entity.mob]`) — o mod é server-side na prática,
  então mexer no cliente não muda o multiplayer.
- **ETF/EMF, Radium, Alternate Current, spark:** são o que o BMC4 usa além do nosso núcleo
  (ETF/EMF cliente; Radium/Alternate Current/spark servidor). Não foram adicionados sem teste
  no jogo — candidatos naturais a uma próxima rodada, instalando spark/Radium/Alternate
  Current **no servidor** com `/spark health`/`tps` antes e depois.
- **Xaero:** chaves de radar existem (`display_radar`, `entity_radar_categories`…), mas sem
  valores default verificáveis em fonte oficial; não chutamos config.

## Validação

- `npx vitest run tests/performance.test.ts tests/mods.test.ts tests/mods-handler.test.ts`
  → 104 testes OK (inclui cascade ItemEditor↔BabelCore e o merge do ModernFix).
- Suíte completa: 340 OK, 2 skipped, **1 falha pré-existente e local** —
  `tests/modpack.test.mjs` compara a pasta `modpack/` (gitignored) com o manifesto, e a pasta
  local está poluída com arquivos estranhos ao pack (`inbox/`, `investigation.cany/`,
  logs etc. soltos na raiz dela). Sem estas mudanças falham 2 testes; com elas, só esse.
  Em CI (checkout limpo, sem a pasta) o teste é pulado. **Antes de publicar, limpar essa
  pasta** — o `build-modpack` varre tudo que estiver nela.
- `npm run build` OK · `node --check` no script KubeJS alterado OK.
- Nada foi testado dentro do jogo (sem executável aqui): a prova final é abrir o jogo e
  conferir `/modernfix` ou o log de abertura, FPS em base com entidades, e o handshake com o
  servidor (os desligados são client-only, então não deve barrar ninguém).

## Pendências manuais

1. Publicar o modpack (`npm run modpack:publish`) — as 5 entradas novas já apontam para assets
   existentes; a publicação só precisa subir os jars renomeados localmente e o manifesto.
2. Servidor: copiar `server-patch/config/servercore.toml` (se o ServerCore estiver instalado)
   e `user_jvm_args.txt`, reiniciar, e conferir `/servercore status` sob carga.
3. Limpar a pasta local `modpack/` antes do passo 1 (ver Validação).
