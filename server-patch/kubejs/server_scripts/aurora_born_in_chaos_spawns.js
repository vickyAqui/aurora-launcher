// Controla o spawn natural dos mobs Born in Chaos no servidor.
//
// /bornspawns on permite o Born in Chaos somente nos biomas de Pesadelo.
// /bornspawns off bloqueia o mod em todos os biomas. A regra cobre spawn
// natural, spawner, ovo/summon e uma barreira na adição da entidade ao mundo.
// O estado persiste em server.persistentData.
//
// Todos os mobs do mod são reconhecidos pelo namespace/classe; não é necessária
// uma lista manual, então novas entidades do mod também entram no controle.
// O padrão é LIGADO: somente Pesadelo.
//
// Comandos (também funcionam no console do painel, sem a barra):
//   /bornspawns           mostra o estado e os contadores
//   /bornspawns on        permite spawn natural somente no Pesadelo
//   /bornspawns off       desliga todo spawn natural do Born in Chaos

var AURORA_BORN_SPAWNS_ENABLED = true
var AURORA_BORN_SPAWNS_NAMESPACE = 'born_in_chaos_v1'
var AURORA_BORN_SPAWNS_NBT = 'aurora_born_spawns_pesadelo_enabled'
var AURORA_BORN_SPAWNS_LEGACY_NBT = 'aurora_born_spawns_active'
var AURORA_BORN_SPAWNS_BIOMES = [
    'aurora_mortis:dominio_do_pesadelo',
    'aurora_mortis:dominio_de_olhos_do_pesadelo',
    'aurora_mortis:pesadelo'
]

var auroraBornSpawnsChecked = 0
var auroraBornSpawnsBlocked = 0
var auroraBornSpawnsStateLoaded = false
// Java.loadClass e caro no Rhino; evita repeti-lo em cada spawn natural.
var auroraBornSpawnsForgeRegistries = null

/** Le o toggle salvo no mundo (uma vez por carga do script). */
function auroraBornSpawnsLoadState(server) {
    if (auroraBornSpawnsStateLoaded || !server) return
    try {
        var data = server.persistentData
        if (data.contains(AURORA_BORN_SPAWNS_NBT)) {
            AURORA_BORN_SPAWNS_ENABLED = data.getBoolean(AURORA_BORN_SPAWNS_NBT)
        } else {
            // O comportamento solicitado agora é sempre Pesadelo-only por
            // padrão; estados das versões com outra semântica não são herdados.
            AURORA_BORN_SPAWNS_ENABLED = true
            data.putBoolean(AURORA_BORN_SPAWNS_NBT, AURORA_BORN_SPAWNS_ENABLED)
            if (data.contains(AURORA_BORN_SPAWNS_LEGACY_NBT) ||
                data.contains('aurora_born_spawns_enabled')) {
                console.info('[aurora-born-spawns] estado antigo migrado; modo somente Pesadelo ativado')
            }
        }
    } catch (e) {
        console.warn('[aurora-born-spawns] nao li o estado persistente: ' + e)
    }
    auroraBornSpawnsStateLoaded = true
}

/** Salva o toggle no mundo para sobreviver a reload/restart. */
function auroraBornSpawnsSaveState(server, enabled) {
    AURORA_BORN_SPAWNS_ENABLED = enabled
    auroraBornSpawnsStateLoaded = true
    try {
        if (server) server.persistentData.putBoolean(AURORA_BORN_SPAWNS_NBT, enabled)
    } catch (e) {
        console.warn('[aurora-born-spawns] nao salvei o estado persistente: ' + e)
    }
}

function auroraBornSpawnsBiomeId(level, pos) {
    try {
        var key = level.getBiome(pos).unwrapKey()
        if (key.isPresent()) return String(key.get().location())
    } catch (e) {
        // tenta fallback abaixo
    }
    try {
        // Fallback para ambientes onde unwrapKey() nao se comporta igual.
        return String(level.getBiome(pos).value())
    } catch (e2) {
        return ''
    }
}

function auroraBornSpawnsAllowed(biome) {
    if (!biome) return false
    for (var i = 0; i < AURORA_BORN_SPAWNS_BIOMES.length; i++) {
        if (biome === AURORA_BORN_SPAWNS_BIOMES[i]) return true
    }
    // Aceita variações/sub-biomas do domínio cujo ID ainda identifica
    // explicitamente Pesadelo; Realidade, Caos e demais domínios continuam fora.
    return biome.indexOf('aurora_mortis:') === 0 && biome.indexOf('pesadelo') !== -1
}

/** Id de registro da entidade, ex.: "born_in_chaos_v1:cultist". */
function auroraBornSpawnsEntityId(entity) {
    try {
        var rl = entity.getType().getRegistryName()
        if (rl != null) return String(rl)
    } catch (e) {
        // tenta as alternativas abaixo
    }
    try {
        if (!auroraBornSpawnsForgeRegistries) {
            auroraBornSpawnsForgeRegistries = Java.loadClass('net.minecraftforge.registries.ForgeRegistries')
        }
        var rl2 = auroraBornSpawnsForgeRegistries.ENTITIES.getKey(entity.getType())
        if (rl2 != null) return String(rl2)
    } catch (e2) {
        // última tentativa abaixo
    }
    try {
        return String(entity.getType())
    } catch (e3) {
        return ''
    }
}

function auroraBornSpawnsIsModMob(id, entity) {
    if (id.indexOf(AURORA_BORN_SPAWNS_NAMESPACE + ':') === 0) return true
    // MCreator usa pacote estável para todas as entidades do mod; cobre casos
    // em que Rhino não consegue ler o ResourceLocation do EntityType.
    try {
        return String(entity.getClass().getName()).indexOf('net.mcreator.borninchaosv.') === 0
    } catch (e) {
        return false
    }
}

EntityEvents.checkSpawn((event) => {
    if (!auroraBornSpawnsStateLoaded) {
        try {
            auroraBornSpawnsLoadState(event.getLevel().getServer())
        } catch (e0) {
            // mantém o padrão ativado até conseguir ler
        }
    }

    var auroraBornSpawnsCancelar = false
    try {
        // Aplica a regra a qualquer motivo de spawn (natural, spawner, estrutura,
        // ovo/summon quando o Forge expõe o check), não só NATURAL.
        var spawnType = String(event.getType().name())
        var entity = event.getEntity()
        var id = auroraBornSpawnsEntityId(entity)
        if (!auroraBornSpawnsIsModMob(id, entity)) return

        auroraBornSpawnsChecked++
        var level = event.getLevel()
        var pos = entity.blockPosition()

        var biome = ''
        try { biome = auroraBornSpawnsBiomeId(level, pos) } catch (e1) {}
        var permitido = AURORA_BORN_SPAWNS_ENABLED && auroraBornSpawnsAllowed(biome)

        // Marca o cancelamento antes de consultar dados opcionais: falhas no
        // diagnóstico nunca podem deixar passar mobs fora do Pesadelo.
        if (!permitido) {
            auroraBornSpawnsBlocked++
            auroraBornSpawnsCancelar = true
            if (auroraBornSpawnsBlocked <= 10 || auroraBornSpawnsBlocked % 100 === 0) {
                var dimBloqueio = '?'
                try { dimBloqueio = String(level.dimension().location()) } catch (e2) {}
                console.info('[aurora-born-spawns] BLOQUEADO ' + id +
                    ' motivo=' + spawnType + ' dim=' + dimBloqueio +
                    ' pos=' + pos + ' biome=' + (biome || '?') +
                    ' modo=' + (AURORA_BORN_SPAWNS_ENABLED ? 'somente_Pesadelo' : 'off') +
                    ' total=' + auroraBornSpawnsBlocked)
            }
        } else if (auroraBornSpawnsChecked <= 20 || auroraBornSpawnsChecked % 200 === 0) {
            var dimension = '?'
            var luz = '?'
            try { dimension = String(level.dimension().location()) } catch (e3) {}
            try { luz = String(level.getMaxLocalRawBrightness(pos)) } catch (e4) {}
            console.info('[aurora-born-spawns] PERMITIDO ' + id +
                ' dim=' + dimension + ' pos=' + pos + ' biome=' + biome +
                ' luz=' + luz + ' verificados=' + auroraBornSpawnsChecked)
        }
    } catch (e) {
        console.warn('[aurora-born-spawns] erro no evento: ' + e)
    }
    // Fora do try: cancel() lança exceção de controle do KubeJS.
    if (auroraBornSpawnsCancelar) return event.cancel()
})

// Última barreira para fontes que não passam pelo checkSpawn (por exemplo,
// spawn egg ou summon). Também impede que BiC fora do Pesadelo seja adicionado
// ao mundo caso algum mod contorne o check de posição.
EntityEvents.spawned((event) => {
    if (!auroraBornSpawnsStateLoaded) {
        try {
            auroraBornSpawnsLoadState(event.getLevel().getServer())
        } catch (e0) {
            // mantém o modo seguro: somente Pesadelo
        }
    }

    var auroraBornSpawnsCancelarAdd = false
    try {
        var entity = event.getEntity()
        var id = auroraBornSpawnsEntityId(entity)
        if (!auroraBornSpawnsIsModMob(id, entity)) return

        var level = event.getLevel()
        var pos = entity.blockPosition()
        var biome = auroraBornSpawnsBiomeId(level, pos)
        if (!AURORA_BORN_SPAWNS_ENABLED || !auroraBornSpawnsAllowed(biome)) {
            auroraBornSpawnsCancelarAdd = true
            var dimension = '?'
            try { dimension = String(level.dimension().location()) } catch (e1) {}
            console.info('[aurora-born-spawns] BLOQUEADO_ADD ' + id +
                ' dim=' + dimension + ' pos=' + pos + ' biome=' + (biome || '?') +
                ' modo=' + (AURORA_BORN_SPAWNS_ENABLED ? 'somente_Pesadelo' : 'off'))
        }
    } catch (e) {
        console.warn('[aurora-born-spawns] erro no filtro de adicao: ' + e)
    }
    // Fora do try: cancel() lança exceção de controle do KubeJS.
    if (auroraBornSpawnsCancelarAdd) return event.cancel()
})

/** Responde ao comando tanto no chat quanto no console do painel. */
function auroraBornSpawnsReply(source, msg) {
    try {
        source.sendSuccess(Text.of(msg), false)
    } catch (e) {
        console.info('[aurora-born-spawns] ' + msg)
    }
}

function auroraBornSpawnsStatus() {
    var status = AURORA_BORN_SPAWNS_ENABLED ? '§aATIVADO (somente Pesadelo)' : '§cDESATIVADO'
    return '§6[Aurora] Spawn natural do Born in Chaos: ' + status +
        ' §7| namespace: ' + AURORA_BORN_SPAWNS_NAMESPACE +
        ' | verificados: ' + auroraBornSpawnsChecked +
        ' | bloqueados: ' + auroraBornSpawnsBlocked
}

function auroraBornSpawnsCommand(source, acao) {
    // Garante o estado persistente mesmo se o primeiro spawn ainda nao ocorreu.
    try {
        auroraBornSpawnsLoadState(source.server)
    } catch (e) {
        // segue com o estado em memoria
    }
    if (acao === 'on') {
        auroraBornSpawnsSaveState(source.server, true)
        auroraBornSpawnsReply(source, '§a[Aurora] Born in Chaos ATIVADO somente nos biomas de Pesadelo.')
    } else if (acao === 'off') {
        auroraBornSpawnsSaveState(source.server, false)
        auroraBornSpawnsReply(source, '§c[Aurora] Spawn natural do Born in Chaos DESATIVADO em todos os biomas.')
    } else if (acao === 'status' || acao === '') {
        auroraBornSpawnsReply(source, auroraBornSpawnsStatus())
    } else {
        auroraBornSpawnsReply(source, '[aurora-born-spawns] Use /bornspawns on|off|status.')
    }
}

// Carrega o toggle salvo assim que o servidor/scripts ficam prontos.
ServerEvents.tick((event) => {
    if (!auroraBornSpawnsStateLoaded) {
        auroraBornSpawnsLoadState(event.server)
    }
})

// Registro normal (para /help e autocomplete após restart).
ServerEvents.commandRegistry((event) => {
    var literal = event.commands.literal

    event.register(literal('bornspawns')
        .requires((src) => src.hasPermission(2))
        .then(literal('on').executes((ctx) => {
            auroraBornSpawnsCommand(ctx.source, 'on')
            return 1
        }))
        .then(literal('off').executes((ctx) => {
            auroraBornSpawnsCommand(ctx.source, 'off')
            return 1
        }))
        .then(literal('status').executes((ctx) => {
            auroraBornSpawnsCommand(ctx.source, 'status')
            return 1
        }))
        .executes((ctx) => {
            auroraBornSpawnsCommand(ctx.source, 'status')
            return 1
        })
    )

    event.register(literal('aurorabornspawns')
        .requires((src) => src.hasPermission(2))
        .executes((ctx) => {
            auroraBornSpawnsCommand(ctx.source, 'status')
            return 1
        })
    )
})

// Interceptador: funciona na hora, sem restart, inclusive no console do painel.
ServerEvents.command((event) => {
    try {
        var auroraInput = String(event.input || '').replace(/^\/+/, '').trim()
        var auroraPartes = auroraInput.split(/\s+/)
        var auroraNome = auroraPartes[0].toLowerCase()
        if (auroraNome !== 'bornspawns' && auroraNome !== 'aurorabornspawns') return

        var auroraSource = event.parseResults.context.source
        if (!auroraSource.hasPermission(2)) return
        var auroraAcao = auroraPartes.length > 1 ? auroraPartes[1].toLowerCase() : 'status'
        auroraBornSpawnsCommand(auroraSource, auroraAcao)
    } catch (auroraErr) {
        console.error('[aurora-born-spawns] ERRO no comando: ' + auroraErr)
        return
    }
    // Fora do try: cancel() lança exceção de controle do KubeJS.
    return event.cancel()
})
