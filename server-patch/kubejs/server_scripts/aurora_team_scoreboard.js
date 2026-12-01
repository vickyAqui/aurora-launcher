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

let auroraScoreboardTick = 0
ServerEvents.tick(event => {
  auroraScoreboardTick++
  if (auroraScoreboardTick % 100 !== 0) return
  ensureScoreboard(event.server)
})

function teamIdOf(server, entity) {
  if (!entity) return null
  try {
    // KubeJS player/entity wrappers
    let id = ''
    if (entity.teamId) id = String(entity.teamId)
    else if (entity.team && entity.team.id) id = String(entity.team.id)
    else if (entity.getTeamId) id = String(entity.getTeamId())
    id = id.toLowerCase()
    if (TEAM_IDS.indexOf(id) >= 0) return id

    // Fallback por nome no scoreboard (mais confiavel para players)
    const name = entity.username || entity.name || (entity.getName ? String(entity.getName().getString()) : '')
    if (!name || !server || !server.scoreboard) return null
    const team = server.scoreboard.getPlayersTeam ? server.scoreboard.getPlayersTeam(String(name)) : null
    const tid = team ? String(team.name || team.id || '').toLowerCase() : ''
    return TEAM_IDS.indexOf(tid) >= 0 ? tid : null
  } catch (e) {
    return null
  }
}

EntityEvents.death(event => {
  const server = Utils.getServer()
  if (!server) return

  const victimTeam = teamIdOf(server, event.entity)
  if (victimTeam) {
    server.runCommandSilent(`scoreboard players add ${victimTeam} ${ELIMS_OBJ} 1`)
  }

  let killer = null
  try {
    const src = event.source
    killer = src ? (src.actual || src.player || (src.getEntity ? src.getEntity() : null) || (src.getPlayer ? src.getPlayer() : null)) : null
  } catch (e) {
    killer = null
  }
  const killerTeam = teamIdOf(server, killer)
  if (killerTeam && killerTeam !== victimTeam) {
    server.runCommandSilent(`scoreboard players add ${killerTeam} ${KILLS_OBJ} 1`)
    console.log(`[aurora-scoreboard] kill +1 para ${killerTeam} (vitima: ${victimTeam || 'sem-time'})`)
  }
})

// Comandos uteis para o admin (vanilla):
//   /team join azul <jogador>
//   /scoreboard players set azul aurora_kills 0
//   /scoreboard players set azul aurora_elims 0
//   /kubejs reload server_scripts
