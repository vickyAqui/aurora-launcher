import { existsSync, mkdirSync, mkdtempSync, readFileSync, rmSync, writeFileSync } from 'node:fs'
import { tmpdir } from 'node:os'
import path from 'node:path'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

const hoisted = vi.hoisted(() => ({
  userData: '',
  handlers: new Map<string, (...args: never[]) => unknown>(),
  listeners: new Map<string, (() => void)[]>()
}))

vi.mock('electron', () => ({
  app: {
    getPath: () => hoisted.userData,
    on: (event: string, listener: () => void) => {
      const list = hoisted.listeners.get(event) ?? []
      list.push(listener)
      hoisted.listeners.set(event, list)
    },
    isPackaged: false
  },
  ipcMain: {
    handle: (channel: string, handler: (...args: never[]) => unknown) => hoisted.handlers.set(channel, handler)
  }
}))

vi.mock('electron-log/main', () => ({
  default: { log: vi.fn(), error: vi.fn(), warn: vi.fn(), info: vi.fn() }
}))

let tmp: string
let statsModule: typeof import('../electron/handlers/stats') | null = null

const HOUR = 3_600_000
const DAY = 86_400_000

function statsFile() {
  return path.join(tmp, 'userData', 'stats.json')
}

function writeStats(data: unknown) {
  const target = statsFile()
  rmSync(path.dirname(target), { recursive: true, force: true })
  mkdirSync(path.dirname(target), { recursive: true })
  writeFileSync(target, JSON.stringify(data))
}

function readStats(): any {
  return JSON.parse(readFileSync(statsFile(), 'utf-8'))
}

async function loadStats() {
  vi.resetModules()
  statsModule = await import('../electron/handlers/stats')
  return statsModule
}

beforeEach(async () => {
  tmp = mkdtempSync(path.join(tmpdir(), 'aurora-stats-'))
  hoisted.userData = path.join(tmp, 'userData')
  hoisted.handlers.clear()
  hoisted.listeners.clear()
  await loadStats()
})

afterEach(() => {
  statsModule?.endSession()
  delete process.env.AURORA_PLAYTIME_WATCH_PID
  delete process.env.AURORA_PLAYTIME_WATCH_START
  rmSync(tmp, { recursive: true, force: true })
})

describe('getPlayStats (tempo de jogo)', () => {
  it('conta a sessão em andamento sem esperar o jogo fechar', async () => {
    const stats = await loadStats()
    const start = stats.startSession()
    const played = stats.getPlayStats(start + 90 * 60_000)
    expect(played.totalPlayTimeMs).toBe(90 * 60_000)
    expect(played.launches).toBe(1)
    expect(played.lastPlayedAt).toBe(start + 90 * 60_000)
    expect(played.todayPlayTimeMs).toBe(90 * 60_000)
  })

  it('ao encerrar, soma no total uma única vez', async () => {
    const stats = await loadStats()
    const start = stats.startSession()
    expect(stats.endSession(start + 2 * HOUR)).toBe(true)
    const played = stats.getPlayStats(start + 30 * DAY)
    expect(played.totalPlayTimeMs).toBe(2 * HOUR)
    expect(played.launches).toBe(1)
    expect(played.lastPlayedAt).toBe(start + 2 * HOUR)
    // Encerrar de novo não conta a mesma partida duas vezes.
    expect(stats.endSession(start + 3 * HOUR)).toBe(false)
    expect(stats.getPlayStats(start + 30 * DAY).totalPlayTimeMs).toBe(2 * HOUR)
  })

  it('sessão abandonada fecha no último checkpoint, sem inflar com os dias parados', async () => {
    const stats = await loadStats()
    const start = Date.now() - 7 * DAY
    writeStats({
      launches: 0,
      lastPlayedAt: null,
      sessions: [{ start, end: 0, checkpoint: start + 30 * 60_000 }]
    })

    // Antes de qualquer partida nova, já mostra só o que foi realmente jogado.
    const stale = stats.getPlayStats(Date.now())
    expect(stale.totalPlayTimeMs).toBe(30 * 60_000)
    expect(stale.launches).toBe(1)

    const newStart = stats.startSession()
    const file = readStats()
    expect(file.sessions[0].end).toBe(start + 30 * 60_000)
    expect(file.totalPlayTimeMs).toBe(30 * 60_000)
    expect(file.sessions[1].start).toBe(newStart)
    expect(stats.getPlayStats(newStart).totalPlayTimeMs).toBe(30 * 60_000)
  })

  it('sessão antiga sem checkpoint não inventa tempo nenhum', async () => {
    const stats = await loadStats()
    const start = Date.now() - 7 * DAY
    writeStats({ launches: 3, lastPlayedAt: start, sessions: [{ start, end: 0 }] })

    stats.startSession()
    const file = readStats()
    expect(file.sessions[0].end).toBe(start)
    expect(file.totalPlayTimeMs).toBe(0)
    expect(file.launches).toBe(4)
  })

  it('closeSessionAt encerra uma vez só (caminho do vigia quando o launcher fechou)', async () => {
    const stats = await loadStats()
    const start = stats.startSession()
    expect(stats.closeSessionAt(start, start + HOUR)).toBe(true)
    expect(stats.closeSessionAt(start, start + 9 * HOUR)).toBe(false)
    expect(stats.getPlayStats(start + DAY).totalPlayTimeMs).toBe(HOUR)
    expect(stats.getPlayStats(start + DAY).launches).toBe(1)
  })

  it('encerrar direto num arquivo antigo (sem total acumulado) não conta a sessão em dobro', async () => {
    const stats = await loadStats()
    const now = Date.now()
    const openStart = now - 30 * 60_000
    writeStats({
      launches: 1,
      lastPlayedAt: now - 2 * HOUR,
      sessions: [
        { start: now - 3 * HOUR, end: now - 2 * HOUR },
        { start: openStart, end: 0, checkpoint: now }
      ]
    })

    expect(stats.closeSessionAt(openStart, now)).toBe(true)
    const played = stats.getPlayStats(now)
    expect(played.totalPlayTimeMs).toBe(HOUR + 30 * 60_000)
    expect(played.launches).toBe(2)
  })

  it('o total continua crescendo depois que as sessões antigas são cortadas da lista', async () => {
    const stats = await loadStats()
    const now = Date.now()
    const sessions = Array.from({ length: 501 }, (_, i) => ({
      start: now - (501 - i) * 2 * HOUR,
      end: now - (501 - i) * 2 * HOUR + HOUR
    }))
    writeStats({ launches: 501, lastPlayedAt: now, sessions })

    const newStart = stats.startSession()
    const file = readStats()
    expect(file.sessions).toHaveLength(500)
    expect(stats.getPlayStats(newStart).totalPlayTimeMs).toBe(501 * HOUR)
  })

  it('checkpoint grava que a sessão continua aberta, sem encerrá-la', async () => {
    const stats = await loadStats()
    const start = stats.startSession()
    expect(stats.checkpointSession()).toBe(true)
    const file = readStats()
    expect(file.sessions[0].start).toBe(start)
    expect(file.sessions[0].end).toBe(0)
    expect(file.sessions[0].checkpoint).toBeGreaterThanOrEqual(start)
    expect(existsSync(statsFile())).toBe(true)
  })

  it('sem nenhuma sessão, o total é zero', async () => {
    const stats = await loadStats()
    const played = stats.getPlayStats()
    expect(played.totalPlayTimeMs).toBe(0)
    expect(played.launches).toBe(0)
    expect(played.lastPlayedAt).toBeNull()
  })
})
