# Scoreboard de times Aurora

Arquivo: `server_scripts/aurora_team_scoreboard.js`.

## Como funciona

- Cria os times `azul`, `verde`, `amarelo` e `vermelho` com as cores correspondentes.
- Cria os objetivos:
  - `aurora_kills` — total de kills do time (soma dos integrantes, mantido automaticamente);
  - `aurora_elims` — quantos integrantes do time foram eliminados (ícones de fantasma no painel).
- A cada morte de jogador:
  - soma 1 em `aurora_elims` do time da vítima;
  - soma 1 em `aurora_kills` do time do killer, se ele estiver em outro time.
- O mod cliente `aurora_sounds_client` lê esses objetivos e desenha o painel no canto,
  escondendo a sidebar vanilla apenas deste objetivo.

## Comandos do admin

```
/team join azul <jogador>
/team join verde <jogador>
/team join amarelo <jogador>
/team join vermelho <jogador>

/scoreboard players set azul aurora_kills 0
/scoreboard players set azul aurora_elims 0

/scoreboard players set global aurora_enabled 1
/scoreboard players set global aurora_enabled 0

/kubejs reload server_scripts
```

## Ativar/desativar

- **Por jogador:** aperte **F7** para abrir a interface interativa. Lá você liga/desliga
  o painel e muda a posição (direita/esquerda). A preferência fica em
  `config/aurora_vicky_scoreboard.json`.
- **No servidor:** `global aurora_enabled` liga/desliga para todos. Quando estiver `0`,
  nenhum cliente desenha o painel.

Para trocar o título, edite `TITLE` no script e dê reload.

## Instalação

- Servidor: coloque o script em `kubejs/server_scripts/` e rode `/kubejs reload server_scripts`.
- Cliente: instale `aurora_vicky-1.0.5.jar` (o painel vem dentro dele).
