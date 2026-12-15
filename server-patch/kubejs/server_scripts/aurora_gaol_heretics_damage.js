// Dano no bioma Gaol of Heretics (mod The Deep Void).
//
// Enquanto o jogador estiver em "the_deep_void:gaol_of_heretics" ele perde 4
// coracoes (8 pontos de vida) a cada 2 segundos. O primeiro dano acontece no
// exato tick em que ele entra no bioma; se sair e voltar, o contador zera e ele
// leva o dano de entrada novamente.
//
// O dano e aplicado diretamente na vida com setHealth(). Ele nao passa pelo
// sistema de dano vanilla, portanto ignora armadura, encantamentos de protecao,
// resistencia, absorcao, invulnerabilidade (i-frames) e escudo.
// Nao existe imunidade de 0,5 s entre os danos: o intervalo e controlado so
// pelo contador deste script (40 ticks = 2 s).
// Jogadores em criativo ou espectador ficam de fora (o dano fica feio e nao
// faz sentido pra quem nao esta sobrevivendo).
//
// Comando de controle (somente OP, nivel 2):
//   /auroragaol on     - liga o dano
//   /auroragaol off    - desliga o dano
//   /auroragaol status - mostra o estado atual
// O estado fica salvo no NBT do servidor e sobrevive a reload/restart.
// O comando funciona ja apos /kubejs reload server_scripts, sem reiniciar.

const AURORA_GAOL_BIOMES = [
    'the_deep_void:gaol_of_heretics'
]
const AURORA_GAOL_CHECK_EVERY_TICKS = 20    // checa a cada 1 s (era 0,5 s; dano continua a cada 40 ticks)
const AURORA_GAOL_DAMAGE_EVERY_TICKS = 40   // 2 s entre cada dano
const AURORA_GAOL_DAMAGE_AMOUNT = 8         // 4 coracoes = 8 pontos de vida

const AURORA_GAOL_NBT_INSIDE = 'aurora_gaol_inside'
const AURORA_GAOL_NBT_LAST = 'aurora_gaol_last_dmg'
const AURORA_GAOL_NBT_OFF = 'aurora_gaol_off'

/** ID do bioma na posicao atual. */
function auroraGaolBiomeId(auroraPlayerArg) {
    const auroraKey = auroraPlayerArg.level.getBiome(auroraPlayerArg.blockPosition()).unwrapKey()
    return auroraKey.isPresent() ? String(auroraKey.get().location()) : ''
}

function auroraGaolIsTargetBiome(auroraBiomeId) {
    for (var i = 0; i < AURORA_GAOL_BIOMES.length; i++) {
        if (auroraBiomeId === AURORA_GAOL_BIOMES[i]) return true
    }
    return false
}

/**
 * O tickCount do servidor zera no restart, mas o NBT do jogador nao. Um valor
 * salvo maior que o tick atual e resto de sessao anterior: descarta e zera.
 */
function auroraGaolUltimoTick(auroraDataArg, auroraTickArg) {
    const auroraLast = auroraDataArg.getLong(AURORA_GAOL_NBT_LAST)
    if (auroraLast > auroraTickArg) {
        auroraDataArg.putLong(AURORA_GAOL_NBT_LAST, 0)
        return 0
    }
    return auroraLast
}

/** Estado global ligado/desligado, salvo no NBT do servidor. */
function auroraGaolAtivo(auroraServerArg) {
    return !auroraServerArg.persistentData.getBoolean(AURORA_GAOL_NBT_OFF)
}

/** Criativo e espectador nao levam dano. */
function auroraGaolPodeDanar(auroraPlayerArg) {
    return !auroraPlayerArg.isCreative() && !auroraPlayerArg.isSpectator()
}

/** Dano direto: ignora armadura, resistencia, absorcao, i-frames e escudo. */
function auroraGaolAplicarDano(auroraPlayerArg) {
    const auroraVida = auroraPlayerArg.getHealth()
    if (auroraVida <= 0) return
    auroraPlayerArg.setHealth(Math.max(0, auroraVida - AURORA_GAOL_DAMAGE_AMOUNT))
}

function auroraGaolAvaliar(auroraPlayerArg, auroraTickArg) {
    const auroraDentro = auroraGaolIsTargetBiome(auroraGaolBiomeId(auroraPlayerArg))
    const auroraData = auroraPlayerArg.persistentData
    const auroraLast = auroraGaolUltimoTick(auroraData, auroraTickArg)
    const auroraJaEstava = auroraData.getBoolean(AURORA_GAOL_NBT_INSIDE)

    if (!auroraDentro || !auroraGaolPodeDanar(auroraPlayerArg)) {
        if (auroraJaEstava) {
            auroraData.putBoolean(AURORA_GAOL_NBT_INSIDE, false)
            auroraData.putLong(AURORA_GAOL_NBT_LAST, 0)
        }
        return
    }

    const auroraDeveDanar = !auroraJaEstava || auroraLast <= 0 ||
        auroraTickArg - auroraLast >= AURORA_GAOL_DAMAGE_EVERY_TICKS

    if (auroraDeveDanar) {
        auroraGaolAplicarDano(auroraPlayerArg)
        auroraData.putBoolean(AURORA_GAOL_NBT_INSIDE, true)
        auroraData.putLong(AURORA_GAOL_NBT_LAST, auroraTickArg)
    }
}

PlayerEvents.tick(event => {
    const auroraPlayer = event.player

    if (!auroraGaolAtivo(auroraPlayer.server)) {
        const auroraData = auroraPlayer.persistentData
        if (auroraData.getBoolean(AURORA_GAOL_NBT_INSIDE)) {
            auroraData.putBoolean(AURORA_GAOL_NBT_INSIDE, false)
            auroraData.putLong(AURORA_GAOL_NBT_LAST, 0)
        }
        return
    }

    const auroraTick = auroraPlayer.server.tickCount
    if (auroraTick % AURORA_GAOL_CHECK_EVERY_TICKS !== 0) return

    try {
        auroraGaolAvaliar(auroraPlayer, auroraTick)
    } catch (auroraErr) {
        console.error('[aurora-gaol] ERRO em ' + auroraPlayer.profile.name + ': ' + auroraErr)
    }
})

function auroraGaolResponder(auroraSourceArg, auroraMsgArg) {
    try {
        auroraSourceArg.sendSuccess(Text.of(auroraMsgArg), false)
    } catch (auroraErr) {
        console.warn('[aurora-gaol] nao consegui responder ao comando: ' + auroraErr)
    }
}

function auroraGaolExecutar(auroraServerArg, auroraAcaoArg, auroraSourceArg) {
    if (auroraAcaoArg === 'on') {
        auroraServerArg.persistentData.putBoolean(AURORA_GAOL_NBT_OFF, false)
        auroraGaolResponder(auroraSourceArg, '[aurora-gaol] Dano do Gaol of Heretics ATIVADO.')
    } else if (auroraAcaoArg === 'off') {
        auroraServerArg.persistentData.putBoolean(AURORA_GAOL_NBT_OFF, true)
        auroraGaolResponder(auroraSourceArg, '[aurora-gaol] Dano do Gaol of Heretics DESATIVADO.')
    } else {
        var auroraEstado = auroraGaolAtivo(auroraServerArg) ? 'ATIVADO' : 'DESATIVADO'
        auroraGaolResponder(auroraSourceArg, '[aurora-gaol] Estado atual: ' + auroraEstado)
        auroraGaolResponder(auroraSourceArg, '[aurora-gaol] Biomas: ' + AURORA_GAOL_BIOMES.join(', '))
        auroraGaolResponder(auroraSourceArg, '[aurora-gaol] Criativo/espectador ficam isentos.')
    }
}

ServerEvents.commandRegistry(event => {
    const auroraCommands = event.commands

    event.register(
        auroraCommands.literal('auroragaol')
            .requires(auroraSource => auroraSource.hasPermission(2))
            .then(auroraCommands.literal('on').executes(auroraCtx =>
                auroraGaolExecutar(auroraCtx.source.server, 'on', auroraCtx.source)))
            .then(auroraCommands.literal('off').executes(auroraCtx =>
                auroraGaolExecutar(auroraCtx.source.server, 'off', auroraCtx.source)))
            .then(auroraCommands.literal('status').executes(auroraCtx =>
                auroraGaolExecutar(auroraCtx.source.server, 'status', auroraCtx.source)))
    )
})

ServerEvents.command(event => {
    var auroraAcao = ''
    var auroraSource = null

    try {
        var auroraInput = String(event.input || '').replace(/^\//, '').trim()
        var auroraPartes = auroraInput.split(/\s+/)
        if (auroraPartes[0].toLowerCase() !== 'auroragaol') return

        auroraAcao = auroraPartes.length > 1 ? auroraPartes[1].toLowerCase() : ''
        if (auroraAcao !== '' && auroraAcao !== 'on' && auroraAcao !== 'off' && auroraAcao !== 'status') return

        auroraSource = event.parseResults.context.source
        if (!auroraSource.hasPermission(2)) return

        auroraGaolExecutar(event.server, auroraAcao === '' ? 'status' : auroraAcao, auroraSource)
    } catch (auroraErr) {
        console.error('[aurora-gaol] ERRO no comando: ' + auroraErr)
        return
    }

    return event.cancel()
})
