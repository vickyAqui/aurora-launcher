// Spawn natural dos mobs do Born in Chaos restrito ao bioma de pesadelo.
//
// Todos os mobs do mod (namespace `born_in_chaos_v1`, confirmado no mods.toml)
// podem nascer somente em:
//   - aurora_mortis:dominio_do_pesadelo
//   - aurora_mortis:dominio_de_olhos_do_pesadelo
//   - aurora_mortis:pesadelo
// Fora desses biomas o spawn natural é cancelado. Spawners, ovos de spawn e
// spawns vindos de chunks gerados não são afetados: só MobSpawnType.NATURAL.
//
// Como o namespace identifica todos os mobs do mod, não é necessário manter
// uma lista manual de entidades: mobs novos do mod entram automaticamente.
//
// Estado: o toggle fica salvo no persistentData do servidor, então sobrevive a
// /kubejs reload server_scripts e a restart. O padrão de fábrica é DESLIGADO
// (spawn normal do mod em qualquer bioma); /bornspawns on restringe ao Pesadelo.
//
// Comandos (também funcionam no console do painel, sem a barra):
//   /bornspawns           mostra o estado, os biomas liberados e os contadores
//   /bornspawns on        restringe o spawn natural ao bioma de Pesadelo
//   /bornspawns off       libera o spawn natural do mod em todos os biomas

var AURORA_BORN_SPAWNS_ENABLED = false
var AURORA_BORN_SPAWNS_NAMESPACE = 'born_in_chaos_v1'
var AURORA_BORN_SPAWNS_NBT = 'aurora_born_spawns_enabled'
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
            data.putBoolean(AURORA_BORN_SPAWNS_NBT, AURORA_BORN_SPAWNS_ENABLED)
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
    // Fallback robusto: qualquer bioma do Aurora Mortis cujo id contenha "pesadelo".
    // Cobre nomes como dominio_do_pesadelo / dominio_de_olhos_do_pesadelo e evita
    // falso bloqueio se o id exato variar.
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
            // mantem o padrao ate conseguir ler
        }
    }
    if (!AURORA_BORN_SPAWNS_ENABLED) return
    var auroraBornSpawnsCancelar = false
    try {
        // Só spawn natural do mundo; spawners e chunk gen ficam de fora.
        if (String(event.getType().name()) !== 'NATURAL') return
        var entity = event.getEntity()
        var id = auroraBornSpawnsEntityId(entity)
        if (!auroraBornSpawnsIsModMob(id, entity)) return

        auroraBornSpawnsChecked++
        if (auroraBornSpawnsChecked <= 3) {
            console.info('[aurora-born-spawns] detectado ' + id + ' (' +
                entity.getClass().getName() + ')')
        }
        var biome = auroraBornSpawnsBiomeId(event.getLevel(), entity.blockPosition())
        if (auroraBornSpawnsAllowed(biome)) {
            if (auroraBornSpawnsChecked <= 10 || auroraBornSpawnsChecked % 200 === 0) {
                console.info('[aurora-born-spawns] permitido ' + id + ' em ' + biome +
                    ' (verificados=' + auroraBornSpawnsChecked + ')')
            }
            return
        }

        auroraBornSpawnsBlocked++
        if (auroraBornSpawnsBlocked <= 10 || auroraBornSpawnsBlocked % 100 === 0) {
            console.info('[aurora-born-spawns] bloqueado ' + id + ' em ' + biome +
                ' (total ' + auroraBornSpawnsBlocked + ')')
        }
        auroraBornSpawnsCancelar = true
    } catch (e) {
        console.warn('[aurora-born-spawns] erro no evento: ' + e)
    }
    // Fora do try: cancel() lança exceção de controle do KubeJS.
    if (auroraBornSpawnsCancelar) return event.cancel()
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
    var status = AURORA_BORN_SPAWNS_ENABLED ? '§aRESTRITO AO PESADELO' : '§eLIBERADO (todos os biomas)'
    return '§6[Aurora] Born in Chaos spawn: ' + status +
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
        auroraBornSpawnsReply(source, '§a[Aurora] Spawn do Born in Chaos restrito ao Pesadelo (ativado).')
    } else if (acao === 'off') {
        auroraBornSpawnsSaveState(source.server, false)
        auroraBornSpawnsReply(source, '§e[Aurora] Restricao desativada: Born in Chaos nasce em todos os biomas.')
    } else if (acao === 'status' || acao === '') {
        auroraBornSpawnsReply(source, auroraBornSpawnsStatus())
        for (var i = 0; i < AURORA_BORN_SPAWNS_BIOMES.length; i++) {
            auroraBornSpawnsReply(source, '§7  liberado: ' + AURORA_BORN_SPAWNS_BIOMES[i])
        }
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
