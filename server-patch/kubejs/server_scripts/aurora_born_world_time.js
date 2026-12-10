// Reativa o ciclo normal de dia/noite do mundo principal para o spawn natural
// de mobs hostis na superfície. O TimeControl usa uma gamerule própria além da
// vanilla, então ambas precisam estar ligadas.
//
// Executa uma vez por carregamento do script e novamente após restart. Um
// /kubejs reload server_scripts aplica em quente, sem editar level.dat offline.

var auroraBornWorldTimeApplied = false

ServerEvents.tick((event) => {
    if (auroraBornWorldTimeApplied) return
    auroraBornWorldTimeApplied = true

    var commands = [
        'execute in minecraft:overworld run gamerule doDaylightCycle true',
        'execute in minecraft:overworld run gamerule doDaylightCycle_tc true'
    ]

    for (var i = 0; i < commands.length; i++) {
        try {
            var result = event.server.runCommand(commands[i])
            console.info('[aurora-born-time] ' + commands[i] + ' -> ' + result)
        } catch (e) {
            console.warn('[aurora-born-time] falha ao executar ' + commands[i] + ': ' + e)
        }
    }
})
