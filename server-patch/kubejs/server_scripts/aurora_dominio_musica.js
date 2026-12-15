// Música do Domínio de Realidade — automação 100% vanilla, só isto:
//
//   * o script detecta o jogador entrando/saindo dos biomas de Realidade;
//   * ao entrar (estável por 2 s), solta UM som vanilla do definido por
//     comando (/realidademusica definir <ns:path>) — o pacote que o
//     /playsound manda ao cliente, direto pela conexão (neste servidor o
//     /playsound em silêncio do KubeJS é rejeitado; o comando fica reserva);
//   * ao sair (2 s fora), solta o pacote correspondente (/stopsound).
//
// Nada de cliente customizado, nada de AuroraSounds/painel, nenhum .ogg
// enviado: o som é um sound event que os mods do pack já registram (ex.:
// aurora_mortis_lib:temaestacao, os temas do próprio Aurora Mortis Lib).
// O som é vanilla, então toca uma vez (sem loop) e respeita a
// categoria/fonte declarada em AURORA_DMUSICA_SOURCE (padrão: ambient — o
// slider "Ambiente" das opções do jogo controla o volume).
//
// Comandos:
//   /realidademusica                    estado atual (som definido, ligado?)
//   /realidademusica definir <ns:path>  (OP) som que os jogadores ouvem no Domínio
//   /realidademusica on                 (OP) automação ligada (padrão)
//   /realidademusica off                (OP) automação desligada (para quem está tocando)
//   /realidademusica listar             (OP) sons de música já registrados nos mods
//   /realidademusica volume <0-100>     volume da faixa para você (salvo)
//   /realidademusica ajuda              esta ajuda
//
// O som definido e o liga/desliga ficam salvos no NBT do mundo e sobrevivem
// a restart. Sem definição, vale AURORA_DMUSICA_DEFAULT_SOUND abaixo; se ele
// não estiver registrado, o script usa o primeiro som de música existente
// (com aviso no console em vez de deixar o Domínio mudo).
//
// Instalação: <servidor>/kubejs/server_scripts/
// Aplicar sem reiniciar: /kubejs reload server_scripts
// O registro normal (para /help e autocomplete) aparece após restart.
//
// NOTA: no Rhino do KubeJS, `const`/`let` vazam para o escopo global e
// colidem com os de outros scripts. Por isso todos os nomes internos levam
// o prefixo `auroraDmusica`/`AURORA_DMUSICA_`.

const AURORA_DMUSICA_NAMESPACE = 'aurora_mortis'
const AURORA_DMUSICA_CHECK_EVERY_TICKS = 20   // checa a cada 1 s (era 0,5 s; polling de bioma cortado pela metade no fix de lag 15/12)
const AURORA_DMUSICA_ENTER_TICKS = 40         // 2 s dentro do Domínio para tocar
const AURORA_DMUSICA_EXIT_TICKS = 40          // 2 s fora do Domínio para parar
const AURORA_DMUSICA_DEFAULT_SOUND = 'aurora_mortis_lib:cortinadevidro'
const AURORA_DMUSICA_SOURCE = 'ambient'       // fonte do som (pacote do playsound e stopsound)

// Sub-biomas de Realidade com nome próprio (sem "realidade" no caminho após
// tirar o dominio_da/do/de). Adicione aqui um ID completo por linha, se o mod
// ganhar um, ex.: 'aurora_mortis:realidade_sombria'.
const AURORA_DMUSICA_EXTRA_BIOMES = []

// NBT do jogador: estado da detecção (longs; 0 = falso).
const AURORA_DMUSICA_NBT_DENTRO = 'aurora_dmusica_dentro'
const AURORA_DMUSICA_NBT_PEND_ATIVO = 'aurora_dmusica_pendente_ativo'
const AURORA_DMUSICA_NBT_PEND_PARA = 'aurora_dmusica_pendente_para'
const AURORA_DMUSICA_NBT_PEND_DESDE = 'aurora_dmusica_pendente_desde'
const AURORA_DMUSICA_NBT_TOCANDO = 'aurora_dmusica_tocando' // som enviado ao jogador
const AURORA_DMUSICA_NBT_VOLUME = 'aurora_dmusica_volume'   // '' = 100, senão 0..100 do jogador

// NBT do mundo: definição do servidor.
const AURORA_DMUSICA_NBT_SOM = 'aurora_dmusica_som'         // '' = padrão do script
const AURORA_DMUSICA_NBT_LIGADO = 'aurora_dmusica_ligado'   // '' padrão ligado, '0' desligado

var auroraDmusicaRegistradosCache = null
var auroraDmusicaRegistradosAte = 0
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

/** Executa um comando silencioso; true se o servidor aceitou (retorno > 0). */
function auroraDmusicaEnviar(auroraDmusicaPlayer, auroraDmusicaComando) {
    try {
        return auroraDmusicaPlayer.server.runCommandSilent(auroraDmusicaComando) > 0
    } catch (auroraDmusicaErr) {
        console.warn('[aurora-dmusica] falha no comando: ' + auroraDmusicaComando + ' (' + auroraDmusicaErr + ')')
        return false
    }
}

// ---------------------------------------------------------------------------
// Registro de sons dos mods (só para validar a definição e listar opções)
// ---------------------------------------------------------------------------

/**
 * IDs "namespace:path" de todos os sound events registrados no servidor
 * (BuiltInRegistries.SOUND_EVENT, com reserva para o ForgeRegistries), ou
 * null quando não foi possível ler — nesse caso ninguém bloqueia a
 * definição por falta de lista. Cache de 30 s.
 */
function auroraDmusicaListarRegistrados(auroraDmusicaForcar) {
    var auroraDmusicaAgora = Date.now()
    if (!auroraDmusicaForcar && auroraDmusicaAgora < auroraDmusicaRegistradosAte) {
        return auroraDmusicaRegistradosCache
    }
    auroraDmusicaRegistradosAte = auroraDmusicaAgora + 30000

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
            auroraDmusicaRegistradosCache = auroraDmusicaAchados
            return auroraDmusicaAchados
        } catch (auroraDmusicaErrReg) {
            console.warn('[aurora-dmusica] nao consegui ler ' + auroraDmusicaFontes[auroraDmusicaFonteI].classe + ': ' + auroraDmusicaErrReg)
        }
    }

    auroraDmusicaRegistradosCache = null
    return null
}

/** true se o ID parece som de música/tema (para o listar e o resumo). */
function auroraDmusicaEhMusical(auroraDmusicaSoundId) {
    if (auroraDmusicaSoundId.indexOf('aurora_mortis') === 0) return true
    return /music|disc|song|tema|theme|melod/.test(auroraDmusicaSoundId)
}

/** true se o ID está registrado (ou se o registro é desconhecido). */
function auroraDmusicaExiste(auroraDmusicaSoundId) {
    var auroraDmusicaLista = auroraDmusicaListarRegistrados(false)
    if (!auroraDmusicaLista) return true
    for (var auroraDmusicaExI = 0; auroraDmusicaExI < auroraDmusicaLista.length; auroraDmusicaExI++) {
        if (auroraDmusicaLista[auroraDmusicaExI] === auroraDmusicaSoundId) return true
    }
    return false
}

/** Primeiro som de música já existente: reserva se o definido sumir do pack. */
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

/** Resumo curto dos sons de música, para mensagens de erro. */
function auroraDmusicaResumoMusical() {
    var auroraDmusicaLista = auroraDmusicaListarRegistrados(false)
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
// Som definido e liga/desliga (NBT do mundo)
// ---------------------------------------------------------------------------

/** Som efetivo: o definido por comando, ou o padrão, sempre registrado. */
function auroraDmusicaSomEfetivo(auroraDmusicaServer) {
    var auroraDmusicaDefinido = ''
    try {
        auroraDmusicaDefinido = auroraDmusicaServer.persistentData.getString(AURORA_DMUSICA_NBT_SOM) || ''
    } catch (auroraDmusicaErr) {
        auroraDmusicaDefinido = ''
    }
    var auroraDmusicaCandidato = auroraDmusicaDefinido || AURORA_DMUSICA_DEFAULT_SOUND

    var auroraDmusicaLista = auroraDmusicaListarRegistrados(false)
    if (!auroraDmusicaLista || auroraDmusicaLista.length === 0) return auroraDmusicaCandidato

    for (var auroraDmusicaSomI = 0; auroraDmusicaSomI < auroraDmusicaLista.length; auroraDmusicaSomI++) {
        if (auroraDmusicaLista[auroraDmusicaSomI] === auroraDmusicaCandidato) return auroraDmusicaCandidato
    }

    var auroraDmusicaReserva = auroraDmusicaPrimeiroMusical(auroraDmusicaLista)
    if (!auroraDmusicaFallbackAvisado && auroraDmusicaReserva) {
        auroraDmusicaFallbackAvisado = true
        console.warn('[aurora-dmusica] som ' + auroraDmusicaCandidato + ' nao esta registrado nos mods; usando: ' +
            auroraDmusicaReserva + '. Para trocar: /realidademusica definir <ns:path> (veja /realidademusica listar)')
    }
    return auroraDmusicaReserva || auroraDmusicaCandidato
}

function auroraDmusicaLigado(auroraDmusicaServer) {
    try {
        return auroraDmusicaServer.persistentData.getString(AURORA_DMUSICA_NBT_LIGADO) !== '0'
    } catch (auroraDmusicaErr) {
        return true
    }
}

// ---------------------------------------------------------------------------
// Tocar / parar (só /playsound e /stopsound vanilla, endereçados ao jogador)
// ---------------------------------------------------------------------------

function auroraDmusicaTocando(auroraDmusicaPlayer) {
    try {
        return auroraDmusicaPlayer.persistentData.getString(AURORA_DMUSICA_NBT_TOCANDO) || ''
    } catch (auroraDmusicaErr) {
        return ''
    }
}

function auroraDmusicaMarcarTocando(auroraDmusicaPlayer, auroraDmusicaSoundId) {
    try {
        auroraDmusicaPlayer.persistentData.putString(AURORA_DMUSICA_NBT_TOCANDO, auroraDmusicaSoundId || '')
    } catch (auroraDmusicaErr) {
        // sem a marca, a saída só não sabe qual som parar
    }
}

/** Volume 0..100 salvo do jogador ('' = 100). */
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

/** Volume do pacote/comando: 0..1 a partir do % salvo do jogador. */
function auroraDmusicaVolumeFloat(auroraDmusicaPlayer) {
    return auroraDmusicaVolumeDoJogador(auroraDmusicaPlayer) / 100
}

/**
 * Envia ao jogador o mesmo pacote que o /playsound (ou /stopsound) vanilla
 * manda, direto pela conexão dele. Necessário neste servidor: o /playsound
 * executado em silêncio pelo KubeJS (runCommandSilent) é rejeitado para
 * todos os sons — visto no log — enquanto o manual no chat funciona. O
 * pacote é o caminho vanilla do cliente (SoundManager), sem nenhum mod
 * cliente envolvido. Devolve false (sem lançar) se algo falhar.
 */
function auroraDmusicaPacoteSom(auroraDmusicaPlayer, auroraDmusicaSom, auroraDmusicaPararSom, auroraDmusicaVolume) {
    try {
        var auroraDmusicaRegCls = Java.tryLoadClass('net.minecraft.core.registries.BuiltInRegistries')
        var auroraDmusicaRlCls = Java.tryLoadClass('net.minecraft.resources.ResourceLocation')
        var auroraDmusicaSrcCls = Java.tryLoadClass('net.minecraft.sounds.SoundSource')
        if (!auroraDmusicaRegCls || !auroraDmusicaRlCls || !auroraDmusicaSrcCls) return false

        // Construtor (namespace, path) em vez de tryParse: no runtime SRG
        // deste servidor o tryParse nao devolve ResourceLocation (o Rhino
        // acabava chamando getHolder(int) — visto no log como
        // "Cannot convert <som> to java.lang.Integer").
        var auroraDmusicaSep = auroraDmusicaSom.indexOf(':')
        if (auroraDmusicaSep < 0) return false
        var auroraDmusicaRl = new auroraDmusicaRlCls(
            auroraDmusicaSom.substring(0, auroraDmusicaSep),
            auroraDmusicaSom.substring(auroraDmusicaSep + 1))

        var auroraDmusicaConn = auroraDmusicaPlayer.connection
        if (!auroraDmusicaConn) return false

        var auroraDmusicaFonte = auroraDmusicaSrcCls.valueOf(String(AURORA_DMUSICA_SOURCE).toUpperCase())

        if (auroraDmusicaPararSom) {
            var auroraDmusicaStopCls = Java.tryLoadClass('net.minecraft.network.protocol.game.ClientboundStopSoundPacket')
            if (!auroraDmusicaStopCls) return false
            auroraDmusicaConn.send(new auroraDmusicaStopCls(auroraDmusicaRl, auroraDmusicaFonte))
        } else {
            // No 1.20.1 o Registry nao tem getHolder(ResourceLocation) — so
            // getHolder(int) e getHolder(ResourceKey): o Rhino tentava o int
            // ("Cannot convert <som> to Integer" no log). Monta a ResourceKey.
            var auroraDmusicaRegistriesCls = Java.tryLoadClass('net.minecraft.core.registries.Registries')
            var auroraDmusicaRkCls = Java.tryLoadClass('net.minecraft.resources.ResourceKey')
            if (!auroraDmusicaRegistriesCls || !auroraDmusicaRkCls) return false
            var auroraDmusicaChave = auroraDmusicaRkCls.create(
                auroraDmusicaRegistriesCls.SOUND_EVENT, auroraDmusicaRl)
            var auroraDmusicaHolder = auroraDmusicaRegCls.SOUND_EVENT.getHolderOrThrow(auroraDmusicaChave)
            if (!auroraDmusicaHolder) return false
            var auroraDmusicaPktCls = Java.tryLoadClass('net.minecraft.network.protocol.game.ClientboundSoundPacket')
            if (!auroraDmusicaPktCls) return false
            auroraDmusicaConn.send(new auroraDmusicaPktCls(
                auroraDmusicaHolder, auroraDmusicaFonte,
                auroraDmusicaPlayer.x, auroraDmusicaPlayer.y, auroraDmusicaPlayer.z,
                auroraDmusicaVolume, 1.0, 0))
        }
        return true
    } catch (auroraDmusicaErrPacote) {
        console.warn('[aurora-dmusica] pacote de som direto falhou para ' + auroraDmusicaSom + ': ' + auroraDmusicaErrPacote)
        return false
    }
}

/** Tenta tocar um som: pacote direto primeiro, /playsound como reserva. */
function auroraDmusicaTentarTocar(auroraDmusicaPlayer, auroraDmusicaNome, auroraDmusicaSom) {
    var auroraDmusicaVol = auroraDmusicaVolumeFloat(auroraDmusicaPlayer)
    if (auroraDmusicaPacoteSom(auroraDmusicaPlayer, auroraDmusicaSom, false, auroraDmusicaVol)) return true
    return auroraDmusicaEnviar(auroraDmusicaPlayer,
        'playsound ' + auroraDmusicaSom + ' ' + AURORA_DMUSICA_SOURCE + ' ' + auroraDmusicaNome + ' ' + String(auroraDmusicaVol) + ' 1')
}

/** Solta o som definido (pacote do /playsound), só para este jogador. */
function auroraDmusicaTocar(auroraDmusicaPlayer) {
    var auroraDmusicaNome = auroraDmusicaNomeJogador(auroraDmusicaPlayer)
    if (!auroraDmusicaNome) return false

    var auroraDmusicaSom = auroraDmusicaSomEfetivo(auroraDmusicaPlayer.server)
    if (!auroraDmusicaSom) return false

    var auroraDmusicaOk = auroraDmusicaTentarTocar(auroraDmusicaPlayer, auroraDmusicaNome, auroraDmusicaSom)
    if (!auroraDmusicaOk && auroraDmusicaSom !== AURORA_DMUSICA_DEFAULT_SOUND) {
        // Reserva: o som definido foi rejeitado; tenta o padrão uma vez.
        console.warn('[aurora-dmusica] som ' + auroraDmusicaSom + ' rejeitado; tentando padrao ' +
            AURORA_DMUSICA_DEFAULT_SOUND)
        auroraDmusicaOk = auroraDmusicaTentarTocar(auroraDmusicaPlayer, auroraDmusicaNome, AURORA_DMUSICA_DEFAULT_SOUND)
        if (auroraDmusicaOk) auroraDmusicaSom = AURORA_DMUSICA_DEFAULT_SOUND
    }
    if (auroraDmusicaOk) {
        auroraDmusicaMarcarTocando(auroraDmusicaPlayer, auroraDmusicaSom)
    } else {
        console.warn('[aurora-dmusica] servidor nao aceitou o som de ' + auroraDmusicaSom +
            ' para ' + auroraDmusicaNome + ' (pacote e /playsound rejeitados)')
    }
    return auroraDmusicaOk
}

/** Para o som deste jogador (pacote do /stopsound, com reserva por comando). */
function auroraDmusicaParar(auroraDmusicaPlayer) {
    var auroraDmusicaNome = auroraDmusicaNomeJogador(auroraDmusicaPlayer)
    var auroraDmusicaSom = auroraDmusicaTocando(auroraDmusicaPlayer)
    if (auroraDmusicaSom === '__rejeitado__') auroraDmusicaSom = ''
    if (!auroraDmusicaNome || !auroraDmusicaSom) {
        auroraDmusicaMarcarTocando(auroraDmusicaPlayer, '')
        return
    }

    if (!auroraDmusicaPacoteSom(auroraDmusicaPlayer, auroraDmusicaSom, true)) {
        auroraDmusicaEnviar(auroraDmusicaPlayer,
            'stopsound ' + auroraDmusicaNome + ' ' + AURORA_DMUSICA_SOURCE + ' ' + auroraDmusicaSom)
    }
    auroraDmusicaMarcarTocando(auroraDmusicaPlayer, '')
}

function auroraDmusicaDentroEstavel(auroraDmusicaPlayer) {
    try {
        return auroraDmusicaPlayer.persistentData.getLong(AURORA_DMUSICA_NBT_DENTRO) !== 0
    } catch (auroraDmusicaErr) {
        return false
    }
}

// ---------------------------------------------------------------------------
// Detecção de entrada/saída do Domínio (debounce, como o script de fronteira)
// ---------------------------------------------------------------------------

function auroraDmusicaLimparPendente(auroraDmusicaData) {
    auroraDmusicaData.putLong(AURORA_DMUSICA_NBT_PEND_ATIVO, 0)
    auroraDmusicaData.putLong(AURORA_DMUSICA_NBT_PEND_PARA, 0)
    auroraDmusicaData.putLong(AURORA_DMUSICA_NBT_PEND_DESDE, 0)
}

/**
 * `dentro` é o estado estável. Bioma novo fica pendente até completar o
 * debounce: 2 s dentro para tocar o som definido, 2 s fora para parar.
 */
function auroraDmusicaCheck(auroraDmusicaPlayer, auroraDmusicaTick) {
    const auroraDmusicaDentroAgora = auroraDmusicaEhRealidade(auroraDmusicaBiomeIdAt(auroraDmusicaPlayer))
    const auroraDmusicaData = auroraDmusicaPlayer.persistentData
    const auroraDmusicaEstavel = auroraDmusicaData.getLong(AURORA_DMUSICA_NBT_DENTRO) !== 0

    if (auroraDmusicaDentroAgora === auroraDmusicaEstavel) {
        if (auroraDmusicaData.getLong(AURORA_DMUSICA_NBT_PEND_ATIVO) !== 0) {
            auroraDmusicaLimparPendente(auroraDmusicaData)
        }
        // Estado preso: jogador já estava dentro quando o script recarregou
        // (ou o reset de login de uma versão antiga falhou), então a transição
        // de entrada nunca acontece de novo. Se está dentro, ligado, e o som
        // marcado não é o definido, tenta tocar uma vez; se for rejeitado,
        // marca para não repetir até sair e entrar de novo.
        if (auroraDmusicaDentroAgora && auroraDmusicaLigado(auroraDmusicaPlayer.server)) {
            var auroraDmusicaTocandoAgora = auroraDmusicaTocando(auroraDmusicaPlayer)
            if (auroraDmusicaTocandoAgora !== '__rejeitado__' &&
                auroraDmusicaTocandoAgora !== auroraDmusicaSomEfetivo(auroraDmusicaPlayer.server)) {
                if (!auroraDmusicaTocar(auroraDmusicaPlayer)) {
                    auroraDmusicaMarcarTocando(auroraDmusicaPlayer, '__rejeitado__')
                }
            }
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
        if (auroraDmusicaLigado(auroraDmusicaPlayer.server)) auroraDmusicaTocar(auroraDmusicaPlayer)
    } else if (auroraDmusicaTocando(auroraDmusicaPlayer)) {
        auroraDmusicaParar(auroraDmusicaPlayer)
    }
}

// Ao entrar no servidor, começa fora: quem loga dentro do Domínio ouve o som
// após o debounce, e a marca da sessão anterior não engana a saída.
PlayerEvents.loggedIn(event => {
    try {
        // var, não const: const dentro do handler dispara
        // "redeclaration of var auroraDmusicaData" no Rhino deste servidor
        // (visto no log) e o reset não roda — o estado antigo fica preso.
        var auroraDmusicaData = event.player.persistentData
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
// Comando /realidademusica (definir o som, ligar/desligar, listar, status)
// ---------------------------------------------------------------------------

/** UUID (minúsculo) da entidade da origem do comando, ou ''. */
function auroraDmusicaUuidDaOrigem(auroraDmusicaSource) {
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
    if (!auroraDmusicaEntidade) return ''
    try {
        return String(auroraDmusicaEntidade.getUUID()).toLowerCase()
    } catch (auroraDmusicaErr3) {
        try {
            return String(auroraDmusicaEntidade.uuid).toLowerCase()
        } catch (auroraDmusicaErr4) {
            return ''
        }
    }
}

/** Jogador (wrapper KubeJS) da origem do comando, ou null (console). */
function auroraDmusicaJogadorDaOrigem(auroraDmusicaServer, auroraDmusicaSource) {
    var auroraDmusicaUuid = auroraDmusicaUuidDaOrigem(auroraDmusicaSource)
    if (!auroraDmusicaUuid) return null
    var auroraDmusicaJogadores = auroraDmusicaServer.players
    for (var auroraDmusicaI = 0; auroraDmusicaI < auroraDmusicaJogadores.size(); auroraDmusicaI++) {
        var auroraDmusicaJogador = auroraDmusicaJogadores.get(auroraDmusicaI)
        try {
            if (String(auroraDmusicaJogador.profile.id).toLowerCase() === auroraDmusicaUuid) return auroraDmusicaJogador
        } catch (auroraDmusicaErrJog) {
            // jogador sem uuid legível
        }
    }
    return null
}

function auroraDmusicaResponder(auroraDmusicaSource, auroraDmusicaMsg) {
    try {
        auroraDmusicaSource.sendSuccess(Text.of(auroraDmusicaMsg), false)
    } catch (auroraDmusicaErr) {
        console.info('[aurora-dmusica] ' + auroraDmusicaMsg)
    }
}

function auroraDmusicaEhOp(auroraDmusicaSource) {
    try {
        return auroraDmusicaSource.hasPermission(2) === true
    } catch (auroraDmusicaErr) {
        return false
    }
}

/** ID de som válido: "namespace:path" (a existência confere-se no registro). */
function auroraDmusicaSomValido(auroraDmusicaRaw) {
    var auroraDmusicaSom = String(auroraDmusicaRaw || '').toLowerCase()
    return /^[a-z0-9_.-]+:[a-z0-9_.\/-]+$/.test(auroraDmusicaSom) ? auroraDmusicaSom : null
}

function auroraDmusicaAjuda(auroraDmusicaSource) {
    auroraDmusicaResponder(auroraDmusicaSource, '§6[Aurora] Música do Domínio de Realidade — §f/realidademusica')
    auroraDmusicaResponder(auroraDmusicaSource, '§7definir <ns:path> §8(OP) — som que toca ao entrar no Domínio')
    auroraDmusicaResponder(auroraDmusicaSource, '§7on|off §8(OP) — liga/desliga a automação para todos')
    auroraDmusicaResponder(auroraDmusicaSource, '§7volume <0-100> §8— volume da faixa para você (salvo)')
    auroraDmusicaResponder(auroraDmusicaSource, '§7listar §8— sons de música já registrados nos mods · §7status §8— estado atual')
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
    var auroraDmusicaJogadores = auroraDmusicaServer.players

    if (auroraDmusicaAcaoLower === 'ajuda') {
        auroraDmusicaAjuda(auroraDmusicaSource)
        return
    }

    if (auroraDmusicaAcaoLower === '' || auroraDmusicaAcaoLower === 'status') {
        var auroraDmusicaMsgStatus =
            '§6[Aurora] Música do Domínio de Realidade: ' +
            (auroraDmusicaLigado(auroraDmusicaServer) ? '§aLIGADA' : '§cDESLIGADA') +
            ' §7| som: §f' + auroraDmusicaSomEfetivo(auroraDmusicaServer) +
            ' §7| fonte: §f' + AURORA_DMUSICA_SOURCE
        var auroraDmusicaJogadorStatus = auroraDmusicaJogadorDaOrigem(auroraDmusicaServer, auroraDmusicaSource)
        if (auroraDmusicaJogadorStatus) {
            auroraDmusicaMsgStatus += ' §7| seu volume: §f' + auroraDmusicaVolumeDoJogador(auroraDmusicaJogadorStatus) + '%'
        }
        auroraDmusicaResponder(auroraDmusicaSource, auroraDmusicaMsgStatus)
        return
    }

    if (auroraDmusicaAcaoLower === 'listar') {
        var auroraDmusicaLista = auroraDmusicaListarRegistrados(true)
        if (!auroraDmusicaLista) {
            auroraDmusicaResponder(auroraDmusicaSource,
                '§c[Aurora] Não consegui ler o registro de sons do servidor.')
            return
        }
        var auroraDmusicaIds = []
        for (var auroraDmusicaListI = 0; auroraDmusicaListI < auroraDmusicaLista.length; auroraDmusicaListI++) {
            if (auroraDmusicaEhMusical(auroraDmusicaLista[auroraDmusicaListI])) {
                auroraDmusicaIds.push(auroraDmusicaLista[auroraDmusicaListI])
            }
        }
        if (auroraDmusicaIds.length === 0) {
            auroraDmusicaResponder(auroraDmusicaSource,
                '§e[Aurora] Nenhum som com nome de música encontrado (registrados: ' + auroraDmusicaLista.length + ').')
            return
        }
        var auroraDmusicaMostrados = auroraDmusicaIds.slice(0, 25)
        auroraDmusicaResponder(auroraDmusicaSource,
            '§6[Aurora] Sons de música dos mods (' + auroraDmusicaIds.length + '): §f' + auroraDmusicaMostrados.join(', ') +
            (auroraDmusicaIds.length > 25 ? ' §7(...)' : ''))
        auroraDmusicaResponder(auroraDmusicaSource,
            '§7Defina um com /realidademusica definir <ns:path> (OP). Atual: §f' + auroraDmusicaSomEfetivo(auroraDmusicaServer))
        return
    }

    if (auroraDmusicaAcaoLower === 'volume') {
        var auroraDmusicaJogadorVol = auroraDmusicaJogadorDaOrigem(auroraDmusicaServer, auroraDmusicaSource)
        if (!auroraDmusicaJogadorVol) {
            auroraDmusicaResponder(auroraDmusicaSource, '§c[Aurora] O volume é por jogador — use o comando dentro do jogo.')
            return
        }
        var auroraDmusicaVolNovo = parseInt(String(auroraDmusicaValor || ''), 10)
        if (isNaN(auroraDmusicaVolNovo) || auroraDmusicaVolNovo < 0 || auroraDmusicaVolNovo > 100) {
            auroraDmusicaResponder(auroraDmusicaSource, '§c[Aurora] Use: /realidademusica volume <0-100>')
            return
        }
        try {
            auroraDmusicaJogadorVol.persistentData.putString(AURORA_DMUSICA_NBT_VOLUME, String(auroraDmusicaVolNovo))
        } catch (auroraDmusicaErrVolSalvar) {
            console.warn('[aurora-dmusica] nao salvei o volume: ' + auroraDmusicaErrVolSalvar)
        }
        // Som vanilla nao muda de ganho no meio: se esta tocando, reinicia
        // a faixa ja no volume novo.
        if (auroraDmusicaTocando(auroraDmusicaJogadorVol) && auroraDmusicaTocando(auroraDmusicaJogadorVol) !== '__rejeitado__') {
            auroraDmusicaParar(auroraDmusicaJogadorVol)
            auroraDmusicaTocar(auroraDmusicaJogadorVol)
            auroraDmusicaResponder(auroraDmusicaSource, '§a[Aurora] Volume: §f' + auroraDmusicaVolNovo + '% §7(faixa reiniciada neste volume)')
        } else {
            auroraDmusicaResponder(auroraDmusicaSource, '§a[Aurora] Volume: §f' + auroraDmusicaVolNovo + '% §7(vale ao entrar no Domínio)')
        }
        return
    }

    // Daqui em diante é OP (definir/on/off), no chat ou no console do painel.
    if (!auroraDmusicaEhOp(auroraDmusicaSource)) {
        auroraDmusicaResponder(auroraDmusicaSource, '§c[Aurora] Só operadores podem usar este comando.')
        return
    }

    if (auroraDmusicaAcaoLower === 'definir') {
        var auroraDmusicaNovoSom = auroraDmusicaSomValido(auroraDmusicaValor)
        if (!auroraDmusicaNovoSom) {
            auroraDmusicaResponder(auroraDmusicaSource, '§c[Aurora] Use: /realidademusica definir <namespace:path>')
            return
        }
        if (!auroraDmusicaExiste(auroraDmusicaNovoSom)) {
            auroraDmusicaResponder(auroraDmusicaSource,
                '§c[Aurora] Esse som não está registrado nos mods. Sons de música: §f' +
                (auroraDmusicaResumoMusical() || '(nenhum)') + ' §7— veja /realidademusica listar')
            return
        }

        try {
            auroraDmusicaServer.persistentData.putString(AURORA_DMUSICA_NBT_SOM, auroraDmusicaNovoSom)
        } catch (auroraDmusicaErrSalvar) {
            console.warn('[aurora-dmusica] nao salvei o som definido: ' + auroraDmusicaErrSalvar)
        }

        // Reaplica na hora a quem já está no Domínio ouvindo o som antigo.
        for (var auroraDmusicaDefI = 0; auroraDmusicaDefI < auroraDmusicaJogadores.size(); auroraDmusicaDefI++) {
            var auroraDmusicaAlvoDef = auroraDmusicaJogadores.get(auroraDmusicaDefI)
            if (auroraDmusicaTocando(auroraDmusicaAlvoDef) &&
                auroraDmusicaTocando(auroraDmusicaAlvoDef) !== auroraDmusicaNovoSom &&
                auroraDmusicaDentroEstavel(auroraDmusicaAlvoDef)) {
                auroraDmusicaParar(auroraDmusicaAlvoDef)
                auroraDmusicaTocar(auroraDmusicaAlvoDef)
            }
        }

        auroraDmusicaResponder(auroraDmusicaSource,
            '§a[Aurora] Som do Domínio de Realidade definido: §f' + auroraDmusicaNovoSom)
        console.info('[aurora-dmusica] som definido: ' + auroraDmusicaNovoSom)
        return
    }

    if (auroraDmusicaAcaoLower === 'on') {
        try {
            auroraDmusicaServer.persistentData.putString(AURORA_DMUSICA_NBT_LIGADO, '1')
        } catch (auroraDmusicaErrOn) {
            console.warn('[aurora-dmusica] nao salvei o liga/desliga: ' + auroraDmusicaErrOn)
        }
        // Quem já está no Domínio ouve na hora.
        for (var auroraDmusicaOnI = 0; auroraDmusicaOnI < auroraDmusicaJogadores.size(); auroraDmusicaOnI++) {
            var auroraDmusicaAlvoOn = auroraDmusicaJogadores.get(auroraDmusicaOnI)
            if (auroraDmusicaDentroEstavel(auroraDmusicaAlvoOn) && !auroraDmusicaTocando(auroraDmusicaAlvoOn)) {
                auroraDmusicaTocar(auroraDmusicaAlvoOn)
            }
        }
        auroraDmusicaResponder(auroraDmusicaSource, '§a[Aurora] Música automática do Domínio LIGADA.')
        return
    }

    if (auroraDmusicaAcaoLower === 'off') {
        try {
            auroraDmusicaServer.persistentData.putString(AURORA_DMUSICA_NBT_LIGADO, '0')
        } catch (auroraDmusicaErrOff) {
            console.warn('[aurora-dmusica] nao salvei o liga/desliga: ' + auroraDmusicaErrOff)
        }
        for (var auroraDmusicaOffI = 0; auroraDmusicaOffI < auroraDmusicaJogadores.size(); auroraDmusicaOffI++) {
            var auroraDmusicaAlvoOff = auroraDmusicaJogadores.get(auroraDmusicaOffI)
            if (auroraDmusicaTocando(auroraDmusicaAlvoOff)) auroraDmusicaParar(auroraDmusicaAlvoOff)
        }
        auroraDmusicaResponder(auroraDmusicaSource, '§e[Aurora] Música automática do Domínio DESLIGADA.')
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
            .then(auroraDmusicaLit('status').executes(ctx => { auroraDmusicaComando(ctx.source, 'status', null); return 1 }))
            .then(auroraDmusicaLit('ajuda').executes(ctx => { auroraDmusicaComando(ctx.source, 'ajuda', null); return 1 }))
            .then(auroraDmusicaLit('listar').executes(ctx => { auroraDmusicaComando(ctx.source, 'listar', null); return 1 }))
            .then(auroraDmusicaLit('volume')
                .then(auroraDmusicaCmds.argument('valor', auroraDmusicaArg())
                    .executes(ctx => { auroraDmusicaComando(ctx.source, 'volume', auroraDmusicaArgs.GREEDY_STRING.getResult(ctx, 'valor')); return 1 })))
            .then(auroraDmusicaLit('definir')
                .requires(src => src.hasPermission(2))
                .then(auroraDmusicaCmds.argument('som', auroraDmusicaArg())
                    .executes(ctx => { auroraDmusicaComando(ctx.source, 'definir', auroraDmusicaArgs.GREEDY_STRING.getResult(ctx, 'som')); return 1 })))
            .then(auroraDmusicaLit('on')
                .requires(src => src.hasPermission(2))
                .executes(ctx => { auroraDmusicaComando(ctx.source, 'on', null); return 1 }))
            .then(auroraDmusicaLit('off')
                .requires(src => src.hasPermission(2))
                .executes(ctx => { auroraDmusicaComando(ctx.source, 'off', null); return 1 }))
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

        auroraDmusicaComando(auroraDmusicaSource, auroraDmusicaAcaoCmd, auroraDmusicaValorCmd)
        auroraDmusicaCasou = true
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
    console.info('[aurora-dmusica] ativo (100% vanilla): som padrao ' + AURORA_DMUSICA_DEFAULT_SOUND +
        ' fonte ' + AURORA_DMUSICA_SOURCE + '; /realidademusica definir <ns:path> troca o som')
} catch (auroraDmusicaBootErr) {
    console.warn('[aurora-dmusica] diagnostico falhou: ' + auroraDmusicaBootErr)
}
