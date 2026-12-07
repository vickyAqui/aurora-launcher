// aurora_born_night.js
// Deploy: /kubejs/server_scripts/aurora_born_night.js
//
// Mantem DimensaoMedo na meia-noite para o spawn natural do Born in Chaos na
// superficie. O predicado do mod exige luz <= 4 com ceu visivel (ou luz 0 sem
// ceu); a dimensao estava travada em 17:00 (DayTime 107000), com luz do ceu 15.
//
// No Arclight cada mundo do Multiverse vira uma dimensao `minecraft:<nome>`:
// DimensaoMedo -> `minecraft:dimensaomedo` (confirmado no log de boot).
//
// A checagem roda a cada 10 s: se o horario voltar para o dia (por comando,
// command block ou /time set day), reaplica a meia-noite. Como o ciclo diurno
// esta desligado nesse mundo, qualquer mudanca de horario e manual.
//
// Para travar outro mundo, basta adicionar em AURORA_NIGHT_LOCK:
//   'minecraft:overworld': 18000   // world principal (hoje travado em 07:00)
//   'minecraft:noezis': 18000

var AURORA_NIGHT_LOCK = {
    'minecraft:dimensaomedo': 18000
}

var AURORA_NIGHT_START_DELAY = 20   // ticks antes da primeira checagem
var AURORA_NIGHT_INTERVAL = 200     // ticks entre checagens (10 s)

var auroraNightTicks = 0

function auroraNightPhase(dayTime) {
    var phase = dayTime % 24000
    if (phase < 0) {
        phase += 24000
    }
    return phase
}

function auroraNightApply(event) {
    var it = event.server.getAllLevels().iterator()
    while (it.hasNext()) {
        var level = it.next()
        var id = String(level.dimension().location())
        if (!AURORA_NIGHT_LOCK.hasOwnProperty(id)) {
            continue
        }

        var phase = auroraNightPhase(level.getDayTime())
        if (phase >= 13000 && phase <= 23000) {
            continue
        }

        var antigo = level.getDayTime()
        var novo = Math.floor(antigo / 24000) * 24000 + AURORA_NIGHT_LOCK[id]
        level.setDayTime(novo)
        console.info('[aurora-born-night] ' + id + ': dayTime ' + antigo + ' -> ' + novo)
    }
}

ServerEvents.tick(event => {
    auroraNightTicks++
    if (auroraNightTicks < AURORA_NIGHT_START_DELAY) {
        return
    }
    if (auroraNightTicks % AURORA_NIGHT_INTERVAL !== 0) {
        return
    }
    auroraNightApply(event)
})
