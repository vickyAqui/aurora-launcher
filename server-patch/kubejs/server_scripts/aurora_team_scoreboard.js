// Scoreboard de times da Aurora — estilo servidor de minigames.
// Os numeros ficam em scoreboard vanilla; o mod cliente (aurora_vicky) desenha o painel.
//
// Times sao criados à mão pelo admin com /team add; este script NAO cria nenhum time.
// Ele só reconhece os 12 times da corrida mesmo com maiuscula/hifen/espaco
// (ex.: "Azul-Claro" -> chave canonica "azul_claro") e grava os placares nas chaves.
//
// SYNC COM O CLIENTE: no vanilla, quem entra so recebe os objetivos que estao em
// algum display slot (PlayerList.m_11273_ varre os 19 slots no login). Por isso os
// 3 objetivos ficam presos em slots:
//   sidebar    -> aurora_kills   (a sidebar vanilla e escondida pelo mixin do mod)
//   list       -> aurora_elims   (invisivel: os donos de score sao ids de time)
//   below_name -> aurora_enabled (invisivel pelo mesmo motivo)
// Nunca limpar esses slots, senao o cliente deixa de receber o painel no proximo login.

const KILLS_OBJ = 'aurora_kills';
const ELIMS_OBJ = 'aurora_elims';
const ENABLED_OBJ = 'aurora_enabled';
const TITLE = 'Arkanis Corrida';

const TEAMS = [
  { id: 'azul',        name: 'Azul' },
  { id: 'azul_claro',  name: 'Azul-Claro' },
  { id: 'ciano',       name: 'Ciano' },
  { id: 'branco',      name: 'Branco' },
  { id: 'rosa',        name: 'Rosa' },
  { id: 'roxo',        name: 'Roxo' },
  { id: 'verde',       name: 'Verde' },
  { id: 'verde_claro', name: 'Verde-Claro' },
  { id: 'preto',       name: 'Preto' },
  { id: 'vermelho',    name: 'Vermelho' },
  { id: 'amarelo',     name: 'Amarelo' },
  { id: 'laranja',     name: 'Laranja' }
];
const TEAM_BY_ID = {};
TEAMS.forEach(function (t) { TEAM_BY_ID[t.id] = t; });

function normalizeKey(raw) {
  return String(raw || '')
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, '_')
    .replace(/^_+|_+$/g, '');
}

// "Azul-Claro" / "Azul Claro" / "azul_claro" -> "azul_claro" (ou null se nao for um dos 12).
function canonicalTeamId(raw) {
  const key = normalizeKey(raw);
  return TEAM_BY_ID[key] ? key : null;
}

function existingCanonicalIds(server) {
  const found = {};
  try {
    const board = server && server.scoreboard;
    if (!board) return found;
    const names = board.getTeamNames().toArray();
    for (let i = 0; i < names.length; i++) {
      const id = canonicalTeamId(names[i]);
      if (id) found[id] = true;
    }
  } catch (e) {}
  return found;
}

function ensureScoreboard(server) {
  if (!server) return;
  const board = server.scoreboard;

  if (!board.getObjective(KILLS_OBJ)) {
    server.runCommandSilent('scoreboard objectives add ' + KILLS_OBJ + ' dummy "' + TITLE + '"');
  }
  if (!board.getObjective(ELIMS_OBJ)) {
    server.runCommandSilent('scoreboard objectives add ' + ELIMS_OBJ + ' dummy "Fantasmas"');
  }
  if (!board.getObjective(ENABLED_OBJ)) {
    server.runCommandSilent('scoreboard objectives add ' + ENABLED_OBJ + ' dummy "Painel de times"');
  }
  // Painel sempre ligado; o cliente ainda pode desligar pelo F7.
  server.runCommandSilent('scoreboard players set global ' + ENABLED_OBJ + ' 1');

  // Inicializa o placar (add 0 preserva o que ja existe) so para os times
  // criados a mao que casam com um dos 12 ids canonicos. Nao cria times.
  const existing = existingCanonicalIds(server);
  TEAMS.forEach(function (t) {
    if (!existing[t.id]) return;
    server.runCommandSilent('scoreboard players add ' + t.id + ' ' + KILLS_OBJ + ' 0');
    server.runCommandSilent('scoreboard players add ' + t.id + ' ' + ELIMS_OBJ + ' 0');
  });

  // Slots de exibicao = sincronizacao dos objetivos no login (ver comentario no topo).
  server.runCommandSilent('scoreboard objectives setdisplay sidebar ' + KILLS_OBJ);
  server.runCommandSilent('scoreboard objectives setdisplay list ' + ELIMS_OBJ);
  server.runCommandSilent('scoreboard objectives setdisplay below_name ' + ENABLED_OBJ);
}

// Garante o placar logo no start e reafirma depois de /kubejs reload (e a cada 5 s).
ServerEvents.loaded(event => {
  ensureScoreboard(event.server);
});

let auroraScoreboardTick = 0;
ServerEvents.tick(event => {
  auroraScoreboardTick++;
  if (auroraScoreboardTick % 100 !== 0) return;
  ensureScoreboard(event.server);
});

function asName(entity) {
  if (!entity) return '';
  try {
    if (entity.username) return String(entity.username);
    if (entity.name && typeof entity.name === 'string') return String(entity.name);
    if (entity.getName) {
      const n = entity.getName();
      if (n && n.getString) return String(n.getString());
      return String(n);
    }
  } catch (e) {}
  return '';
}

function teamIdOf(server, entity) {
  if (!entity) return null;
  try {
    // Time do jogador (os times criados a mao podem ter maiuscula/hifen: "Azul-Claro").
    let raw = '';
    try { if (entity.teamId) raw = String(entity.teamId); } catch (e) {}
    try { if (!raw && entity.team && entity.team.id) raw = String(entity.team.id); } catch (e) {}
    try { if (!raw && entity.getTeamId) raw = String(entity.getTeamId()); } catch (e) {}
    try { if (!raw && entity.team && entity.team.getName) raw = String(entity.team.getName()); } catch (e) {}
    let id = canonicalTeamId(raw);
    if (id) return id;

    // Fallback pelo nome do jogador no scoreboard.
    const name = asName(entity);
    if (!name || !server || !server.scoreboard) return null;
    const team = server.scoreboard.getPlayersTeam ? server.scoreboard.getPlayersTeam(String(name)) : null;
    let tid = '';
    try { if (team && team.getName) tid = String(team.getName()); } catch (e) {}
    try { if (!tid && team && team.name) tid = String(team.name); } catch (e) {}
    try { if (!tid && team && team.id) tid = String(team.id); } catch (e) {}
    return canonicalTeamId(tid);
  } catch (e) {
    return null;
  }
}

function handleDeath(event) {
  try {
    var mc = null;
    try { mc = Utils.getServer(); } catch (e) {}
    try { if (!mc && event && event.server) mc = event.server; } catch (e) {}
    if (!mc) return;

    var ent = event && event.entity;
    if (!ent) return;

    var isPlayer = false;
    try { isPlayer = !!(ent.isPlayer && ent.isPlayer()); } catch (e) {}
    try { if (!isPlayer && ent.player) isPlayer = true; } catch (e) {}
    try { if (!isPlayer) isPlayer = String(ent.type || '').indexOf('player') >= 0; } catch (e) {}

    var victimName = asName(ent);
    var victimTeam = teamIdOf(mc, ent);

    var killer = null;
    try {
      var src = event.source;
      if (src) {
        try { killer = src.actual; } catch (e) {}
        try { if (!killer && src.player) killer = src.player; } catch (e) {}
        try { if (!killer && src.getActual) killer = src.getActual(); } catch (e) {}
        try { if (!killer && src.getPlayer) killer = src.getPlayer(); } catch (e) {}
        try { if (!killer && src.getEntity) killer = src.getEntity(); } catch (e) {}
      }
    } catch (e) {}

    var killerTeam = teamIdOf(mc, killer);
    var killerName = asName(killer);

    if (isPlayer || victimTeam || killerTeam) {
      console.info('[aurora-scoreboard] death victim=' + (victimName || ent.type || '?') + ' team=' + (victimTeam || '-') + ' killer=' + (killerName || '-') + ' killerTeam=' + (killerTeam || '-'));
    }

    if (victimTeam) {
      mc.runCommandSilent('scoreboard players add ' + victimTeam + ' ' + ELIMS_OBJ + ' 1');
    }
    if (killerTeam && killerTeam !== victimTeam) {
      mc.runCommandSilent('scoreboard players add ' + killerTeam + ' ' + KILLS_OBJ + ' 1');
      console.info('[aurora-scoreboard] kill +1 para ' + killerTeam + ' (vitima: ' + (victimTeam || 'sem-time') + ')');
    }
  } catch (e) {
    console.error('[aurora-scoreboard] erro no death handler: ' + e);
  }
}

EntityEvents.death(handleDeath);
try { if (typeof LivingEntityEvents !== 'undefined' && LivingEntityEvents.death) LivingEntityEvents.death(handleDeath); } catch (e) {}

// Comandos uteis para o admin (vanilla):
//   /team join Azul-Claro <jogador>      (o script reconhece maiuscula/hifen automaticamente)
//   /scoreboard players set azul_claro aurora_kills 10
//   /kubejs reload server_scripts
