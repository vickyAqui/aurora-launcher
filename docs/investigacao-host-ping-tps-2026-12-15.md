# Investigação — instabilidade da host, ping alto e TPS (15/12/2026)

> Bundle de correção pronto pra aplicar na host:
> `docs/fix-lag-deploy-2026-12-15.md` (jars spark/ServerCore, configs e scripts).

Demanda: jogadores reclamando de instabilidade na host, ping alto e TPS.
Investigação somente leitura na rede + código do repo, com **sondagem ao vivo
do servidor** (TCP + protocolo de status do Minecraft), sem login de jogador,
sem restart/reload, sem bump de versão/tag/release. O servidor continua sem
nenhum acesso por aqui (painel/host não estão no repo); o que é do repo foi
corrigido/preparado e está marcado abaixo.

## Medição ao vivo (baseline: rede × servidor)

A host fica em São Paulo (provedor brasileiro) — distância não é o problema
para jogadores BR. Três camadas medidas daqui, com **2 jogadores online**
(máx. 20), servidor anunciando versão `forge arclight/Trials 1.20.1`:

| Camada | Resultado | Leitura |
| --- | --- | --- |
| ICMP (ping) | base ~33 ms, mas 33 → 50 → 69 → 167 ms em 4 pacotes | rota curta; jitter já aparece no ICMP |
| Connect TCP | mediana **324–336 ms**, máx. 1,49 s (25 amostras) | o processo demora a *aceitar* a conexão — fila SYN/thread de rede esperando |
| Resposta de status (SLP) | mediana **1,19–1,89 s**, máx. **8,8 s** (espacadas de 10 s: 0,55–3,1 s) | montar o status no Arclight passa pela thread principal lotada |
| Eco do pacote Ping (SLP) | mediana **211–238 ms**, mín. **36–58 ms** | rede em si é boa; o eco também sofre com o processo saturado |

Conclusão da medição: **não é a internet do jogador nem a distância**.
1226 MB / 323 jars num container com ~9,4 GB de limite (heap preparado de
6–7 G) deixam o processo sem folga: com só 2 jogadores online, aceitar uma
conexão leva ~10× o RTT do ICMP e responder um status leva segundos.
Qualquer trabalho extra (abaixo) vira pico de segundos.

Detalhe de protocolo conferido ao vivo: o servidor **fecha a conexão depois
de responder 1 pacote Ping** no estado de status. Uma eco por conexão.

## Ping alto: três coisas diferentes com o mesmo nome

1. **RTT de rede** — o eco acima: mínimo ~36–58 ms. Saudável para BR→SP.
2. **Ping do TAB (keepalive)** — sobe quando o servidor demora a *responder*
   (thread principal/GC ocupados), mesmo com a rede boa. É sintoma de TPS, não de rota.
3. **Ping exibido no launcher** — era uma **única amostra** do tempo até a
   resposta de status (eml-lib), que no Arclight depende da thread principal:
   a mesma host que ecoava em ~60 ms aparecia como "1000–3700 ms" no cartão,
   e acima de 5 s (timeout padrão) o launcher ainda tentava o protocolo
   legado e podia mostrar "Offline" com o servidor vivo. **Corrigido no repo**
   (abaixo): agora é a mediana de 3 ecos do pacote Ping, em 3 conexões.
   Verificação ao vivo com a sonda nova: ping exibido de **56 / 76 / 87 ms**
   nos mesmos minutos em que o tempo de status ia de 1,1 s a 3,7 s.

## TPS: o que dá pra afirmar sem entrar no servidor

TPS real (e MSPT por mod) **não se mede de fora** — exige `/spark tps` ou
`/spark profiler` dentro do servidor, e spark não está instalado (já era
candidato na auditoria de 11/12 e ficou sem instalar). O que há de evidência:

- **Devlog de 26/11** (logs reais da época): 697 `Can't keep up!` em 3 dias,
  cadência de ~303 s ≈ **autosave vanilla de 6000 ticks** com a base já no
  limite; picos de geração do Chunky de 11–24 s (máx. 122 s); limpeza do
  `AuroraMortis_Ex` (Starlium) a cada 12000 ticks **hardcoded no jar**,
  coincidindo com 99/99 limpezas→warning; dimensão `Noezis` com 95 POI
  mismatch + entidades duplicadas e picos de **159 s** com 2 online.
- **O termômetro atual mente**: `aurora_perf_diag.js` media o *intervalo*
  entre ticks (`Date.now()` entre handlers) e rotulava de MSPT. O servidor
  dorme para preencher 50 ms/tick, então intervalo saudável ≈ 50 ms mesmo
  com o tick curto — o log dizia "OK ≤ 50" para uma base que já estava em
  ~50,7 ms. Ajustado no repo: agora loga `intervaloMs` + TPS aproximado
  (1000/intervalo, teto 20) com limiares coerentes. MSPT de verdade só com spark.
- **Simulation distance alta e sem reforço**: os scripts que reduziam a sim
  em runtime (`betterchunkloading setsimdist`) estão **desativados**
  ("teste spawn") em `aurora_setsim.js`/`aurora_chunk_guard.js`. Vale o que
  estiver no `server.properties` da host — o preparado do ServerCore (11/12)
  fala em view 12/sim 10: sim 10 ≈ 441 chunks de tick por jogador. Para
  323 mods, isso é o maior custo fixo por jogador que entra.
- **ServerCore preparado, implantação não confirmada**: `servercore.toml`
  (dynamic mirando 35 mspt, reduzindo sim/view/mobcap sob carga) foi
  "preparado no repo" em 11/12 com a pendência manual de copiar+reiniciar
  *se o mod estiver instalado*. De fora não há como saber se foi. Idem
  `user_jvm_args.txt` (flags G1 + log de GC) e `alltheleaks.json`.
- **Chunky contínuo com jogador online**: `aurora_chunk_pregen.js` gera
  chunks ao redor de quem joga, sem pausa, e o freio antigo (pausar só com
  intervalo > 52 ms) só disparava já abaixo de ~19 TPS — como o intervalo
  saudável já é ~50 ms, na prática o pregen competia com o jogo quase sempre.
- **Arclight (híbrido Forge+Bukkit)**: camada Bukkit por cima do Forge,
  com os eventos de ping/status do lado Bukkit. Tem custo próprio e pode
  conflitar com otimizações pensadas para Forge puro; a lista de plugins
  Bukkit em uso não está no repo (só o cliente AuroraSounds conhece um
  handshake Bukkit). Sem essa lista e sem spark, não dá para atribuir custo por plugin.

## Causas ordenadas

1. **Saturação crônica da host/processo** — prova ao vivo acima. Falta
   confirmar no painel: modelo de CPU, vCPUs, *steal*, pressão de RAM/swap.
   Minecraft é limitado por **1 thread**: clock single-core importa mais que
   núcleos/RAM. Se o steal for alto ou a CPU for de servidor compartilhado
   fraco, nenhuma config resolve — é plano/migração.
2. **Congelamentos periódicos** (jogador lê como "ping subiu do nada" /
   "travou"): autosave a cada 5 min salvando o mundo inteiro carregado,
   Chunky gerando com gente online, Starlium a cada 10 min (hardcoded),
   `aurora_cleanup.js` varrendo entidades a cada 45 s.
3. **Sim 10 sem redução dinâmica** (ServerCore não confirmado + reforço
   `setsimdist` desligado).
4. **Arclight + plugins desconhecidos** — custo não medido.
5. **Enviesamento no launcher** (corrigido no repo): ping de 1 amostra de
   status + timeout de 5 s gerando "ping alta"/"offline" falso.
6. **VoiceChat (UDP)**: log de cliente antigo mostrava reconexão a cada
   ~35–45 s (`Connection timeout`). UDP 25565 precisa estar liberado no
   painel; se estiver bloqueado, voz cai sozinha e parece instabilidade.
   Não afeta TPS, mas afeta a percepção.

## O que foi feito no repo (sem deploy — nada aplicado na host ainda)

- **`electron/serverPing.ts` (novo)** + **`electron/handlers/server.ts`**:
  sonda SLP própria — handshake + status + eco de Ping, 1 eco por conexão
  (o servidor fecha após o eco), 3 conexões, ping = **mediana dos ecos**;
  sem eco, cai para o tempo de status. MOTD `extra[]` agora é concatenado
  inteiro (antes vinha vazio nesse formato). Reservas mantidas: eml-lib
  modern (timeout 5 s → 8 s) e legado. **14 testes** em
  `tests/server-ping.test.ts`, incluindo servidor SLP falso em loopback
  que imita o fecha-após-eco. Verificação ao vivo: 56/76/87 ms exibidos
  contra 1,1–3,7 s de status nos mesmos instantes.
- **`aurora_perf_diag.js`** (preparado): loga intervalo + TPS~ com limiares
  certos, em vez de "MSPT" errado. Só vale após copiar + reload manual.
- **`aurora_chunk_pregen.js`** (preparado): pausa o pregen acima de
  `PREGEN_MAX_JOGADORES = 4` online (retoma quando volta), freio de
  intervalo apertado de 52 → 51 ms. Só vale após copiar + reload manual.

Validação: `npx vitest run tests/server-ping.test.ts` → 14/14;
`node --check` nos dois scripts alterados; sonda compilada e executada
contra o servidor real (números acima). Nada foi testado com jogador dentro
do servidor; a prova final de TPS é o spark sob carga.

## Checklist manual na host (ordem sugerida)

1. **Painel**: anotar CPU (modelo/vCPU), RAM do container, steal/uso,
   `server.properties` atual (view/simulation distance, autosave),
   lista de jars (ServerCore? BetterChunkLoading? spark?) **e de plugins
   Bukkit**, e se a UDP 25565 (VoiceChat) está liberada.
2. **Instalar o spark no servidor** (jar Forge/Bukkit conforme o Arclight
   aceitar) e rodar `/spark health`, `/spark tps` e
   `/spark profiler --timeout 300` com jogadores online. É ele que diz
   quem consome o tick (mod, plugin, pregen, entidade...). Sem isso, o
   resto é chute.
3. **Aplicar os preparados de 11/12** (se ainda não aplicados): copiar
   `user_jvm_args.txt` (com log de GC em `logs/gc.log`), `servercore.toml`
   (+ jar, se faltar) e `alltheleaks.json`; reiniciar fora de pico e
   acompanhar `/servercore status` sob carga.
4. **Baixar a simulation distance** (ex.: 10 → 6, mantendo view 10–12) no
   `server.properties` e reiniciar. É o corte de custo fixo mais barato;
   o ServerCore dynamic faz o resto sob pico.
5. **Pregen só fora de pico**: aplicar o `aurora_chunk_pregen.js` novo
   (pausa com > 4 online) via reload, e/ou rodar Chunky manual com o
   servidor vazio entre sessões.
6. **Recuperar histórico**: contar `Can't keep up!` por dia nos logs antes
   e depois de cada item — cadência de ~5 min denuncia o autosave; de
   ~10 min, o Starlium (sem config: só editando o jar ou com o autor).
7. **`Noezis`**: limpeza de POIs/entidades duplicadas conhecida desde
   26/11 — backup completo + janela de manutenção; não foi tocada.
8. **Se o painel mostrar steal alto / CPU fraca compartilhada**: upgrade
   de plano priorizando clock single-core alto (não RAM), ou migração de
   host. E avaliar, como decisão de gameplay, rodar **Forge puro** em vez
   de Arclight se os plugins Bukkit forem poucos/dispensáveis.
9. **Repetir esta sondagem** (TCP + status + eco de Ping, espaçada) depois
   de cada mudança: sucesso = connect/status na casa de dezenas de ms de
   forma estável, não só no mínimo.

## Pendências / decisões suas

- Specs da host e lista de mods/plugins **de verdade** do servidor
  (o repo só conhece o que o launcher distribui + `server-patch/`).
- Confirmar se ServerCore/`user_jvm_args.txt` de 11/12 já foram aplicados.
- Aprovar baixar simulation distance (muda alcance de farms/mobs distantes).
- Este lote ficou **sem commit** (regra do repo: commitar exige push na
  hora; fica a seu critério revisar antes).
