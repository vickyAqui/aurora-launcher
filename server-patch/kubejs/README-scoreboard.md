# Scoreboard de times Aurora

Arquivo: `server_scripts/aurora_team_scoreboard.js`.

## Como funciona

- **Não cria times automaticamente.** O admin cria os times com `/team add <id>`.
  Use ids em minúsculas (`a-z`, `0-9`, `_`, `-`), por exemplo `roxo` ou `verde-claro`.
  O nome bonito vai no `/team modify <id> displayname "Verde Claro"`.
- O script cria os objetivos e espelha no painel **todos** os times que existirem
  no scoreboard (mesmo os criados à mão), com a cor e o nome definidos no `/team modify`.
- Cria os objetivos:
  - `aurora_kills` — total de kills do time (soma dos integrantes, mantido automaticamente);
  - `aurora_elims` — quantos integrantes do time foram eliminados (ícones de fantasma no painel).
- A cada morte de jogador:
  - soma 1 em `aurora_elims` do time da vítima;
  - soma 1 em `aurora_kills` do time do killer, se ele estiver em outro time.
- O mod cliente `aurora_vicky` lê esses objetivos e desenha o painel no canto,
  escondendo a sidebar vanilla apenas deste objetivo.

## Comandos do admin

```
/team add roxo
/team modify roxo color purple
/team modify roxo displayname "Roxo"
/team join roxo <jogador>

/scoreboard players set roxo aurora_kills 0
/scoreboard players set roxo aurora_elims 0

/scoreboard players set global aurora_enabled 1
/scoreboard players set global aurora_enabled 0

/kubejs reload server_scripts
```

## Ativar/desativar

- **Por jogador:** aperte **F7** para abrir a interface interativa. Lá você liga/desliga
  o painel e muda a posição (direita/esquerda). A preferência fica em
  `config/aurora_vicky_scoreboard.json`.
- **No servidor:** o script religa `global aurora_enabled` para `1` em cada start/reload.
  Para desativar para todos, troque o `1` por `0` na linha do `ENABLED_OBJ` no script e rode
  `/kubejs reload server_scripts`. Um `/scoreboard players set global aurora_enabled 0`
  sozinho é sobrescrito no próximo reload.

Para trocar o título, edite `TITLE` no script e dê reload.

## Instalação

- Servidor: coloque o script em `kubejs/server_scripts/` e rode `/kubejs reload server_scripts`.
- Cliente: instale `aurora_vicky-1.0.5.jar` (o painel vem dentro dele).
