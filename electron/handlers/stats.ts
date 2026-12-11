import { ipcMain, app } from 'electron'
import fs from 'node:fs'
import path from 'node:path'
import { spawn } from 'node:child_process'
import logger from 'electron-log/main'

interface ISession {
  start: number
  end: number
  /** Último instante em que esta sessão ainda estava viva; protege contra sessão abandonada. */
  checkpoint?: number
}

interface IStats {
  launches: number
  lastPlayedAt: number | null
  sessions: ISession[]
  /**
   * Tempo total já encerrado, acumulado para sempre. Sem ele, o total era a soma das
   * últimas 500 sessões guardadas: quem jogou mais que isso via o total parar de crescer
   * (ou até diminuir) quando as sessões antigas eram cortadas da lista.
   */
  totalPlayTimeMs?: number
}

export interface IPlayStats {
  launches: number
  lastPlayedAt: number | null
  totalPlayTimeMs: number
  todayPlayTimeMs: number
  weekPlayTimeMs: number
}

const statsPath = path.join(app.getPath('userData'), 'stats.json')
const MAX_SESSIONS = 500
/** A cada quanto tempo a sessão aberta grava que ainda está viva (perda máxima numa queda). */
const CHECKPOINT_INTERVAL_MS = 30_000
const WATCHER_POLL_MS = 5_000
/** Espera extra depois que o jogo some, para dar tempo do processo principal gravar primeiro. */
const WATCHER_CONFIRM_MS = 3_000
const WATCH_PID_ENV = 'AURORA_PLAYTIME_WATCH_PID'
const WATCH_START_ENV = 'AURORA_PLAYTIME_WATCH_START'

const DEFAULT_STATS: IStats = {
  launches: 0,
  lastPlayedAt: null,
  sessions: []
}

/** Início da sessão aberta NESTE processo; `null` quando não há nenhuma sendo cronometrada aqui. */
let activeSessionStart: number | null = null
let checkpointTimer: ReturnType<typeof setInterval> | null = null

function loadStats(): IStats {
  try {
    if (fs.existsSync(statsPath)) {
      const data = JSON.parse(fs.readFileSync(statsPath, 'utf-8'))
      const sessions: ISession[] = (Array.isArray(data.sessions) ? data.sessions : [])
        .filter((s: ISession) => Number.isFinite(s?.start))
        .map((s: ISession) => ({
          start: s.start,
          end: Number(s.end) || 0,
          ...(Number.isFinite(s.checkpoint) ? { checkpoint: s.checkpoint as number } : {})
        }))
      return {
        launches: Number.isFinite(data.launches) ? data.launches : 0,
        lastPlayedAt: Number.isFinite(data.lastPlayedAt) ? data.lastPlayedAt : null,
        sessions,
        ...(Number.isFinite(data.totalPlayTimeMs) && data.totalPlayTimeMs >= 0
          ? { totalPlayTimeMs: data.totalPlayTimeMs }
          : {})
      }
    }
  } catch (err) {
    logger.error('Error reading stats:', err)
  }
  return { ...DEFAULT_STATS, sessions: [] }
}

function saveStats(stats: IStats): void {
  try {
    fs.mkdirSync(path.dirname(statsPath), { recursive: true })
    fs.writeFileSync(statsPath, JSON.stringify(stats, null, 2))
  } catch (err) {
    logger.error('Error writing stats:', err)
  }
}

/**
 * Garante o total acumulado. Arquivos antigos não têm o campo: nesse caso ele nasce da
 * soma das sessões já encerradas (a sessão aberta, se houver, ainda não conta).
 */
function ensureBankedTotal(stats: IStats): number {
  if (typeof stats.totalPlayTimeMs !== 'number' || !Number.isFinite(stats.totalPlayTimeMs) || stats.totalPlayTimeMs < 0) {
    stats.totalPlayTimeMs = stats.sessions.reduce((acc, s) => (s.end > s.start ? acc + (s.end - s.start) : acc), 0)
  }
  return stats.totalPlayTimeMs
}

/** Fim efetivo de uma sessão: o de verdade, o agora (se está aberta aqui) ou o último checkpoint. */
function effectiveEnd(session: ISession, now: number): number {
  if (session.end > 0) return session.end
  if (session.start === activeSessionStart) return Math.max(session.start, now)
  return session.checkpoint ?? session.start
}

/** Encerra a sessão no arquivo: soma o tempo no acumulado e conta a partida. */
function closeSessionInFile(stats: IStats, session: ISession, end: number): void {
  const safeEnd = Math.max(session.start, end)
  // O acumulado nasce ANTES de fechar a sessão: depois de fechar, ela entraria na soma
  // do arquivo antigo e o tempo dela seria contado duas vezes.
  const banked = ensureBankedTotal(stats)
  session.end = safeEnd
  delete session.checkpoint
  stats.totalPlayTimeMs = banked + (safeEnd - session.start)
  stats.launches += 1
  stats.lastPlayedAt = safeEnd
}

function stopCheckpointTimer(): void {
  if (checkpointTimer) {
    clearInterval(checkpointTimer)
    checkpointTimer = null
  }
}

/** Grava "ainda jogando às HH:MM" — se o launcher cair, a sessão fecha aqui, não no próximo lançamento. */
export function checkpointSession(): boolean {
  if (activeSessionStart === null) return false
  const stats = loadStats()
  const session = stats.sessions.find((s) => s.start === activeSessionStart && s.end === 0)
  if (!session) return false
  session.checkpoint = Date.now()
  saveStats(stats)
  return true
}

function startCheckpointTimer(): void {
  stopCheckpointTimer()
  checkpointTimer = setInterval(() => checkpointSession(), CHECKPOINT_INTERVAL_MS)
  checkpointTimer.unref?.()
}

export function getPlayStats(now: number = Date.now()): IPlayStats {
  const stats = loadStats()
  const banked = ensureBankedTotal(stats)

  const startOfToday = new Date(now).setHours(0, 0, 0, 0)
  const startOfWeek = startOfToday - (((new Date(now).getDay() + 6) % 7) * 86400000)

  let openElapsed = 0
  let openCount = 0
  let today = 0
  let week = 0
  let lastPlayedAt = stats.lastPlayedAt

  for (const session of stats.sessions) {
    const end = effectiveEnd(session, now)
    const duration = end - session.start
    if (duration < 0) continue
    if (session.end === 0) {
      openCount += 1
      openElapsed += duration
      if (lastPlayedAt === null || end > lastPlayedAt) lastPlayedAt = end
    }
    if (duration === 0) continue
    if (end >= startOfToday) today += duration
    if (end >= startOfWeek) week += duration
  }

  return {
    // A partida aberta já é uma vez que jogou, mesmo antes de encerrar.
    launches: stats.launches + openCount,
    lastPlayedAt,
    // O total inclui o tempo da sessão em andamento: ele cresce sozinho, sem esperar fechar o jogo.
    totalPlayTimeMs: banked + openElapsed,
    todayPlayTimeMs: today,
    weekPlayTimeMs: week
  }
}

/**
 * Abre uma sessão nova e devolve o instante em que ela começou.
 * Se a última sessão ficou aberta porque o processo anterior morreu (o padrão do launcher
 * é fechar ao abrir o jogo!), ela é encerrada no último checkpoint — nunca inventando
 * todos os dias entre uma partida e outra, como acontecia antes.
 */
export function startSession(): number {
  const stats = loadStats()
  ensureBankedTotal(stats)

  const last = stats.sessions[stats.sessions.length - 1]
  if (last && last.end === 0) {
    if (last.start === activeSessionStart) return last.start
    closeSessionInFile(stats, last, last.checkpoint ?? last.start)
  }

  const start = Date.now()
  stats.sessions.push({ start, end: 0, checkpoint: start })
  if (stats.sessions.length > MAX_SESSIONS) {
    stats.sessions = stats.sessions.slice(-MAX_SESSIONS)
  }
  saveStats(stats)

  activeSessionStart = start
  startCheckpointTimer()
  return start
}

export function endSession(end: number = Date.now()): boolean {
  const stats = loadStats()
  for (let i = stats.sessions.length - 1; i >= 0; i--) {
    const session = stats.sessions[i]
    if (session.end !== 0) continue
    closeSessionInFile(stats, session, end)
    saveStats(stats)
    if (session.start === activeSessionStart) {
      activeSessionStart = null
      stopCheckpointTimer()
    }
    return true
  }
  return false
}

/**
 * Encerra a sessão que começou em `start`, se ela ainda estiver aberta. É o caminho do
 * processo-vigia quando o launcher principal já fechou: se os dois tentarem, o primeiro
 * a gravar ganha e o outro não conta duas vezes.
 */
export function closeSessionAt(start: number, end: number = Date.now()): boolean {
  const stats = loadStats()
  const session = stats.sessions.find((s) => s.start === start && s.end === 0)
  if (!session) return false
  closeSessionInFile(stats, session, end)
  saveStats(stats)
  if (session.start === activeSessionStart) {
    activeSessionStart = null
    stopCheckpointTimer()
  }
  return true
}

/**
 * Sobe um processo-vigia separado só para esperar o Minecraft fechar e gravar o tempo.
 * Precisa dele porque, com a opção padrão "fechar o launcher ao jogar", o processo
 * principal morre segundos depois da abertura — sem vigia, a sessão nunca era encerrada
 * e o tempo de jogo só aparecia (errado) na partida seguinte.
 */
export function spawnPlaytimeWatcher(gamePid: number, sessionStart: number): boolean {
  try {
    const args = app.isPackaged ? [] : [path.join(__dirname, '..', 'main.js')]
    const child = spawn(process.execPath, args, {
      detached: true,
      stdio: 'ignore',
      windowsHide: true,
      env: {
        ...process.env,
        [WATCH_PID_ENV]: String(gamePid),
        [WATCH_START_ENV]: String(sessionStart)
      }
    })
    child.unref()
    return true
  } catch (err) {
    logger.error('Não foi possível iniciar o vigia do tempo de jogo:', err)
    return false
  }
}

/**
 * Modo vigia: chamado no lugar de abrir a janela quando este processo nasceu só para
 * acompanhar o jogo. Devolve `true` quando assumiu esse papel (e já está vigiando).
 */
export function runPlaytimeWatcherIfRequested(): boolean {
  const gamePid = Number(process.env[WATCH_PID_ENV])
  const sessionStart = Number(process.env[WATCH_START_ENV])
  if (!Number.isInteger(gamePid) || gamePid <= 0 || !Number.isFinite(sessionStart) || sessionStart <= 0) return false

  const tick = () => {
    let alive = true
    try {
      process.kill(gamePid, 0)
    } catch (err) {
      // ESRCH: o processo sumiu. EPERM: ele existe, só não é nosso para matar.
      alive = (err as NodeJS.ErrnoException)?.code === 'EPERM'
    }
    if (alive) {
      setTimeout(tick, WATCHER_POLL_MS)
      return
    }
    setTimeout(() => {
      closeSessionAt(sessionStart, Date.now())
      process.exit(0)
    }, WATCHER_CONFIRM_MS)
  }

  tick()
  return true
}

export function registerStatsHandlers() {
  ipcMain.handle('stats:get', async () => {
    return getPlayStats()
  })

  // Ao sair (inclusive pelo "fechar ao jogar"), deixa o último checkpoint gravado.
  app.on('before-quit', () => {
    checkpointSession()
  })
}
