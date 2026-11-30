// Scoreboard de times da Aurora — estilo servidor de minigames.
// Os numeros ficam em scoreboard vanilla; o mod cliente desenha o painel.

const KILLS_OBJ = 'aurora_kills'
const ELIMS_OBJ = 'aurora_elims'
const ENABLED_OBJ = 'aurora_enabled'
const TITLE = 'Arkanis Corrida'

const TEAMS = [
  { id: 'azul', name: 'Azul', color: 'blue' },
  { id: 'verde', name: 'Verde', color: 'green' },
  { id: 'amarelo', name: 'Amarelo', color: 'yellow' },
  { id: 'vermelho', name: 'Vermelho', color: 'red' }
]

const TEAM_IDS = TEAMS.map(t => t.id)

function ensureScoreboard(server) {
  if (!server) return
  const board = server.scoreboard

  if (!board.getObjective(KILLS_OBJ)) {
    server.runCommandSilent(`scoreboard objectives add ${KILLS_OBJ} dummy "${TITLE}"`)
  }
  if (!board.getObjective(ELIMS_OBJ)) {
    server.runCommandSilent(`scoreboard objectives add ${ELIMS_OBJ} dummy "Fantasmas"`)
  }
  if (!board.getObjective(ENABLED_OBJ)) {
    server.runCommandSilent(`scoreboard objectives add ${ENABLED_OBJ} dummy "Painel de times"`)
    // So na primeira criacao: ligado por padrao.
    server.runCommandSilent(`scoreboard players set global ${ENABLED_OBJ} 1`)
  }

  // O cliente esconde esta sidebar vanilla e desenha o painel estilizado.
  server.runCommandSilent(`scoreboard objectives setdisplay sidebar ${KILLS_OBJ}`)

  for (const team of TEAMS) {
    if (!board.getTeamNames().contains(team.id)) {
      server.runCommandSilent(`team add ${team.id}`)
    }
    server.runCommandSilent(`team modify ${team.id} color ${team.color}`)
    server.runCommandSilent(`team modify ${team.id} displayname "${team.name}"`)
    // add 0 cria a entrada se ela nao existir, sem apagar o placar atual.
    server.runCommandSilent(`scoreboard players add ${team.id} ${KILLS_OBJ} 0`)
    server.runCommandSilent(`scoreboard players add ${team.id} ${ELIMS_OBJ} 0`)
  }
}

// Garante que o placar exista logo no start e tambem depois de /kubejs reload.
ServerEvents.loaded(event => {
  ensureScoreboard(event.server)
})

setInterval(() => {
  ensureScoreboard(Utils.getServer())
}, 100)

function teamIdOf(entity) {
  if (!entity || !entity.getTeamId) return null
  const id = String(entity.getTeamId() || '').toLowerCase()
  return TEAM_IDS.indexOf(id) >= 0 ? id : null
}

EntityEvents.death(event => {
  const server = Utils.getServer()
  if (!server) return

  const victimTeam = teamIdOf(event.entity)
  if (victimTeam) {
    server.runCommandSilent(`scoreboard players add ${victimTeam} ${ELIMS_OBJ} 1`)
  }

  let killer = null
  try {
    killer = event.source && event.source.getEntity ? event.source.getEntity() : null
  } catch (e) {
    killer = null
  }
  const killerTeam = teamIdOf(killer)
  if (killerTeam && killerTeam !== victimTeam) {
    server.runCommandSilent(`scoreboard players add ${killerTeam} ${KILLS_OBJ} 1`)
  }
})

// Comandos uteis para o admin (vanilla):
//   /team join azul <jogador>
//   /scoreboard players set azul aurora_kills 0
//   /scoreboard players set azul aurora_elims 0
//   /kubejs reload server_scripts
