# Fix de lag — deploy na host (15/12/2026)

Bundle completo para aplicar na host. Nada aqui foi aplicado ainda:
o servidor não foi tocado remotamente (só sondagem de rede leu o status).
Contexto completo: ver `docs/investigacao-host-ping-tps-2026-12-15.md` (medições e causas).

## 0. Antes de tudo

1. **Backup completo** (mundo inteiro + `config/` + `server.properties` +
   `user_jvm_args.txt` atual) pelo painel. Baixar uma cópia pra fora da host.
2. Escolher horário com poucos jogadores. Anotar no console, se possível:
   `/spark health` (se já existir) ou pelo menos `/tps` do Arclight/Bukkit.
3. Anotar as specs do painel (CPU, RAM) e os valores atuais de
   `view-distance`/`simulation-distance` no `server.properties`.

## 1. Arquivos (copiar para a raiz do servidor)

| Origem no repo | Destino na host | Ação |
| --- | --- | --- |
| `server-patch/mods/spark-1.10.53-forge.jar` | `mods/` | copiar (novo) |
| `server-patch/mods/servercore-forge-1.5.2+1.20.1.jar` | `mods/` | copiar (novo) |
| `server-patch/config/servercore.toml` | `config/` | substituir |
| `server-patch/config/alltheleaks.json` | `config/` | substituir |
| `server-patch/config/server.properties.prepared` | — | **não copiar o arquivo**; ajustar as 3 chaves no `server.properties` real (passo 2) |
| `server-patch/user_jvm_args.txt` | raiz | substituir (conferir heap abaixo) |
| `server-patch/kubejs/server_scripts/aurora_chunk_pregen.js` | `kubejs/server_scripts/` | substituir |
| `server-patch/kubejs/server_scripts/aurora_perf_diag.js` | `kubejs/server_scripts/` | substituir |
| `server-patch/kubejs/server_scripts/aurora_mortis_fronteira.js` | idem | substituir |
| `server-patch/kubejs/server_scripts/aurora_mortis_biomes.js` | idem | substituir |
| `server-patch/kubejs/server_scripts/aurora_dominio_musica.js` | idem | substituir |
| `server-patch/kubejs/server_scripts/aurora_crawler_nest_damage.js` | idem | substituir |
| `server-patch/kubejs/server_scripts/aurora_gaol_heretics_damage.js` | idem | substituir |

Hashes dos jars novos conferem com a Modrinth (registrados em
`server-patch/CHECKSUMS.txt`). Se o servidor já tiver ServerCore/spark de
outra versão, **substituir** pelo jar do bundle (não deixar duas cópias).

## 2. server.properties (só estas chaves)

- `view-distance=10` (era 12)
- `simulation-distance=6` (era 10 — conferir; é o maior corte de custo)
- `network-compression-threshold=256` (default; garantir que não está maior)

Detalhes e tradeoffs em `server-patch/config/server.properties.prepared`.
Não mexer em mais nada nesse arquivo.

## 3. JVM args

O `user_jvm_args.txt` preparado usa `-Xms6G -Xmx7G` para o container de
~9,4 GB conhecido. Se o plano atual tiver outra RAM, ajustar mantendo
~2 GB fora do heap (sistema + cache de página servem o mundo):
regra prática `Xmx = RAM do container − 2 GB` (mín. 4 G). Inclui log de
GC em `logs/gc.log` — é ele que prova pausas de GC depois do deploy.

## 4. Reiniciar e conferir (console)

1. Reiniciar fora de pico. Verme no boot: spark e ServerCore carregando;
   qualquer crash nessa etapa → rollback (passo 7), não insistir.
2. `/spark health` — anotar CPU/RAM/TPS/MSPT de referência.
3. `/servercore status` — dynamic deve mostrar os limites atuais;
   `/servercore config reload` reaplica a toml sem restart.
4. Com jogadores online (ideal 4+): `/spark profiler --timeout 300`,
   salvar o link. É o mapa do que ainda consome tick depois do fix.
5. `logs/gc.log`: pausas longas frequentes = heap apertado para o plano.

## 5. O que muda no jogo (combinar com os jogadores)

- **Entorno mais curto sob pico**: com o dynamic do ServerCore, view/sim
  distance descem temporariamente conforme o MSPT (alvo 35 ms) — o terreno
  pode "voltando a carregar" em horário cheio. Piso de view 6 / sim 2.
- **Pre-gen pausa com mais de 4 online**: exploração em grupo grande pode
  encontrar chunk gerando na hora (lag localizado), em vez de lag pra todo mundo.
- **Mobs distantes mais parados**: activation range (monstro >32 blocos de
  todo jogador ticka a cada 1 s). Perto continua igual.
- **Avisos de bioma/fronteira/música com até ~1 s a mais** de detecção
  (polling 10→20 ticks nos scripts KubeJS). Dano de crawler/gaol inalterado.
- Baseline de sim vira 6 (não 10): farms e spawns muito distantes param
  mais perto do jogador. Reversível no `server.properties`.

## 6. Verificar que funcionou

- `/spark tps` e `/spark health` em horário cheio: meta TPS ~20 sustentado,
  MSPT médio abaixo de ~35–40 ms.
- Contar `Can't keep up!` por dia no `latest.log` antes/depois; cadência
  de ~5 min que sobrar = autosave (esperado cair com menos chunks em sim);
  de ~10 min = Starlium hardcoded (sem config; só jar/autor).
- Sondagem externa repetida (TCP + status SLP + eco de ping, espaçada):
  sucesso = connect/status estáveis na casa de dezenas de ms, sem picos
  de segundos com poucos jogadores.
- Ping do launcher atualizado (bundle do repo) passa a mostrar a mediana
  dos ecos (~dezenas de ms), não mais o tempo de status.

## 7. Rollback (se algo quebrar no boot ou em jogo)

1. Remover `mods/spark-1.10.53-forge.jar` e `mods/servercore-forge-*.jar`.
2. Restaurar do backup: `server.properties`, `user_jvm_args.txt`, `config/`,
   e os scripts KubeJS listados no passo 1.
3. Reiniciar. O mundo não é tocado por este bundle (nada de edição de
   chunks/entidades) — o único item de mundo conhecido continua sendo a
   limpeza da dimensão `Noezis`, fora desta correção, com backup+mantenimiento.

## 8. Fora deste bundle (não esquecer)

- **UDP 25565 do VoiceChat** no painel: se estiver bloqueada, a voz cai
  sozinha (reconectar a cada ~35–45 s nos logs antigos) — parece instabilidade.
- **Launcher**: o ping novo entra na próxima build/release do launcher
  (sem bump feito aqui). Até lá, o cartão continua mostrando o ping antigo.
- Se `/spark profiler` mostrar a thread principal saturada mesmo leve
  (2–3 jogadores) e o painel mostrar steal/CPU fraca: é plano de host
  (priorizar clock single-core), não config.
