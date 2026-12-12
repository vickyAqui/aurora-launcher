// Aplica configuracoes de performance que aceitam reload, sem reiniciar.
// Cada comando roda em um tick separado para que um reload nao interrompa os demais.
// randomTickSpeed removido a pedido (nao forcar).
var auroraPerfApplyTick = 0

var auroraPerfComandos = [
    // 'betterchunkloading setsimdist 1', // DESATIVADO (teste spawn)
    // No ServerCore 1.20.1 o comando e `/servercore config reload`
    // (ServerCoreCommand.java:80); `/servercore reload` nao existe nessa versao
    // e falhava em silencio aqui. Fonte: README/codigo oficial do ServerCore.
    'servercore config reload'
]

ServerEvents.tick(event => {
    if (auroraPerfApplyTick >= auroraPerfComandos.length) return
    // Espera 2 ticks apos o carregamento do script.
    auroraPerfApplyTick++
    if (auroraPerfApplyTick < 3) return

    var cmd = auroraPerfComandos[auroraPerfApplyTick - 3]
    try {
        event.server.runCommandSilent(cmd)
        console.info('[aurora-perf-apply] executado: /' + cmd)
    } catch (e) {
        console.warn('[aurora-perf-apply] falha ao executar /' + cmd + ': ' + e)
    }
})
