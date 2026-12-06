// Desativa hibernacao do Gummy Bear (AlexsCaves).
// Forca os ursos gummy a ficarem acordados (sem dormir/hibernar).

var AURORA_GUMMY_NO_SLEEP_EVERY = 20

ServerEvents.tick(event => {
    var server = event.server
    if (server.tickCount % AURORA_GUMMY_NO_SLEEP_EVERY !== 0) return
    try {
        // BearSleeping/SleepTime sao os campos NBT usados pelo GummyBearEntity.
        server.runCommandSilent("execute as @e[type=alexscaves:gummy_bear] run data merge entity @s {BearSleeping:0b,SleepTime:0}")
    } catch (e) {
        // silencioso: evita spam se a entidade/mod nao estiver carregado
    }
})

