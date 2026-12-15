// Diagnostico de TPS usando apenas JavaScript nativo (sem classes Java bloqueadas).
// Loga a media a cada ~610 ticks (30s) no latest.log. Nao altera o mundo.
//
// O que esta media e: o INTERVALO entre ticks (Date.now entre um ServerEvents.tick
// e o proximo), nao a duracao do tick. O servidor dorme para preencher os 50 ms
// do tick, entao intervalo saudavel fica em ~50 ms (= 20 TPS) mesmo com o tick
// ocupando so uma fracao disso. Acima de ~50,5 ms o servidor ja nao cabe no
// tick e o TPS cai para ~1000/intervalo. Para a duracao real do tick (MSPT de
// verdade, por mod) so com spark — este log e termometro, nao profiler.
var auroraDiagUltimo = 0
var auroraDiagSoma = 0
var auroraDiagCont = 0
var auroraDiagPior = 0

ServerEvents.tick(event => {
    var agora = Date.now()
    if (auroraDiagUltimo > 0) {
        var ms = agora - auroraDiagUltimo
        if (ms > 0 && ms < 60000) {
            auroraDiagSoma += ms
            auroraDiagCont++
            if (ms > auroraDiagPior) auroraDiagPior = ms
        }
    }
    auroraDiagUltimo = agora

    // 610 ticks (30,5 s) em vez de 600: evita alinhar com cleanup/locator/guard
    // no mesmo tick e concentrar varias linhas de log e trabalho em um so instante.
    if (event.server.tickCount % 610 !== 150 || auroraDiagCont === 0) return
    var media = auroraDiagSoma / auroraDiagCont
    var tps = Math.min(20, 1000 / media)
    var status = media <= 50.5 ? 'OK' : (media <= 70 ? 'ATENCAO' : 'LAG')
    console.info('[aurora-perf-diag] tick=' + event.server.tickCount +
        ' intervaloMs=' + media.toFixed(2) + ' TPS~' + tps.toFixed(1) +
        ' pior=' + auroraDiagPior.toFixed(0) +
        ' amostras=' + auroraDiagCont + ' (' + status + ')')
    auroraDiagSoma = 0
    auroraDiagCont = 0
    auroraDiagPior = 0
})
