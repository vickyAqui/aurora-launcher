// Scoreboard de times da Aurora — estilo servidor de minigames.
// Os numeros ficam em scoreboard vanilla; o mod cliente desenha o painel.

const KILLS_OBJ = 'aurora_kills'
const ELIMS_OBJ = 'aurora_elims'
const ENABLED_OBJ = 'aurora_enabled'
const TITLE = 'Arkanis Corrida'

// Times sao criados pelo admin com /team add <id>; o script nao cria nenhum.
// O cliente associa os numeros ao time usando o id em minusculas. Para aceitar
// times criados com maiuscula/espaco, o script cria um "alias" em minusculas
// copiando o nome e a cor do time original.
const TEAM_ID_PATTERN = /^[a-z0-9_-]+$/

function normalizeTeamKey(raw) {
  return String(raw || '')
    .toLowerCase()
    .replace(/[^a-z0-9_-]+/g, '_')
    .replace(/^_+|_+$/g, '')
}

function teamInfo(server, raw) {
  const fallback = { display: raw, color: 'white' }
  try {
    const board = server && server.scoreboard
    const team = board && board.getTeam ? board.getTeam(raw) : null
    if (!team) return fallback

    let display = raw
    try {
      const dn = team.getDisplayName ? team.getDisplayName() : team.displayName
      if (dn) display = dn.getString ? String(dn.getString()) : String(dn)
    } catch (e) {}

    let color = 'white'
    try {
      const c = team.getColor ? team.getColor() : team.color
      if (c) {
        try { color = String(c.getName ? c.getName() : c.getSerializedName ? c.getSerializedName() : 'white').toLowerCase() } catch (e) {}
      }
    } catch (e) {}

    return { display: display || raw, color: color || 'white' }
  } catch (e) {
    return fallback
  }
}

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
  }
  // Painel religado em cada start/reload. Para desativar, troque o 1 por 0
  // aqui e de /kubejs reload server_scripts (o comando sozinho era sobrescrito).
  server.runCommandSilent(`scoreboard players set global ${ENABLED_OBJ} 1`)

  // Sidebar vanilla desativada: o painel estilizado do cliente (aurora_vicky) já mostra os times.
  // (Não usar setdisplay sidebar aqui, senão a sidebar da direita volta.)
  server.runCommandSilent('scoreboard objectives setdisplay sidebar')

  // Nao cria times para o admin: apenas espelha os times que ele ja criou.
  // Times com maiuscula/espaco ganham um alias em minusculas, porque e assim
  // que o cliente procura a cor e o nome no scoreboard. `add 0` nao apaga placar.
  const seen = {}
  const teamNames = board.getTeamNames().toArray()
  for (let i = 0; i < teamNames.length; i++) {
    const raw = String(teamNames[i])
    const key = normalizeTeamKey(raw)
    if (!key || !TEAM_ID_PATTERN.test(key) || seen[key]) continue
    seen[key] = true

    if (key !== raw) {
      if (!board.getTeamNames().contains(key)) {
        server.runCommandSilent(`team add ${key}`)
      }
      const info = teamInfo(server, raw)
      const display = String(info.display || raw).replace(/"/g, '\\"')
      server.runCommandSilent(`team modify ${key} color ${info.color}`)
      server.runCommandSilent(`team modify ${key} displayname "${display}"`)
    }

    server.runCommandSilent(`scoreboard players add ${key} ${KILLS_OBJ} 0`)
    server.runCommandSilent(`scoreboard players add ${key} ${ELIMS_OBJ} 0`)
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

function asName(entity) {
  if (!entity) return ''
  try {
    if (entity.username) return String(entity.username)
    if (entity.name && typeof entity.name === 'string') return String(entity.name)
    if (entity.getName) {
      const n = entity.getName()
      if (n && n.getString) return String(n.getString())
      return String(n)
    }
  } catch (e) {}
  return ''
}

function isKnownTeam(server, id) {
  if (!id || !TEAM_ID_PATTERN.test(id)) return false
  try {
    const board = server && server.scoreboard
    return !!board && !!board.getTeamNames && board.getTeamNames().contains(id)
  } catch (e) {
    return false
  }
}

function teamIdOf(server, entity) {
  if (!entity) return null
  try {
    // KubeJS player/entity wrappers
    let id = ''
    try { if (entity.teamId) id = String(entity.teamId) } catch (e) {}
    try { if (!id && entity.team && entity.team.id) id = String(entity.team.id) } catch (e) {}
    try { if (!id && entity.getTeamId) id = String(entity.getTeamId()) } catch (e) {}
    try { if (!id && entity.team && entity.team.getName) id = String(entity.team.getName()) } catch (e) {}
    id = String(id || '').toLowerCase()
    if (isKnownTeam(server, id)) return id

    // Fallback por nome no scoreboard (mais confiavel para players)
    const name = asName(entity)
    if (!name || !server || !server.scoreboard) return null
    const team = server.scoreboard.getPlayersTeam ? server.scoreboard.getPlayersTeam(String(name)) : null
    let tid = ''
    try { if (team && team.getName) tid = String(team.getName()) } catch (e) {}
    try { if (!tid && team && team.name) tid = String(team.name) } catch (e) {}
    try { if (!tid && team && team.id) tid = String(team.id) } catch (e) {}
    tid = String(tid || '').toLowerCase()
    return isKnownTeam(server, tid) ? tid : null
  } catch (e) {
    return null
  }
}

function handleDeath(event) {
  try {
    var mc = null
    try { mc = Utils.getServer() } catch (e) {}
    try { if (!mc && event && event.server) mc = event.server } catch (e) {}
    if (!mc) return

    var ent = event && event.entity
    if (!ent) return

    var isPlayer = false
    try { isPlayer = !!(ent.isPlayer && ent.isPlayer()) } catch (e) {}
    try { if (!isPlayer && ent.player) isPlayer = true } catch (e) {}
    try { if (!isPlayer) isPlayer = String(ent.type || '').indexOf('player') >= 0 } catch (e) {}

    var victimName = asName(ent)
    var victimTeam = teamIdOf(mc, ent)

    var killer = null
    try {
      var src = event.source
      if (src) {
        try { killer = src.actual } catch (e) {}
        try { if (!killer && src.player) killer = src.player } catch (e) {}
        try { if (!killer && src.getActual) killer = src.getActual() } catch (e) {}
        try { if (!killer && src.getPlayer) killer = src.getPlayer() } catch (e) {}
        try { if (!killer && src.getEntity) killer = src.getEntity() } catch (e) {}
      }
    } catch (e) {}

    var killerTeam = teamIdOf(mc, killer)
    var killerName = asName(killer)

    if (isPlayer || victimTeam || killerTeam) {
      console.info('[aurora-scoreboard] death victim=' + (victimName || ent.type || '?') + ' team=' + (victimTeam || '-') + ' killer=' + (killerName || '-') + ' killerTeam=' + (killerTeam || '-'))
    }

    if (victimTeam) {
      mc.runCommandSilent('scoreboard players add ' + victimTeam + ' ' + ELIMS_OBJ + ' 1')
    }
    if (killerTeam && killerTeam !== victimTeam) {
      mc.runCommandSilent('scoreboard players add ' + killerTeam + ' ' + KILLS_OBJ + ' 1')
      console.info('[aurora-scoreboard] kill +1 para ' + killerTeam + ' (vitima: ' + (victimTeam || 'sem-time') + ')')
    }
  } catch (e) {
    console.error('[aurora-scoreboard] erro no death handler: ' + e)
  }
}

EntityEvents.death(handleDeath)
try { if (typeof LivingEntityEvents !== 'undefined' && LivingEntityEvents.death) LivingEntityEvents.death(handleDeath) } catch (e) {}

// Comandos uteis para o admin (vanilla):
//   /team add roxo                        (use um id simples em minusculas)
//   /team modify roxo color purple
//   /team modify roxo displayname "Roxo"
//   /team join roxo <jogador>
//   /scoreboard players set roxo aurora_kills 0
//   /scoreboard players set roxo aurora_elims 0
//   /kubejs reload server_scripts
