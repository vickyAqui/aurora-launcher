// Reforca a reducao da simulacao em runtime a cada 600 ticks (30s).
// Mantem a view distance em 12 (visao do jogador) e reduz so a simulacao.
// o carregamento de chunks leve mesmo apos trocas de dimensao/teleportes.
var auroraGuardTicks = 0

ServerEvents.tick(event => {
    auroraGuardTicks++
    // 617 ticks (~30,8 s): intervalo primo evita coincidir com diag/cleanup/locator.
    if (auroraGuardTicks % 617 !== 0) return
    try {
        // DESATIVADO (teste spawn): event.server.runCommandSilent('betterchunkloading setsimdist 1')
        console.info('[aurora-chunk-guard] reforco de simdist desativado (teste)')
    } catch (e) {
        console.warn('[aurora-chunk-guard] falha: ' + e)
    }
})
