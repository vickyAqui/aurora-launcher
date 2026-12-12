// Música do Domínio de Realidade — toca ao entrar, para ao sair, e é
// controlável por comando de chat (/realidademusica).
//
// O QUE FAZ
// Quando um jogador entra de forma estável nos biomas de Realidade do mod
// Aurora Mortis (aurora_mortis:dominio_da_realidade e qualquer sub-bioma do
// domínio "realidade"), o servidor manda o cliente tocar UMA faixa escolhível
// em loop, só para aquele jogador. Ao sair do domínio, a faixa para. Nenhum
// outro domínio recebe música por este script.
//
// A faixa é escolhível — mas só entre sons que JÁ EXISTEM nos mods do pack
// (sound events registrados, ex.: aurora_mortis_lib:temaestacao, os temas
// dos domínios que o próprio Aurora Mortis Lib já traz). Nenhum .ogg é
// enviado nem cadastrado no painel para isto: o script lê o registro de
// sons do servidor (/realidademusica listar) e rejeita escolher/definir um
// ID que não esteja registrado. Formas de escolha, nesta ordem:
//   1. por jogador:  /realidademusica escolher <ns:path>  (salva no jogador)
//   2. global:       /realidademusica definir <ns:path>   (OP, salva no
//                    mundo, vale para quem não escolheu)
// Sem escolha, vale AURORA_DMUSICA_DEFAULT_TRACK abaixo; se ele não estiver
// registrado, o script usa o primeiro som de música já existente em vez de
// deixar o Domínio mudo (e avisa no console).
//
// CONTROLE (só comandos de chat, sem teclas nem HUD)
//   /realidademusica                 mostra estado, faixa e volume
//   /realidademusica status          idem
//   /realidademusica on              liga a música do domínio para você
//   /realidademusica off             desliga para você (e para de tocar agora)
//   /realidademusica pausar          pausa a faixa (retoma da mesma posição)
//   /realidademusica continuar       retoma a pausa / toca do início se parou
//   /realidademusica parar           encerra a faixa agora
//   /realidademusica volume <0-100>  volume da faixa para você
//   /realidademusica escolher <ns:path>  faixa só sua (som de mod já existente)
//   /realidademusica padrao          volta à faixa global do servidor
//   /realidademusica definir <ns:path>   (OP) faixa global para todos (existente)
//   /realidademusica listar          lista sons de música já registrados nos mods
//
// As preferências de cada jogador (ligado/pausado/volume/faixa) ficam no
// NBT dele e sobrevivem a restart; a faixa global fica no NBT do mundo.
//
// TRANSPORTE (como o servidor manda o cliente tocar/pausar)
// Pelo caminho do /playsound: pacotes de som vanilla para o jogador,
// interceptados no cliente pelo mod aurora_sounds_client. O caminho
// `dominio_musica_tocar/<ns>/<path>` codifica "tocar esta faixa de mod em
// loop": o cliente lê o .ogg de dentro do jar do mod (resolvendo o
// sounds.json quando o arquivo tem outro nome) e toca com loop, pausa e
// volume próprios. `pausar`/`continuar`/`parar`/`volume<0-100>` completam o
// controle. Cada envio confere o resultado: se o servidor não reconhecer o
// ID codificado, o script cai para o /playsound simples da faixa de mod
// (vanilla, uma vez, sem pausa — mas o /stopsound continua parando). Ver o
// PlaySoundMixin do cliente.
//
// ANTI-SPAM (mesma ideia do aurora_mortis_fronteira.js)
// Entrada só toca depois de 2 s estável no Domínio, e a saída só para depois
// de 2 s fora: quem fica andando na borda do bioma não liga/desliga a música
// toda hora. Ao logar já dentro do Domínio, a música começa após o mesmo
// 2 s. Este script é independente: não mexe nos avisos de OP nem de fronteira.
//
// Instalação: <servidor>/kubejs/server_scripts/
// Aplicar sem reiniciar: /kubejs reload server_scripts
// O registro normal (para /help e autocomplete) aparece após restart.
//
// NOTA: no Rhino do KubeJS, `const`/`let` vazam para o escopo global e
// colidem com os de outros scripts. Por isso todos os nomes internos levam
// o prefixo `auroraDmusica`/`AURORA_DMUSICA_`.

const AURORA_DMUSICA_NAMESPACE = 'aurora_mortis'
const AURORA_DMUSICA_CHECK_EVERY_TICKS = 10   // checa a cada 0,5 s
const AURORA_DMUSICA_ENTER_TICKS = 40         // 2 s dentro do Domínio para tocar
const AURORA_DMUSICA_EXIT_TICKS = 40          // 2 s fora do Domínio para parar
const AURORA_DMUSICA_DEFAULT_TRACK = 'aurora_mortis_lib:temaestacao' // tema que o Aurora Mortis Lib já traz; se não estiver registrado, vale o 1º som de música existente

// Sub-biomas de Realidade com nome próprio (sem "realidade" no caminho após
// tirar o dominio_da/do/de). Adicione aqui um ID completo por linha, se o mod
// ganhar um, ex.: 'aurora_mortis:realidade_sombria'.
const AURORA_DMUSICA_EXTRA_BIOMES = []

// NBT do jogador (strings '' = padrão, para não depender de contains()).
const AURORA_DMUSICA_NBT_DENTRO = 'aurora_dmusica_dentro'                 // long 0/1, estável
const AURORA_DMUSICA_NBT_PEND_ATIVO = 'aurora_dmusica_pendente_ativo'     // long 0/1
const AURORA_DMUSICA_NBT_PEND_PARA = 'aurora_dmusica_pendente_para'       // long 0/1, 1=dentro
const AURORA_DMUSICA_NBT_PEND_DESDE = 'aurora_dmusica_pendente_desde'     // long, tick
const AURORA_DMUSICA_NBT_LIGADO = 'aurora_dmusica_ligado'                 // '' padrão ligado, '0' desligado
const AURORA_DMUSICA_NBT_PAUSADO = 'aurora_dmusica_pausado'               // '1' pausado
const AURORA_DMUSICA_NBT_VOLUME = 'aurora_dmusica_volume'                 // '' = 100, senão 0..100
const AURORA_DMUSICA_NBT_FAIXA = 'aurora_dmusica_faixa'                   // '' = faixa global
const AURORA_DMUSICA_NBT_TOCANDO = 'aurora_dmusica_tocando'               // faixa pedida ao cliente agora

// NBT do mundo: faixa global escolhida por OP.
const AURORA_DMUSICA_NBT_GLOBAL = 'aurora_dmusica_faixa_global'

var auroraDmusicaGlobalCarregada = false
var auroraDmusicaGlobalValor = ''
var auroraDmusicaExistentesCache = null   // null = ainda não se sabe (pasta ilegível)
var auroraDmusicaExistentesAte = 0
var auroraDmusicaFallbackAvisado = false

/** Id do bioma onde o jogador está, ex.: "aurora_mortis:dominio_da_realidade" */
function auroraDmusicaBiomeIdAt(auroraDmusicaPlayer) {
    const auroraDmusicaKey = auroraDmusicaPlayer.level.getBiome(auroraDmusicaPlayer.blockPosition()).unwrapKey()
    return auroraDmusicaKey.isPresent() ? String(auroraDmusicaKey.get().location()) : 'minecraft:the_void'
}

/** true se o bioma é do Domínio de Realidade (dominio_da_realidade e afins). */
function auroraDmusicaEhRealidade(auroraDmusicaBiomeId) {
    if (AURORA_DMUSICA_EXTRA_BIOMES.indexOf(auroraDmusicaBiomeId) >= 0) return true
    if (!auroraDmusicaBiomeId.startsWith(AURORA_DMUSICA_NAMESPACE + ':')) return false

    const auroraDmusicaPath = auroraDmusicaBiomeId.substring(AURORA_DMUSICA_NAMESPACE.length + 1)
    // "dominio_da_realidade" -> "realidade"; "realidade" fica "realidade".
    return auroraDmusicaPath.replace(/^dominio_(da|do|de)_/, '') === 'realidade'
}

/** Nome seguro para montar o comando endereçado ao jogador. */
function auroraDmusicaNomeJogador(auroraDmusicaPlayer) {
    var auroraDmusicaNome = ''
    try {
        auroraDmusicaNome = String(auroraDmusicaPlayer.profile.name)
    } catch (auroraDmusicaErr) {
        return ''
    }
    return /^[A-Za-z0-9_]+$/.test(auroraDmusicaNome) ? auroraDmusicaNome : ''
}

/** Ejeta um comando silencioso; true se o servidor aceitou (retorno > 0). */
function auroraDmusicaEnviar(auroraDmusicaPlayer, auroraDmusicaComando) {
    try {
        return auroraDmusicaPlayer.server.runCommandSilent(auroraDmusicaComando) > 0
    } catch (auroraDmusicaErr) {
        console.warn('[aurora-dmusica] falha no comando: ' + auroraDmusicaComando + ' (' + auroraDmusicaErr + ')')
        return false
    }
}

/** Volume 0..100 do jogador em formato de comando (mínimo 0.01 na rede). */
function auroraDmusicaVolComando(auroraDmusicaVolume) {
    var auroraDmusicaVol = Math.max(0, Math.min(100, auroraDmusicaVolume))
    return String(Math.max(0.01, auroraDmusicaVol / 100))
}

/** Volume em % salvo do jogador ('' = 100). */
function auroraDmusicaVolumeDoJogador(auroraDmusicaPlayer) {
    var auroraDmusicaRaw = ''
    try {
        auroraDmusicaRaw = auroraDmusicaPlayer.persistentData.getString(AURORA_DMUSICA_NBT_VOLUME)
    } catch (auroraDmusicaErr) {
        return 100
    }
    if (!auroraDmusicaRaw) return 100
    var auroraDmusicaVol = parseInt(auroraDmusicaRaw, 10)
    if (isNaN(auroraDmusicaVol)) return 100
    return Math.max(0, Math.min(100, auroraDmusicaVol))
}

// ---------------------------------------------------------------------------
// Sons que já existem nos mods (registro de sound events do servidor)
// ---------------------------------------------------------------------------

/**
 * Lê o registro de sons do servidor (BuiltInRegistries.SOUND_EVENT, com
 * reserva para o ForgeRegistries) e devolve os IDs "namespace:path"
 * registrados, ordenados. null quando não foi possível ler (nesse caso
 * ninguém bloqueia a escolha por falta de lista). Cache de 30 s.
 */
function auroraDmusicaListarRegistrados(auroraDmusicaServer, auroraDmusicaForcar) {
    var auroraDmusicaAgora = Date.now()
    if (!auroraDmusicaForcar && auroraDmusicaAgora < auroraDmusicaExistentesAte) {
        return auroraDmusicaExistentesCache
    }
    auroraDmusicaExistentesAte = auroraDmusicaAgora + 30000

    var auroraDmusicaFontes = [
        { classe: 'net.minecraft.core.registries.BuiltInRegistries', campo: 'SOUND_EVENT' },
        { classe: 'net.minecraftforge.registries.ForgeRegistries', campo: 'SOUND_EVENTS' }
    ]

    for (var auroraDmusicaFonteI = 0; auroraDmusicaFonteI < auroraDmusicaFontes.length; auroraDmusicaFonteI++) {
        try {
            var auroraDmusicaRegCls = Java.tryLoadClass(auroraDmusicaFontes[auroraDmusicaFonteI].classe)
            if (!auroraDmusicaRegCls) continue
            var auroraDmusicaReg = auroraDmusicaRegCls[auroraDmusicaFontes[auroraDmusicaFonteI].campo]
            if (!auroraDmusicaReg) continue

            // Registry vanilla usa keySet(); o registro do Forge usa getKeys().
            var auroraDmusicaChaves = null
            try {
                auroraDmusicaChaves = auroraDmusicaReg.keySet()
            } catch (auroraDmusicaErrKeySet) {
                auroraDmusicaChaves = auroraDmusicaReg.getKeys()
            }
            if (!auroraDmusicaChaves) continue

            var auroraDmusicaIter = auroraDmusicaChaves.iterator()
            var auroraDmusicaAchados = []
            var auroraDmusicaGuard = 0
            while (auroraDmusicaIter.hasNext() && auroraDmusicaGuard++ < 20000) {
                auroraDmusicaAchados.push(String(auroraDmusicaIter.next()))
            }
            auroraDmusicaAchados.sort()
            auroraDmusicaExistentesCache = auroraDmusicaAchados
            return auroraDmusicaAchados
        } catch (auroraDmusicaErrReg) {
            console.warn('[aurora-dmusica] nao consegui ler ' + auroraDmusicaFontes[auroraDmusicaFonteI].classe + ': ' + auroraDmusicaErrReg)
        }
    }

    auroraDmusicaExistentesCache = null
    return null
}

/** true se o ID é plausível como som de música/tema de mod (para o listar). */
function auroraDmusicaEhMusical(auroraDmusicaTrackId) {
    if (auroraDmusicaTrackId.indexOf('aurora_mortis') === 0) return true
    return /music|disc|song|tema|theme|melod/.test(auroraDmusicaTrackId)
}

/** true se o ID está registrado (ou se o registro é desconhecido). */
function auroraDmusicaExiste(auroraDmusicaServer, auroraDmusicaTrack) {
    var auroraDmusicaLista = auroraDmusicaListarRegistrados(auroraDmusicaServer, false)
    if (!auroraDmusicaLista) return true
    for (var auroraDmusicaExI = 0; auroraDmusicaExI < auroraDmusicaLista.length; auroraDmusicaExI++) {
        if (auroraDmusicaLista[auroraDmusicaExI] === auroraDmusicaTrack) return true
    }
    return false
}

/**
 * Primeiro som de música já existente (ordenado): reserva quando o padrão/
 * global não está registrado. Prefere os temas do próprio Aurora Mortis.
 */
function auroraDmusicaPrimeiroMusical(auroraDmusicaLista) {
    for (var auroraDmusicaPriI = 0; auroraDmusicaPriI < auroraDmusicaLista.length; auroraDmusicaPriI++) {
        if (auroraDmusicaLista[auroraDmusicaPriI].indexOf('aurora_mortis') === 0) {
            return auroraDmusicaLista[auroraDmusicaPriI]
        }
    }
    for (var auroraDmusicaPriJ = 0; auroraDmusicaPriJ < auroraDmusicaLista.length; auroraDmusicaPriJ++) {
        if (auroraDmusicaEhMusical(auroraDmusicaLista[auroraDmusicaPriJ])) {
            return auroraDmusicaLista[auroraDmusicaPriJ]
        }
    }
    return auroraDmusicaLista.length ? auroraDmusicaLista[0] : ''
}

/** Resumo curto dos sons de música existentes, para mensagens de erro. */
function auroraDmusicaResumoExistentes(auroraDmusicaServer) {
    var auroraDmusicaLista = auroraDmusicaListarRegistrados(auroraDmusicaServer, false)
    if (!auroraDmusicaLista) return ''
    var auroraDmusicaIds = []
    for (var auroraDmusicaResI = 0; auroraDmusicaResI < auroraDmusicaLista.length && auroraDmusicaIds.length < 6; auroraDmusicaResI++) {
        if (auroraDmusicaEhMusical(auroraDmusicaLista[auroraDmusicaResI])) {
            auroraDmusicaIds.push(auroraDmusicaLista[auroraDmusicaResI])
        }
    }
    return auroraDmusicaIds.join(', ')
}

// ---------------------------------------------------------------------------
// Faixa global (NBT do mundo, carregada uma vez por carga do script)
// ---------------------------------------------------------------------------

/** Faixa global crua do NBT do mundo ('' se nunca foi definida por OP). */
function auroraDmusicaFaixaGlobalCrua(auroraDmusicaServer) {
    if (!auroraDmusicaGlobalCarregada) {
        auroraDmusicaGlobalCarregada = true
        try {
            auroraDmusicaGlobalValor = String(auroraDmusicaServer.persistentData.getString(AURORA_DMUSICA_NBT_GLOBAL) || '')
        } catch (auroraDmusicaErr) {
            auroraDmusicaGlobalValor = ''
        }
    }
    return auroraDmusicaGlobalValor || ''
}

/**
 * Faixa global efetiva, sempre um som já registrado quando o registro é
 * conhecido: global definida > padrão do script > 1º som de música existente.
 */
function auroraDmusicaFaixaGlobal(auroraDmusicaServer) {
    var auroraDmusicaCandidata = auroraDmusicaFaixaGlobalCrua(auroraDmusicaServer) || AURORA_DMUSICA_DEFAULT_TRACK
    var auroraDmusicaLista = auroraDmusicaListarRegistrados(auroraDmusicaServer, false)
    if (!auroraDmusicaLista || auroraDmusicaLista.length === 0) return auroraDmusicaCandidata

    for (var auroraDmusicaGlobI = 0; auroraDmusicaGlobI < auroraDmusicaLista.length; auroraDmusicaGlobI++) {
        if (auroraDmusicaLista[auroraDmusicaGlobI] === auroraDmusicaCandidata) return auroraDmusicaCandidata
    }

    var auroraDmusicaReserva = auroraDmusicaPrimeiroMusical(auroraDmusicaLista)
    if (!auroraDmusicaFallbackAvisado && auroraDmusicaReserva) {
        auroraDmusicaFallbackAvisado = true
        console.warn('[aurora-dmusica] faixa ' + auroraDmusicaCandidata + ' nao esta registrada nos mods; usando: ' +
            auroraDmusicaReserva + '. Para trocar: /realidademusica definir <ns:path> (veja /realidademusica listar)')
    }
    return auroraDmusicaReserva || auroraDmusicaCandidata
}

/** Salva a faixa global no mundo; vale na hora e após restart. */
function auroraDmusicaSalvarFaixaGlobal(auroraDmusicaServer, auroraDmusicaTrack) {
    auroraDmusicaGlobalCarregada = true
    auroraDmusicaGlobalValor = auroraDmusicaTrack
    try {
        auroraDmusicaServer.persistentData.putString(AURORA_DMUSICA_NBT_GLOBAL, auroraDmusicaTrack)
    } catch (auroraDmusicaErr) {
        console.warn('[aurora-dmusica] nao salvei a faixa global: ' + auroraDmusicaErr)
    }
}

// ---------------------------------------------------------------------------
// Preferências do jogador
// ---------------------------------------------------------------------------

function auroraDmusicaLigado(auroraDmusicaPlayer) {
    try {
        return auroraDmusicaPlayer.persistentData.getString(AURORA_DMUSICA_NBT_LIGADO) !== '0'
    } catch (auroraDmusicaErr) {
        return true
    }
}

function auroraDmusicaPausado(auroraDmusicaPlayer) {
    try {
        return auroraDmusicaPlayer.persistentData.getString(AURORA_DMUSICA_NBT_PAUSADO) === '1'
    } catch (auroraDmusicaErr) {
        return false
    }
}

/** Faixa efetiva: a escolhida pelo jogador (se ainda existir), ou a global. */
function auroraDmusicaFaixaDoJogador(auroraDmusicaPlayer) {
    var auroraDmusicaEscolha = ''
    try {
        auroraDmusicaEscolha = auroraDmusicaPlayer.persistentData.getString(AURORA_DMUSICA_NBT_FAIXA)
    } catch (auroraDmusicaErr) {
        auroraDmusicaEscolha = ''
    }
    if (auroraDmusicaEscolha && auroraDmusicaExiste(auroraDmusicaPlayer.server, auroraDmusicaEscolha)) {
        return auroraDmusicaEscolha
    }
    return auroraDmusicaFaixaGlobal(auroraDmusicaPlayer.server)
}

function auroraDmusicaTocando(auroraDmusicaPlayer) {
    try {
        return auroraDmusicaPlayer.persistentData.getString(AURORA_DMUSICA_NBT_TOCANDO) || ''
    } catch (auroraDmusicaErr) {
        return ''
    }
}

function auroraDmusicaMarcarTocando(auroraDmusicaPlayer, auroraDmusicaTrack) {
    try {
        auroraDmusicaPlayer.persistentData.putString(AURORA_DMUSICA_NBT_TOCANDO, auroraDmusicaTrack || '')
    } catch (auroraDmusicaErr) {
        // sem a marca, a saída só não sabe qual faixa encerrar
    }
}

// ---------------------------------------------------------------------------
// Envio ao cliente (com reserva para o /playsound simples)
// ---------------------------------------------------------------------------

/** Pede ao cliente para tocar a faixa efetiva em loop, no volume do jogador. */
function auroraDmusicaTocar(auroraDmusicaPlayer) {
    var auroraDmusicaNome = auroraDmusicaNomeJogador(auroraDmusicaPlayer)
    var auroraDmusicaTrack = auroraDmusicaFaixaDoJogador(auroraDmusicaPlayer)
    if (!auroraDmusicaNome || !auroraDmusicaTrack) return false

    var auroraDmusicaVol = auroraDmusicaVolComando(auroraDmusicaVolumeDoJogador(auroraDmusicaPlayer))
    // A faixa é um som de mod "ns:path"; no caminho codificado ela vai depois
    // da barra: aurora_mortis:dominio_musica_tocar/<ns>/<path>. O cliente lê
    // o .ogg de dentro do jar do mod e toca em loop com pausa/volume.
    var auroraDmusicaOk = auroraDmusicaEnviar(auroraDmusicaPlayer,
        'playsound aurora_mortis:dominio_musica_tocar/' + auroraDmusicaTrack +
        ' master ' + auroraDmusicaNome + ' ' + auroraDmusicaVol + ' 1')
    if (!auroraDmusicaOk) {
        // Reserva: /playsound simples da faixa de mod (vanilla, uma vez).
        auroraDmusicaOk = auroraDmusicaEnviar(auroraDmusicaPlayer,
            'playsound ' + auroraDmusicaTrack +
            ' master ' + auroraDmusicaNome + ' ' + auroraDmusicaVol + ' 1')
    }
    if (auroraDmusicaOk) {
        auroraDmusicaMarcarTocando(auroraDmusicaPlayer, auroraDmusicaTrack)
    } else {
        console.warn('[aurora-dmusica] servidor nao aceitou tocar ' + auroraDmusicaTrack +
            ' para ' + auroraDmusicaNome + ' (som registrado nos mods?)')
    }
    return auroraDmusicaOk
}

/** Encerra a faixa no cliente (parar de vez, não pausa). */
function auroraDmusicaPararCliente(auroraDmusicaPlayer) {
    var auroraDmusicaNome = auroraDmusicaNomeJogador(auroraDmusicaPlayer)
    var auroraDmusicaTrack = auroraDmusicaTocando(auroraDmusicaPlayer)
    if (!auroraDmusicaNome) return

    var auroraDmusicaOk = auroraDmusicaEnviar(auroraDmusicaPlayer,
        'playsound aurora_mortis:dominio_musica_parar master ' + auroraDmusicaNome + ' 1 1')
    if (!auroraDmusicaOk && auroraDmusicaTrack) {
        // Reserva: /stopsound da faixa (o cliente pausa faixas em loop).
        auroraDmusicaEnviar(auroraDmusicaPlayer,
            'stopsound ' + auroraDmusicaNome + ' master ' + auroraDmusicaTrack)
    }
    auroraDmusicaMarcarTocando(auroraDmusicaPlayer, '')
}

/** Pausa a faixa no cliente, mantendo a posição. */
function auroraDmusicaPausarCliente(auroraDmusicaPlayer) {
    var auroraDmusicaNome = auroraDmusicaNomeJogador(auroraDmusicaPlayer)
    if (!auroraDmusicaNome) return

    var auroraDmusicaOk = auroraDmusicaEnviar(auroraDmusicaPlayer,
        'playsound aurora_mortis:dominio_musica_pausar master ' + auroraDmusicaNome + ' 1 1')
    if (!auroraDmusicaOk) {
        var auroraDmusicaTrack = auroraDmusicaTocando(auroraDmusicaPlayer)
        if (auroraDmusicaTrack) {
            auroraDmusicaEnviar(auroraDmusicaPlayer,
                'stopsound ' + auroraDmusicaNome + ' master ' + auroraDmusicaTrack)
        }
    }
}

/** Retoma a faixa pausada no cliente (ou começa do início se foi encerrada). */
function auroraDmusicaContinuarCliente(auroraDmusicaPlayer) {
    var auroraDmusicaNome = auroraDmusicaNomeJogador(auroraDmusicaPlayer)
    if (!auroraDmusicaNome) return

    if (!auroraDmusicaTocando(auroraDmusicaPlayer)) {
        auroraDmusicaTocar(auroraDmusicaPlayer)
        return
    }
    var auroraDmusicaOk = auroraDmusicaEnviar(auroraDmusicaPlayer,
        'playsound aurora_mortis:dominio_musica_continuar master ' + auroraDmusicaNome + ' 1 1')
    if (!auroraDmusicaOk) {
        var auroraDmusicaTrack = auroraDmusicaTocando(auroraDmusicaPlayer)
        var auroraDmusicaVol = auroraDmusicaVolComando(auroraDmusicaVolumeDoJogador(auroraDmusicaPlayer))
        auroraDmusicaEnviar(auroraDmusicaPlayer,
            'playsound ' + auroraDmusicaTrack +
            ' master ' + auroraDmusicaNome + ' ' + auroraDmusicaVol + ' 1')
    }
}

/** Aplica o volume salvo à faixa em andamento, sem reiniciá-la. */
function auroraDmusicaAplicarVolume(auroraDmusicaPlayer) {
    var auroraDmusicaNome = auroraDmusicaNomeJogador(auroraDmusicaPlayer)
    if (!auroraDmusicaNome || !auroraDmusicaTocando(auroraDmusicaPlayer)) return

    var auroraDmusicaVol = auroraDmusicaVolumeDoJogador(auroraDmusicaPlayer)
    var auroraDmusicaVolStr = ('00' + auroraDmusicaVol).slice(-2)
    if (auroraDmusicaVol >= 100) auroraDmusicaVolStr = '100'

    var auroraDmusicaOk = auroraDmusicaEnviar(auroraDmusicaPlayer,
        'playsound aurora_mortis:dominio_musica_volume' + auroraDmusicaVolStr +
        ' master ' + auroraDmusicaNome + ' 1 1')
    if (!auroraDmusicaOk) {
        // Reserva: /playsound da faixa só ajusta o ganho no cliente em loop.
        var auroraDmusicaVolCmd = auroraDmusicaVolComando(auroraDmusicaVolumeDoJogador(auroraDmusicaPlayer))
        auroraDmusicaEnviar(auroraDmusicaPlayer,
            'playsound ' + auroraDmusicaTocando(auroraDmusicaPlayer) +
            ' master ' + auroraDmusicaNome + ' ' + auroraDmusicaVolCmd + ' 1')
    }
}

/** Começa a tocar se o jogador quer música ligada e não está pausado. */
function auroraDmusicaTalvezTocar(auroraDmusicaPlayer) {
    if (!auroraDmusicaLigado(auroraDmusicaPlayer)) return
    if (auroraDmusicaPausado(auroraDmusicaPlayer)) return
    auroraDmusicaTocar(auroraDmusicaPlayer)
}

/** Troca a faixa em andamento (se houver) pela efetiva, respeitando as prefs. */
function auroraDmusicaTrocarFaixaSeTocando(auroraDmusicaPlayer) {
    var auroraDmusicaData = auroraDmusicaPlayer.persistentData
    var auroraDmusicaDentro = false
    try {
        auroraDmusicaDentro = auroraDmusicaData.getLong(AURORA_DMUSICA_NBT_DENTRO) !== 0
    } catch (auroraDmusicaErr) {
        auroraDmusicaDentro = false
    }
    if (auroraDmusicaTocando(auroraDmusicaPlayer)) {
        auroraDmusicaPararCliente(auroraDmusicaPlayer)
    }
    if (auroraDmusicaDentro) auroraDmusicaTalvezTocar(auroraDmusicaPlayer)
}

// ---------------------------------------------------------------------------
// Detecção de entrada/saída do Domínio (máquina de estados com debounce)
// ---------------------------------------------------------------------------

function auroraDmusicaLimparPendente(auroraDmusicaData) {
    auroraDmusicaData.putLong(AURORA_DMUSICA_NBT_PEND_ATIVO, 0)
    auroraDmusicaData.putLong(AURORA_DMUSICA_NBT_PEND_PARA, 0)
    auroraDmusicaData.putLong(AURORA_DMUSICA_NBT_PEND_DESDE, 0)
}

/**
 * `dentro` é o estado estável (já tocando/parado por ele). Quando o bioma
 * muda, o novo estado fica pendente até completar o debounce: 2 s dentro
 * para tocar, 2 s fora para parar. Andar na borda não liga/desliga à toa.
 */
function auroraDmusicaCheck(auroraDmusicaPlayer, auroraDmusicaTick) {
    const auroraDmusicaDentroAgora = auroraDmusicaEhRealidade(auroraDmusicaBiomeIdAt(auroraDmusicaPlayer))
    const auroraDmusicaData = auroraDmusicaPlayer.persistentData
    const auroraDmusicaEstavel = auroraDmusicaData.getLong(AURORA_DMUSICA_NBT_DENTRO) !== 0

    if (auroraDmusicaDentroAgora === auroraDmusicaEstavel) {
        if (auroraDmusicaData.getLong(AURORA_DMUSICA_NBT_PEND_ATIVO) !== 0) {
            auroraDmusicaLimparPendente(auroraDmusicaData)
        }
        return
    }

    // Novo candidato (ou bioma oscilando): (re)inicia a contagem.
    if (auroraDmusicaData.getLong(AURORA_DMUSICA_NBT_PEND_ATIVO) === 0 ||
        auroraDmusicaData.getLong(AURORA_DMUSICA_NBT_PEND_PARA) !== (auroraDmusicaDentroAgora ? 1 : 0)) {
        auroraDmusicaData.putLong(AURORA_DMUSICA_NBT_PEND_PARA, auroraDmusicaDentroAgora ? 1 : 0)
        auroraDmusicaData.putLong(AURORA_DMUSICA_NBT_PEND_DESDE, auroraDmusicaTick)
        auroraDmusicaData.putLong(AURORA_DMUSICA_NBT_PEND_ATIVO, 1)
        return
    }

    var auroraDmusicaDesde = auroraDmusicaData.getLong(AURORA_DMUSICA_NBT_PEND_DESDE)
    if (auroraDmusicaDesde > auroraDmusicaTick) {
        // Resto de uma sessão anterior do servidor: recomeça a contagem.
        auroraDmusicaData.putLong(AURORA_DMUSICA_NBT_PEND_DESDE, auroraDmusicaTick)
        return
    }

    const auroraDmusicaPrecisa = auroraDmusicaDentroAgora
        ? AURORA_DMUSICA_ENTER_TICKS
        : AURORA_DMUSICA_EXIT_TICKS
    if (auroraDmusicaTick - auroraDmusicaDesde < auroraDmusicaPrecisa) return

    // Candidato firme: confirma a transição.
    auroraDmusicaLimparPendente(auroraDmusicaData)
    auroraDmusicaData.putLong(AURORA_DMUSICA_NBT_DENTRO, auroraDmusicaDentroAgora ? 1 : 0)

    if (auroraDmusicaDentroAgora) {
        auroraDmusicaTalvezTocar(auroraDmusicaPlayer)
    } else if (auroraDmusicaTocando(auroraDmusicaPlayer)) {
        auroraDmusicaPararCliente(auroraDmusicaPlayer)
    }
}

// Ao entrar no servidor, começa fora: quem loga dentro do Domínio ouve a
// faixa após o debounce, e a marca da sessão anterior não engana a saída.
PlayerEvents.loggedIn(event => {
    try {
        const auroraDmusicaData = event.player.persistentData
        auroraDmusicaData.putLong(AURORA_DMUSICA_NBT_DENTRO, 0)
        auroraDmusicaLimparPendente(auroraDmusicaData)
        auroraDmusicaData.putString(AURORA_DMUSICA_NBT_TOCANDO, '')
    } catch (auroraDmusicaErr) {
        console.error('[aurora-dmusica] ERRO ao resetar no login: ' + auroraDmusicaErr)
    }
})

PlayerEvents.tick(event => {
    const auroraDmusicaPlayer = event.player
    const auroraDmusicaTick = auroraDmusicaPlayer.server.tickCount

    if (auroraDmusicaTick % AURORA_DMUSICA_CHECK_EVERY_TICKS !== 0) return

    try {
        auroraDmusicaCheck(auroraDmusicaPlayer, auroraDmusicaTick)
    } catch (auroraDmusicaErr) {
        console.error('[aurora-dmusica] ERRO em ' + auroraDmusicaPlayer.profile.name + ': ' + auroraDmusicaErr)
    }
})

// ---------------------------------------------------------------------------
// Comando /realidademusica
// ---------------------------------------------------------------------------

function auroraDmusicaResponder(auroraDmusicaSource, auroraDmusicaMsg) {
    try {
        auroraDmusicaSource.sendSuccess(Text.of(auroraDmusicaMsg), false)
    } catch (auroraDmusicaErr) {
        console.info('[aurora-dmusica] ' + auroraDmusicaMsg)
    }
}

/** Encontra o jogador (wrapper KubeJS) pela UUID da origem do comando. */
function auroraDmusicaJogadorDaOrigem(auroraDmusicaServer, auroraDmusicaUuid) {
    if (!auroraDmusicaUuid) return null
    var auroraDmusicaJogadores = auroraDmusicaServer.players
    for (var auroraDmusicaI = 0; auroraDmusicaI < auroraDmusicaJogadores.size(); auroraDmusicaI++) {
        var auroraDmusicaJogador = auroraDmusicaJogadores.get(auroraDmusicaI)
        try {
            if (String(auroraDmusicaJogador.profile.id).toLowerCase() === auroraDmusicaUuid) return auroraDmusicaJogador
        } catch (auroraDmusicaErr) {
            // jogador sem uuid legível
        }
    }
    return null
}

function auroraDmusicaEntidadeDaOrigem(auroraDmusicaSource) {
    var auroraDmusicaEntidade = null
    try {
        auroraDmusicaEntidade = auroraDmusicaSource.getEntity()
    } catch (auroraDmusicaErr) {
        try {
            auroraDmusicaEntidade = auroraDmusicaSource.entity
        } catch (auroraDmusicaErr2) {
            auroraDmusicaEntidade = null
        }
    }
    if (!auroraDmusicaEntidade) return null
    var auroraDmusicaUuid = ''
    try {
        auroraDmusicaUuid = String(auroraDmusicaEntidade.getUUID()).toLowerCase()
    } catch (auroraDmusicaErr3) {
        try {
            auroraDmusicaUuid = String(auroraDmusicaEntidade.uuid).toLowerCase()
        } catch (auroraDmusicaErr4) {
            auroraDmusicaUuid = ''
        }
    }
    return auroraDmusicaUuid
}

/** ID de faixa válido: "namespace:path" de mod, sem o prefixo reservado. */
function auroraDmusicaTrackValida(auroraDmusicaRaw) {
    var auroraDmusicaTrack = String(auroraDmusicaRaw || '').toLowerCase()
    if (!/^[a-z0-9_.-]+:[a-z0-9_.\/-]+$/.test(auroraDmusicaTrack)) return null
    if (auroraDmusicaTrack.indexOf('aurora_mortis:dominio_musica_') === 0) return null
    return auroraDmusicaTrack
}

function auroraDmusicaAjuda(auroraDmusicaSource) {
    auroraDmusicaResponder(auroraDmusicaSource, '§6[Aurora] Música do Domínio de Realidade — §f/realidademusica')
    auroraDmusicaResponder(auroraDmusicaSource, '§7on|off §8— liga/desliga para você · §7pausar|continuar|parar')
    auroraDmusicaResponder(auroraDmusicaSource, '§7volume <0-100> §8— volume da faixa · §7escolher <id> §8— faixa só sua')
    auroraDmusicaResponder(auroraDmusicaSource, '§7padrao §8— volta à faixa global · §7definir <id> §8— (OP) faixa global')
    auroraDmusicaResponder(auroraDmusicaSource, '§7listar §8— mostra os sons de música que os mods já registram')
}

function auroraDmusicaStatus(auroraDmusicaSource, auroraDmusicaPlayer) {
    var auroraDmusicaData = auroraDmusicaPlayer.persistentData
    var auroraDmusicaDentro = false
    try {
        auroraDmusicaDentro = auroraDmusicaData.getLong(AURORA_DMUSICA_NBT_DENTRO) !== 0
    } catch (auroraDmusicaErr) {
        auroraDmusicaDentro = false
    }

    var auroraDmusicaEscolha = ''
    try {
        auroraDmusicaEscolha = auroraDmusicaData.getString(AURORA_DMUSICA_NBT_FAIXA) || ''
    } catch (auroraDmusicaErr2) {
        auroraDmusicaEscolha = ''
    }

    var auroraDmusicaEstado = 'parada'
    if (!auroraDmusicaLigado(auroraDmusicaPlayer)) {
        auroraDmusicaEstado = '§cdesligada para você'
    } else if (auroraDmusicaTocando(auroraDmusicaPlayer)) {
        auroraDmusicaEstado = auroraDmusicaPausado(auroraDmusicaPlayer) ? '§epausada' : '§atocando'
    } else if (auroraDmusicaPausado(auroraDmusicaPlayer)) {
        auroraDmusicaEstado = '§epausada (pronta para continuar ao entrar)'
    }

    auroraDmusicaResponder(auroraDmusicaSource,
        '§6[Aurora] Música do Domínio de Realidade: §f' + auroraDmusicaEstado +
        ' §7| faixa: §f' + auroraDmusicaFaixaDoJogador(auroraDmusicaPlayer) +
        (auroraDmusicaEscolha ? ' §7(escolha sua)' : ' §7(global)') +
        ' §7| volume: §f' + auroraDmusicaVolumeDoJogador(auroraDmusicaPlayer) + '%' +
        ' §7| você está §f' + (auroraDmusicaDentro ? 'dentro' : 'fora') + ' §7do Domínio')
}

function auroraDmusicaComando(auroraDmusicaSource, auroraDmusicaAcao, auroraDmusicaValor) {
    var auroraDmusicaServer = null
    try {
        auroraDmusicaServer = auroraDmusicaSource.server
    } catch (auroraDmusicaErr) {
        auroraDmusicaServer = null
    }
    if (!auroraDmusicaServer) {
        auroraDmusicaResponder(auroraDmusicaSource, '§c[Aurora] Servidor indisponível para este comando.')
        return
    }

    var auroraDmusicaAcaoLower = String(auroraDmusicaAcao || '').toLowerCase()

    // Faixa global é de OP e funciona também no console do painel.
    if (auroraDmusicaAcaoLower === 'definir') {
        var auroraDmusicaPerm = false
        try {
            auroraDmusicaPerm = auroraDmusicaSource.hasPermission(2) === true
        } catch (auroraDmusicaPermErr) {
            auroraDmusicaPerm = false
        }
        if (!auroraDmusicaPerm) {
            auroraDmusicaResponder(auroraDmusicaSource, '§c[Aurora] Só operadores podem definir a faixa global.')
            return
        }
        var auroraDmusicaNovaTrack = auroraDmusicaTrackValida(auroraDmusicaValor)
        if (!auroraDmusicaNovaTrack) {
            auroraDmusicaResponder(auroraDmusicaSource, '§c[Aurora] Use: /realidademusica definir <id-da-faixa>')
            return
        }
        if (!auroraDmusicaExiste(auroraDmusicaServer, auroraDmusicaNovaTrack)) {
            auroraDmusicaResponder(auroraDmusicaSource,
                '§c[Aurora] Esse som não está registrado nos mods. Sons de música: §f' +
                (auroraDmusicaResumoExistentes(auroraDmusicaServer) || '(nenhum)') +
                ' §7— veja /realidademusica listar')
            return
        }
        auroraDmusicaSalvarFaixaGlobal(auroraDmusicaServer, auroraDmusicaNovaTrack)

        // Reaplica na hora a quem está no Domínio sem escolha própria.
        var auroraDmusicaJogadores = auroraDmusicaServer.players
        for (var auroraDmusicaI2 = 0; auroraDmusicaI2 < auroraDmusicaJogadores.size(); auroraDmusicaI2++) {
            var auroraDmusicaAlvo = auroraDmusicaJogadores.get(auroraDmusicaI2)
            var auroraDmusicaEscolhaAlvo = ''
            try {
                auroraDmusicaEscolhaAlvo = auroraDmusicaAlvo.persistentData.getString(AURORA_DMUSICA_NBT_FAIXA) || ''
            } catch (auroraDmusicaErrAlvo) {
                auroraDmusicaEscolhaAlvo = ''
            }
            if (auroraDmusicaEscolhaAlvo) continue
            if (auroraDmusicaTocando(auroraDmusicaAlvo) &&
                auroraDmusicaTocando(auroraDmusicaAlvo) !== auroraDmusicaNovaTrack) {
                auroraDmusicaTrocarFaixaSeTocando(auroraDmusicaAlvo)
            }
        }
        auroraDmusicaResponder(auroraDmusicaSource,
            '§a[Aurora] Faixa global do Domínio de Realidade definida: §f' + auroraDmusicaNovaTrack)
        console.info('[aurora-dmusica] faixa global definida: ' + auroraDmusicaNovaTrack)
        return
    }

    // Listar os sons de música dos mods: vale no chat e no console (não precisa de jogador).
    if (auroraDmusicaAcaoLower === 'listar') {
        var auroraDmusicaListaCmd = auroraDmusicaListarRegistrados(auroraDmusicaServer, true)
        if (!auroraDmusicaListaCmd) {
            auroraDmusicaResponder(auroraDmusicaSource,
                '§c[Aurora] Não consegui ler o registro de sons do servidor.')
            return
        }
        var auroraDmusicaIdsCmd = []
        for (var auroraDmusicaListI = 0; auroraDmusicaListI < auroraDmusicaListaCmd.length; auroraDmusicaListI++) {
            if (auroraDmusicaEhMusical(auroraDmusicaListaCmd[auroraDmusicaListI])) {
                auroraDmusicaIdsCmd.push(auroraDmusicaListaCmd[auroraDmusicaListI])
            }
        }
        if (auroraDmusicaIdsCmd.length === 0) {
            auroraDmusicaResponder(auroraDmusicaSource,
                '§e[Aurora] Nenhum som com nome de música encontrado (total registrados: ' + auroraDmusicaListaCmd.length + ').')
            return
        }
        var auroraDmusicaMostrados = auroraDmusicaIdsCmd.slice(0, 25)
        auroraDmusicaResponder(auroraDmusicaSource,
            '§6[Aurora] Sons de música dos mods (' + auroraDmusicaIdsCmd.length + '): §f' + auroraDmusicaMostrados.join(', ') +
            (auroraDmusicaIdsCmd.length > 25 ? ' §7(...)' : ''))
        auroraDmusicaResponder(auroraDmusicaSource,
            '§7Escolha com /realidademusica escolher <ns:path> (sua) ou definir <ns:path> (OP, global). Padrão atual: §f' +
            auroraDmusicaFaixaGlobal(auroraDmusicaServer))
        return
    }

    // Daqui em diante, o comando é do próprio jogador (precisa de entidade).
    var auroraDmusicaJogador = auroraDmusicaJogadorDaOrigem(auroraDmusicaServer, auroraDmusicaEntidadeDaOrigem(auroraDmusicaSource))
    if (!auroraDmusicaJogador) {
        if (auroraDmusicaAcaoLower === '' || auroraDmusicaAcaoLower === 'ajuda' || auroraDmusicaAcaoLower === 'status') {
            auroraDmusicaResponder(auroraDmusicaSource,
                '§7Faixa global atual: §f' + auroraDmusicaFaixaGlobal(auroraDmusicaServer) +
                ' §7— controle de cada jogador com /realidademusica no jogo.')
            return
        }
        auroraDmusicaResponder(auroraDmusicaSource, '§c[Aurora] Este comando só funciona usado por um jogador.')
        return
    }

    var auroraDmusicaData = auroraDmusicaJogador.persistentData

    if (auroraDmusicaAcaoLower === '' || auroraDmusicaAcaoLower === 'status') {
        auroraDmusicaStatus(auroraDmusicaSource, auroraDmusicaJogador)
        return
    }
    if (auroraDmusicaAcaoLower === 'ajuda') {
        auroraDmusicaAjuda(auroraDmusicaSource)
        return
    }
    if (auroraDmusicaAcaoLower === 'on') {
        auroraDmusicaData.putString(AURORA_DMUSICA_NBT_LIGADO, '1')
        auroraDmusicaData.putString(AURORA_DMUSICA_NBT_PAUSADO, '')
        var auroraDmusicaDentroOn = false
        try {
            auroraDmusicaDentroOn = auroraDmusicaData.getLong(AURORA_DMUSICA_NBT_DENTRO) !== 0
        } catch (auroraDmusicaErrOn) {
            auroraDmusicaDentroOn = false
        }
        if (auroraDmusicaDentroOn && !auroraDmusicaTocando(auroraDmusicaJogador)) {
            auroraDmusicaTocar(auroraDmusicaJogador)
        }
        auroraDmusicaResponder(auroraDmusicaSource, '§a[Aurora] Música do Domínio ligada para você.')
        return
    }
    if (auroraDmusicaAcaoLower === 'off') {
        auroraDmusicaData.putString(AURORA_DMUSICA_NBT_LIGADO, '0')
        if (auroraDmusicaTocando(auroraDmusicaJogador)) auroraDmusicaPararCliente(auroraDmusicaJogador)
        auroraDmusicaResponder(auroraDmusicaSource, '§e[Aurora] Música do Domínio desligada para você. /realidademusica on religa.')
        return
    }
    if (auroraDmusicaAcaoLower === 'pausar') {
        auroraDmusicaData.putString(AURORA_DMUSICA_NBT_PAUSADO, '1')
        if (auroraDmusicaTocando(auroraDmusicaJogador)) auroraDmusicaPausarCliente(auroraDmusicaJogador)
        auroraDmusicaResponder(auroraDmusicaSource, '§e[Aurora] Faixa pausada. §7/realidademusica continuar retoma da mesma posição.')
        return
    }
    if (auroraDmusicaAcaoLower === 'continuar') {
        auroraDmusicaData.putString(AURORA_DMUSICA_NBT_LIGADO, '1')
        auroraDmusicaData.putString(AURORA_DMUSICA_NBT_PAUSADO, '')
        var auroraDmusicaDentroCont = false
        try {
            auroraDmusicaDentroCont = auroraDmusicaData.getLong(AURORA_DMUSICA_NBT_DENTRO) !== 0
        } catch (auroraDmusicaErrCont) {
            auroraDmusicaDentroCont = false
        }
        if (auroraDmusicaDentroCont) auroraDmusicaContinuarCliente(auroraDmusicaJogador)
        auroraDmusicaResponder(auroraDmusicaSource, '§a[Aurora] Música continuada.')
        return
    }
    if (auroraDmusicaAcaoLower === 'parar') {
        auroraDmusicaData.putString(AURORA_DMUSICA_NBT_PAUSADO, '')
        if (auroraDmusicaTocando(auroraDmusicaJogador)) auroraDmusicaPararCliente(auroraDmusicaJogador)
        auroraDmusicaResponder(auroraDmusicaSource, '§e[Aurora] Faixa encerrada. §7Ela volta ao entrar no Domínio (ou com continuar).')
        return
    }
    if (auroraDmusicaAcaoLower === 'volume') {
        var auroraDmusicaVol = parseInt(String(auroraDmusicaValor || ''), 10)
        if (isNaN(auroraDmusicaVol) || auroraDmusicaVol < 0 || auroraDmusicaVol > 100) {
            auroraDmusicaResponder(auroraDmusicaSource, '§c[Aurora] Use: /realidademusica volume <0-100>')
            return
        }
        auroraDmusicaData.putString(AURORA_DMUSICA_NBT_VOLUME, String(auroraDmusicaVol))
        auroraDmusicaAplicarVolume(auroraDmusicaJogador)
        auroraDmusicaResponder(auroraDmusicaSource, '§a[Aurora] Volume da faixa: §f' + auroraDmusicaVol + '%')
        return
    }
    if (auroraDmusicaAcaoLower === 'escolher') {
        var auroraDmusicaEscolhida = auroraDmusicaTrackValida(auroraDmusicaValor)
        if (!auroraDmusicaEscolhida) {
            auroraDmusicaResponder(auroraDmusicaSource, '§c[Aurora] Use: /realidademusica escolher <id-da-faixa>')
            return
        }
        if (!auroraDmusicaExiste(auroraDmusicaServer, auroraDmusicaEscolhida)) {
            auroraDmusicaResponder(auroraDmusicaSource,
                '§c[Aurora] Esse som não está registrado nos mods. Sons de música: §f' +
                (auroraDmusicaResumoExistentes(auroraDmusicaServer) || '(nenhum)') +
                ' §7— veja /realidademusica listar')
            return
        }
        auroraDmusicaData.putString(AURORA_DMUSICA_NBT_FAIXA, auroraDmusicaEscolhida)
        auroraDmusicaTrocarFaixaSeTocando(auroraDmusicaJogador)
        auroraDmusicaResponder(auroraDmusicaSource, '§a[Aurora] Sua faixa do Domínio: §f' + auroraDmusicaEscolhida)
        return
    }
    if (auroraDmusicaAcaoLower === 'padrao') {
        auroraDmusicaData.putString(AURORA_DMUSICA_NBT_FAIXA, '')
        auroraDmusicaTrocarFaixaSeTocando(auroraDmusicaJogador)
        auroraDmusicaResponder(auroraDmusicaSource,
            '§a[Aurora] Você volta à faixa global: §f' + auroraDmusicaFaixaGlobal(auroraDmusicaServer))
        return
    }

    auroraDmusicaAjuda(auroraDmusicaSource)
}

// Registro normal: /help e autocomplete. Aparece após restart do servidor.
ServerEvents.commandRegistry(event => {
    var auroraDmusicaCmds = event.commands
    var auroraDmusicaArgs = event.arguments
    var auroraDmusicaLit = auroraDmusicaCmds.literal
    var auroraDmusicaArg = function () { return auroraDmusicaArgs.GREEDY_STRING.create(event) }

    event.register(
        auroraDmusicaLit('realidademusica')
            .then(auroraDmusicaLit('on').executes(ctx => { auroraDmusicaComando(ctx.source, 'on', null); return 1 }))
            .then(auroraDmusicaLit('off').executes(ctx => { auroraDmusicaComando(ctx.source, 'off', null); return 1 }))
            .then(auroraDmusicaLit('pausar').executes(ctx => { auroraDmusicaComando(ctx.source, 'pausar', null); return 1 }))
            .then(auroraDmusicaLit('continuar').executes(ctx => { auroraDmusicaComando(ctx.source, 'continuar', null); return 1 }))
            .then(auroraDmusicaLit('parar').executes(ctx => { auroraDmusicaComando(ctx.source, 'parar', null); return 1 }))
            .then(auroraDmusicaLit('status').executes(ctx => { auroraDmusicaComando(ctx.source, 'status', null); return 1 }))
            .then(auroraDmusicaLit('ajuda').executes(ctx => { auroraDmusicaComando(ctx.source, 'ajuda', null); return 1 }))
            .then(auroraDmusicaLit('padrao').executes(ctx => { auroraDmusicaComando(ctx.source, 'padrao', null); return 1 }))
            .then(auroraDmusicaLit('listar').executes(ctx => { auroraDmusicaComando(ctx.source, 'listar', null); return 1 }))
            .then(auroraDmusicaLit('volume')
                .then(auroraDmusicaCmds.argument('valor', auroraDmusicaArg())
                    .executes(ctx => { auroraDmusicaComando(ctx.source, 'volume', auroraDmusicaArgs.GREEDY_STRING.getResult(ctx, 'valor')); return 1 })))
            .then(auroraDmusicaLit('escolher')
                .then(auroraDmusicaCmds.argument('faixa', auroraDmusicaArg())
                    .executes(ctx => { auroraDmusicaComando(ctx.source, 'escolher', auroraDmusicaArgs.GREEDY_STRING.getResult(ctx, 'faixa')); return 1 })))
            .then(auroraDmusicaLit('definir')
                .requires(src => src.hasPermission(2))
                .then(auroraDmusicaCmds.argument('faixa', auroraDmusicaArg())
                    .executes(ctx => { auroraDmusicaComando(ctx.source, 'definir', auroraDmusicaArgs.GREEDY_STRING.getResult(ctx, 'faixa')); return 1 })))
            .executes(ctx => { auroraDmusicaComando(ctx.source, 'status', null); return 1 })
    )
})

// Interceptador: funciona na hora após /kubejs reload server_scripts, sem restart.
ServerEvents.command(event => {
    var auroraDmusicaCasou = false
    try {
        var auroraDmusicaInput = String(event.input || '').replace(/^\/+/, '').trim()
        var auroraDmusicaPartes = auroraDmusicaInput.split(/\s+/)
        if (auroraDmusicaPartes[0].toLowerCase() !== 'realidademusica') return

        var auroraDmusicaSource = event.parseResults.context.source
        var auroraDmusicaAcaoCmd = auroraDmusicaPartes.length > 1 ? auroraDmusicaPartes[1].toLowerCase() : ''
        var auroraDmusicaValorCmd = auroraDmusicaPartes.length > 2 ? auroraDmusicaPartes[2] : null

        if (auroraDmusicaAcaoCmd === 'definir') {
            var auroraDmusicaPode = false
            try {
                auroraDmusicaPode = auroraDmusicaSource.hasPermission(2) === true
            } catch (auroraDmusicaPermErrCmd) {
                auroraDmusicaPode = false
            }
            if (!auroraDmusicaPode) {
                auroraDmusicaResponder(auroraDmusicaSource, '§c[Aurora] Só operadores podem definir a faixa global.')
                auroraDmusicaCasou = true
            } else {
                auroraDmusicaComando(auroraDmusicaSource, auroraDmusicaAcaoCmd, auroraDmusicaValorCmd)
                auroraDmusicaCasou = true
            }
        } else {
            auroraDmusicaComando(auroraDmusicaSource, auroraDmusicaAcaoCmd, auroraDmusicaValorCmd)
            auroraDmusicaCasou = true
        }
    } catch (auroraDmusicaErroCmd) {
        console.error('[aurora-dmusica] ERRO no comando: ' + auroraDmusicaErroCmd)
        return
    }
    if (!auroraDmusicaCasou) return
    // Fora do try: cancel() lança exceção de controle do KubeJS.
    return event.cancel()
})

// Diagnóstico único ao carregar/recarregar.
try {
    console.info('[aurora-dmusica] ativo: faixa padrao ' + AURORA_DMUSICA_DEFAULT_TRACK +
        ' (apenas sons ja registrados nos mods; /realidademusica listar mostra os de musica)')
} catch (auroraDmusicaBootErr) {
    console.warn('[aurora-dmusica] diagnostico falhou: ' + auroraDmusicaBootErr)
}
