export function formatBytes(bytes: number): string {
  if (!Number.isFinite(bytes) || bytes <= 0) return '0 MB'
  if (bytes >= 1024 * 1024 * 1024) return `${(bytes / (1024 * 1024 * 1024)).toFixed(2)} GB`
  if (bytes >= 1024 * 1024) return `${(bytes / (1024 * 1024)).toFixed(1)} MB`
  if (bytes >= 1024) return `${(bytes / 1024).toFixed(0)} KB`
  return `${bytes} B`
}

export function formatSpeed(bytesPerSecond: number): string {
  return `${formatBytes(bytesPerSecond)}/s`
}

export function formatRemaining(transferred: number, total: number): string {
  return formatBytes(Math.max(0, total - transferred))
}

/**
 * Qualidade do ping em linguagem simples, para o rótulo do cartão do servidor:
 * "ping · boa", "ping · razoável" ou "ping · alta". Sem medida válida, fica só "ping".
 */
export function pingQualityLabel(ms: number | null | undefined): string {
  if (ms == null || !Number.isFinite(ms) || ms < 0) return 'ping'
  if (ms < 80) return 'ping · boa'
  if (ms < 180) return 'ping · razoável'
  return 'ping · alta'
}

/**
 * Tempo restante estimado de um download: "faltam ~40s", "faltam ~2m 5s", "faltam ~1h 3m".
 * Devolve '' quando ainda não dá para estimar (sem velocidade, sem total ou já concluído).
 */
export function formatDownloadEta(downloaded: number, total: number, bytesPerSecond: number): string {
  if (!Number.isFinite(downloaded) || !Number.isFinite(total) || !Number.isFinite(bytesPerSecond)) return ''
  if (total <= 0 || bytesPerSecond <= 0 || downloaded >= total) return ''
  const totalSeconds = Math.ceil((total - downloaded) / bytesPerSecond)
  if (totalSeconds < 60) return `faltam ~${totalSeconds}s`
  if (totalSeconds < 3600) {
    const minutes = Math.floor(totalSeconds / 60)
    const seconds = totalSeconds % 60
    return seconds > 0 ? `faltam ~${minutes}m ${seconds}s` : `faltam ~${minutes}m`
  }
  const hours = Math.floor(totalSeconds / 3600)
  const minutes = Math.floor((totalSeconds % 3600) / 60)
  return minutes > 0 ? `faltam ~${hours}h ${minutes}m` : `faltam ~${hours}h`
}

/**
 * Dia em linguagem simples para "última vez que jogou": "hoje", "ontem", "há 3 dias",
 * "há 2 semanas", "há 1 ano". Conta dias corridos (não 24h), para "ontem" valer perto da
 * meia-noite. Datas futuras (relógio do PC adiantado) contam como hoje; inválida vira ''.
 */
export function formatRelativeDay(value: string | Date | number, now: Date = new Date()): string {
  const date = new Date(value)
  if (Number.isNaN(date.getTime()) || Number.isNaN(now.getTime())) return ''
  const startOfDay = (d: Date) => new Date(d.getFullYear(), d.getMonth(), d.getDate()).getTime()
  const days = Math.round((startOfDay(now) - startOfDay(date)) / 86_400_000)
  if (days <= 0) return 'hoje'
  if (days === 1) return 'ontem'
  if (days < 7) return `há ${days} dias`
  if (days < 30) {
    const weeks = Math.floor(days / 7)
    return weeks === 1 ? 'há 1 semana' : `há ${weeks} semanas`
  }
  if (days < 365) {
    const months = Math.floor(days / 30)
    return months === 1 ? 'há 1 mês' : `há ${months} meses`
  }
  const years = Math.floor(days / 365)
  return years === 1 ? 'há 1 ano' : `há ${years} anos`
}

/** Escapa texto vindo de fora (título/autor de notícia) antes de montar HTML. */
export function escapeHtml(value: string): string {
  return value
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&#39;')
}

/**
 * Remove os códigos de formatação do Minecraft (§a, §l, §x§1§2…) de uma MOTD
 * e normaliza espaços, para o texto do servidor caber no painel.
 */
export function stripMinecraftFormatting(value: string): string {
  return value
    .replace(/§x(?:§[0-9a-fA-F]){6}/g, '')
    .replace(/§[0-9a-fk-orA-FK-OR]/g, '')
    .replace(/\s+/g, ' ')
    .trim()
}

/** Tempo decorrido corrido: "0:05", "12:34", "1:02:03". Valores inválidos viram "0:00". */
export function formatRunningTime(ms: number): string {
  if (!Number.isFinite(ms) || ms < 0) return '0:00'
  const totalSeconds = Math.floor(ms / 1000)
  const hours = Math.floor(totalSeconds / 3600)
  const minutes = Math.floor((totalSeconds % 3600) / 60)
  const seconds = totalSeconds % 60
  const mm = String(minutes).padStart(2, '0')
  const ss = String(seconds).padStart(2, '0')
  return hours > 0 ? `${hours}:${mm}:${ss}` : `${minutes}:${ss}`
}

/**
 * Total de jogo mostrado na tela enquanto o jogo está aberto: o total buscado no processo
 * principal mais o que passou desde a busca (o relógio da sessão pode ter começado antes
 * da busca, então vale o mais recente dos dois para não contar em dobro). Sem jogo aberto,
 * o total fica como foi buscado. Valores inválidos contam como 0.
 */
export function livePlayTimeMs(baseTotalMs: number, fetchedAt: number, runningStartedAt: number, now: number): number {
  const base = Number.isFinite(baseTotalMs) && baseTotalMs > 0 ? baseTotalMs : 0
  if (!runningStartedAt || !Number.isFinite(runningStartedAt)) return base
  const liveSince = Math.max(fetchedAt || 0, runningStartedAt)
  const extra = Number.isFinite(now) ? Math.max(0, now - liveSince) : 0
  return base + extra
}

/** Duração de jogo legível: "0m", "45m", "1h 5m", "12h 0m". */
export function formatPlayDuration(ms: number): string {
  if (!Number.isFinite(ms) || ms <= 0) return '0m'
  const totalMinutes = Math.floor(ms / 60000)
  const hours = Math.floor(totalMinutes / 60)
  const minutes = totalMinutes % 60
  return hours > 0 ? `${hours}h ${minutes}m` : `${minutes}m`
}

/**
 * Valida um nickname do login "crack" (regras de nome do Minecraft).
 * Devolve a mensagem de erro em português, ou null quando está válido.
 */
const CRACK_USERNAME_PATTERN = /^[A-Za-z0-9_]{3,16}$/

export function crackUsernameError(value: string): string | null {
  const username = value.trim()
  if (!username) return 'Digite um nickname para continuar.'
  if (username.length < 3) return 'O nickname precisa de pelo menos 3 letras ou números.'
  if (username.length > 16) return 'O nickname precisa ter no máximo 16 caracteres.'
  if (!CRACK_USERNAME_PATTERN.test(username)) {
    return 'Use só letras, números e underline (_), sem espaços.'
  }
  return null
}

/** Texto de busca sem acento nem maiúsculas: "Memória" e "memoria" casam. */
export function normalizeSearchText(value: string): string {
  return value
    .normalize('NFD')
    .replace(/\p{M}/gu, '')
    .toLowerCase()
    .replace(/\s+/g, ' ')
    .trim()
}

/**
 * Índice de palavras das abas de Configurações, para a busca achar o ajuste
 * pelo nome ("RAM", "shader", "conta"...) sem caçar aba por aba.
 * Os termos já ficam sem acento; a consulta é normalizada antes de comparar.
 */
const SETTINGS_SEARCH_INDEX: { tab: string; terms: string }[] = [
  { tab: 'game', terms: 'jogo ram memoria resolucao tela janela cheia java jvm argumentos gpu placa video grafica grafico dedicada integrada nvidia amd intel fechar minimizar launcher apos iniciar' },
  { tab: 'performance', terms: 'desempenho perfil fps graficos hardware pc fraco aplicar desfazer' },
  { tab: 'account', terms: 'conta microsoft xbox perfil sair logout login nickname' },
  { tab: 'mods', terms: 'mods modpack desativar ativar diagnosticar jars forge' },
  { tab: 'packs', terms: 'packs resource packs shaders shaderpack textura texturas graficos ativar desativar' },
  { tab: 'models', terms: 'modelos modelo cpm skin player models personagem preview' },
  { tab: 'logs', terms: 'logs log erros erro diagnostico arquivos abrir pasta' }
]

/**
 * Abas de Configurações que uma busca casa, na ordem da barra lateral.
 * Consulta vazia devolve todas; com várias palavras, todas precisam estar
 * na mesma aba ("memoria ram" -> jogo).
 */
export function findSettingsTabs(query: string): string[] {
  const normalized = normalizeSearchText(query ?? '')
  if (!normalized) return SETTINGS_SEARCH_INDEX.map((entry) => entry.tab)
  const words = normalized.split(' ')
  return SETTINGS_SEARCH_INDEX.filter((entry) => words.every((word) => entry.terms.includes(word))).map((entry) => entry.tab)
}

/** Chave (no armazenamento local) da última versão cujas novidades já foram mostradas. */
export const WHATS_NEW_SEEN_KEY = 'aurora-last-seen-version'

/**
 * Novidades por versão, mostradas uma única vez na primeira abertura depois de
 * atualizar (o aviso de "o que mudou" dos outros launchers). Versão sem entrada
 * aqui simplesmente não mostra aviso: quem lançar a próxima versão adiciona a sua.
 */
const WHATS_NEW_BY_VERSION: Record<string, string[]> = {
  '1.4.7': [
    '• Novo ajuste em Configurações > Jogo: escolha qual placa de vídeo o Minecraft vai usar (Automático, integrada ou dedicada)',
    '• A escolha vale só para o jogo (não muda a janela do launcher) e ajuda notebooks com duas placas a abrir na GPU certa',
    '• O launcher detecta as placas instaladas e aplica a preferência automaticamente ao iniciar o Minecraft'
  ],
  '1.4.5': [
    '• Todos os mods do pack agora vêm ligados por padrão — nenhum mais entra desligado de fábrica',
    '• Quem tinha mods desligados por versões antigas vai vê-los voltar sozinho, reaproveitando o jar já baixado',
    '• Você continua podendo desligar qualquer mod na aba Mods; sua escolha é respeitada'
  ],
  '1.4.3': [
    '• O endereço do servidor não aparece mais na tela inicial — o cartão mostra só status, ping, jogadores e vagas',
    '• Seu tempo de jogo agora atualiza sozinho enquanto você joga, sem precisar reiniciar o launcher',
    '• Tempo de jogo salvo para todo mundo: mesmo com o launcher fechado ao abrir o jogo, o tempo é gravado automaticamente quando você sai',
    '• Seu total de jogo nunca mais é cortado, mesmo depois de muitas partidas'
  ],
  '1.4.2': [
    '• Painel inicial com o servidor (ping, jogadores e vagas), novidades e o seu tempo de jogo',
    '• Menu lateral único: Início, Screenshots e todas as configurações em um só lugar',
    '• Botão para fechar o jogo pelo launcher, com o tempo da sessão',
    '• Resumo do que vai abrir ao jogar, tempo restante do download e busca nas configurações',
    '• Quando o jogo não abre, um atalho direto para Logs & Erros na mesma tela'
  ]
}

/** Novidades da versão pedida, ou null se não há nada para mostrar dela. */
export function whatsNewForVersion(version: string | null | undefined): string[] | null {
  const current = typeof version === 'string' ? version.trim() : ''
  if (!current) return null
  return WHATS_NEW_BY_VERSION[current] ?? null
}

/**
 * Vale mostrar as novidades agora? Só quando a versão atual tem novidades
 * cadastradas e ela ainda não foi vista neste aparelho. Quem nunca abriu a
 * versão nova (instalação nova ou atualização) vê uma vez; depois, nunca mais.
 */
export function shouldShowWhatsNew(seenVersion: string | null | undefined, currentVersion: string | null | undefined): boolean {
  const current = typeof currentVersion === 'string' ? currentVersion.trim() : ''
  if (!whatsNewForVersion(current)) return false
  const seen = typeof seenVersion === 'string' ? seenVersion.trim() : ''
  return seen !== current
}

/**
 * Tamanho do modpack na tela inicial, como os outros launchers mostram antes do primeiro
 * download: "332 arquivos do pack · 1,25 GB". Sem tamanho ou contagem válidos, ''.
 */
export function packSizeLabel(totalBytes: number, fileCount: number): string {
  if (!Number.isFinite(totalBytes) || totalBytes <= 0 || !Number.isFinite(fileCount) || fileCount <= 0) return ''
  return `${Math.floor(fileCount)} arquivos do pack · ${formatBytes(totalBytes)}`
}

/**
 * Aviso de pouco espaço em disco antes de baixar, em linguagem simples. Devolve '' quando
 * dá para baixar (ou quando não dá para saber: valor inválido nunca bloqueia o Jogar).
 */
export function diskSpaceWarning(freeBytes: number | null | undefined, neededBytes: number): string {
  if (freeBytes == null || !Number.isFinite(freeBytes) || freeBytes < 0) return ''
  if (!Number.isFinite(neededBytes) || neededBytes <= 0) return ''
  if (freeBytes >= neededBytes) return ''
  return `Pouco espaço em disco: restam ${formatBytes(freeBytes)} e o download precisa de ~${formatBytes(neededBytes)}. Libere espaço e tente de novo — sem espaço o download para no meio e o jogo não abre.`
}

/** Quanto já baixou do total: "120 MB de 340 MB". Sem total válido, ''. */
export function formatDownloadedSize(downloaded: number, total: number): string {
  if (!Number.isFinite(downloaded) || !Number.isFinite(total) || total <= 0) return ''
  return `${formatBytes(Math.min(Math.max(downloaded, 0), total))} de ${formatBytes(total)}`
}

/**
 * Vagas livres do servidor em linguagem simples: "restam 37 vagas",
 * "resta 1 vaga", "servidor cheio". Sem máximo válido, ''.
 */
export function freeSlotsLabel(online: number, max: number): string {
  if (!Number.isFinite(online) || !Number.isFinite(max) || max <= 0) return ''
  const free = Math.max(0, Math.floor(max) - Math.max(0, Math.floor(online)))
  if (free === 0) return 'servidor cheio'
  if (free === 1) return 'resta 1 vaga'
  return `restam ${free.toLocaleString('pt-BR')} vagas`
}
