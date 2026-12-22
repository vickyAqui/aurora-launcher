/**
 * Escolha da placa de vídeo usada pelo Minecraft no Windows.
 *
 * O Windows não tem uma API pública para apontar um processo para um adaptador
 * específico pelo nome: o que existe é a preferência por executável em
 * `HKCU\Software\Microsoft\DirectX\UserGpuPreferences`, com `GpuPreference=1;`
 * (economia de energia / integrada) ou `GpuPreference=2;` (alta performance /
 * dedicada). O launcher detecta cada adaptador instalado, mostra a lista para o
 * jogador e mapeia a placa escolhida para essa preferência do Windows, aplicada
 * ao `java.exe` exato que o eml-lib vai spawnar — logo antes do jogo abrir.
 *
 * No Linux/macOS a detecção devolve lista vazia e a aplicação é um no-op.
 */
import { execFile, execFileSync } from 'node:child_process'
import fs from 'node:fs'
import path from 'node:path'
import logger from 'electron-log/main'
import type { IGameSettings } from './handlers/settings'

export const GPU_AUTO = 'auto'
export type GpuTier = 'high-performance' | 'power-saving'

export interface IGpuAdapter {
  /** Identificador estável (PNPDeviceID ou DeviceID do Win32_VideoController). */
  id: string
  name: string
  tier: GpuTier
  driverVersion: string
  adapterRamMB: number | null
}

const USER_GPU_PREFERENCES_KEY = 'HKCU\\Software\\Microsoft\\DirectX\\UserGpuPreferences'
const POWERSHELL_GPU_SCRIPT =
  'Get-CimInstance Win32_VideoController | Select-Object DeviceID,Name,DriverVersion,AdapterRAM,PNPDeviceID | ConvertTo-Json -Compress'

const INTEGRATED_PATTERN =
  /\b(uhd|hd graphics|iris|arc(?:\(tm\))?\s+graphics|radeon\s*(?:\(tm\)\s*)?graphics|radeon\s+vega|vega\s+\d+\s*(?:graphics|mobile)|intel(?:\(r\))?\s+graphics|integrated|integrada|graficos integrados)\b/i
const DISCRETE_PATTERN =
  /\b(geforce|rtx|gtx|quadro|tesla|radeon\s+rx|radeon\s+pro|firepro|nvidia|arc(?:\(tm\))?\s*[a-z]?\d{3,4}|discrete|dedicada)\b/i
const VIRTUAL_PATTERN =
  /microsoft basic (render|display) driver|microsoft remote display adapter|parsec virtual display|virtual display adapter/i

interface IRawVideoController {
  DeviceID?: unknown
  Name?: unknown
  DriverVersion?: unknown
  AdapterRAM?: unknown
  PNPDeviceID?: unknown
}

/** Classifica um adaptador como integrado (economia) ou dedicado (alta performance). */
export function classifyGpuTier(name: string, adapterRamMB?: number | null): GpuTier {
  if (INTEGRATED_PATTERN.test(name)) return 'power-saving'
  if (DISCRETE_PATTERN.test(name)) return 'high-performance'
  if (adapterRamMB != null && adapterRamMB >= 2048) return 'high-performance'
  return 'power-saving'
}

/** Converte a saída JSON do PowerShell (objeto único ou array) em adaptadores. */
export function parseVideoControllers(raw: unknown): IGpuAdapter[] {
  const list = Array.isArray(raw) ? raw : raw && typeof raw === 'object' ? [raw] : []
  const seen = new Set<string>()
  const adapters: IGpuAdapter[] = []

  for (const item of list as IRawVideoController[]) {
    const name = typeof item?.Name === 'string' ? item.Name.trim() : ''
    if (!name || VIRTUAL_PATTERN.test(name)) continue

    const id =
      (typeof item.PNPDeviceID === 'string' && item.PNPDeviceID.trim()) ||
      (typeof item.DeviceID === 'string' && item.DeviceID.trim()) ||
      name
    const key = id.toLowerCase()
    if (seen.has(key)) continue
    seen.add(key)

    const adapterRamMB =
      typeof item.AdapterRAM === 'number' && Number.isFinite(item.AdapterRAM) && item.AdapterRAM > 0
        ? Math.round(item.AdapterRAM / (1024 * 1024))
        : null

    adapters.push({
      id,
      name,
      tier: classifyGpuTier(name, adapterRamMB),
      driverVersion: typeof item.DriverVersion === 'string' ? item.DriverVersion.trim() : '',
      adapterRamMB
    })
  }

  return adapters
}

/** Lê as placas de vídeo instaladas (somente Windows). Nunca lança: falha devolve []. */
export function detectGpus(): Promise<IGpuAdapter[]> {
  return new Promise((resolve) => {
    if (process.platform !== 'win32') return resolve([])
    execFile(
      'powershell.exe',
      ['-NoProfile', '-NonInteractive', '-Command', POWERSHELL_GPU_SCRIPT],
      { timeout: 8000, maxBuffer: 1024 * 1024, windowsHide: true },
      (err, stdout) => {
        if (err || !stdout.trim()) {
          logger.warn('Could not detect GPU adapters:', err?.message ?? 'empty output')
          return resolve([])
        }
        try {
          resolve(parseVideoControllers(JSON.parse(stdout)))
        } catch (parseErr) {
          logger.warn('Could not parse GPU adapters:', parseErr)
          resolve([])
        }
      }
    )
  })
}

/** Cache da última detecção, usado no caminho síncrono do lançamento. */
let cachedAdapters: IGpuAdapter[] | null = null

export async function refreshGpuAdapters(): Promise<IGpuAdapter[]> {
  cachedAdapters = await detectGpus()
  return cachedAdapters
}

export function getCachedGpuAdapters(): IGpuAdapter[] {
  return cachedAdapters ?? []
}

/** `auto` ou adaptador não encontrado (ex.: eGPU desconectada) => decisão do Windows. */
export function resolveGpuTier(adapterId: string | undefined | null, adapters: IGpuAdapter[]): GpuTier | null {
  if (!adapterId || adapterId === GPU_AUTO) return null
  return adapters.find((a) => a.id === adapterId)?.tier ?? null
}

export function windowsGpuPreferenceValue(tier: GpuTier | null): string | null {
  if (tier === 'high-performance') return 'GpuPreference=2;'
  if (tier === 'power-saving') return 'GpuPreference=1;'
  return null
}

type RegRunner = (args: string[]) => string

const defaultRegRunner: RegRunner = (args) =>
  execFileSync('reg.exe', args, { encoding: 'utf8', windowsHide: true, stdio: ['ignore', 'pipe', 'pipe'] })

/** Grava (ou remove, quando `tier` é null) a preferência de GPU do Windows para um .exe. */
export function setWindowsGpuPreference(
  exePath: string,
  tier: GpuTier | null,
  run: RegRunner = defaultRegRunner
): boolean {
  if (process.platform !== 'win32' || !exePath || !path.isAbsolute(exePath)) return false
  try {
    if (tier === null) {
      try {
        run(['delete', USER_GPU_PREFERENCES_KEY, '/v', exePath, '/f'])
      } catch {
        // Valor inexistente já é o estado "Automático".
      }
    } else {
      run([
        'add',
        USER_GPU_PREFERENCES_KEY,
        '/v',
        exePath,
        '/t',
        'REG_SZ',
        '/d',
        windowsGpuPreferenceValue(tier)!,
        '/f'
      ])
    }
    return true
  } catch (err) {
    logger.warn('Could not set Windows GPU preference:', err)
    return false
  }
}

/**
 * Caminho absoluto do executável que o eml-lib realmente passa ao `spawn`,
 * espelhando `Launcher.setJava()` (jre-${X}/bin/java no modo auto).
 */
export function resolveJavaExecutable(
  settings: Pick<IGameSettings, 'java' | 'javaPath'>,
  gameDir: string,
  whereRunner: (cmd: string, args: string[]) => string = (cmd, args) =>
    execFileSync(cmd, args, { encoding: 'utf8', windowsHide: true })
): string | null {
  if (process.platform !== 'win32') return null

  let candidate: string
  if (settings.java === 'system') {
    try {
      const out = whereRunner('where.exe', ['java.exe'])
      candidate = out.split(/\r?\n/).map((line) => line.trim()).find((line) => line.length > 0) || ''
    } catch {
      return null
    }
    if (!candidate) return null
  } else if (settings.java === 'path' && settings.javaPath?.trim()) {
    candidate = settings.javaPath.trim()
  } else {
    const runtimeDir = path.join(gameDir, 'runtime')
    let jre = 'jre-17'
    try {
      const dirs = fs.readdirSync(runtimeDir).filter((entry) => /^jre-\d+$/.test(entry)).sort()
      if (dirs.length > 0) jre = dirs.includes('jre-17') ? 'jre-17' : dirs[dirs.length - 1]
    } catch {
      // Runtime ainda não baixado; o jre-17 é o padrão do Minecraft 1.20.1.
    }
    candidate = path.join(runtimeDir, jre, 'bin', 'java.exe')
  }

  if (!path.extname(candidate)) candidate += '.exe'
  return path.isAbsolute(candidate) ? path.resolve(candidate) : null
}

export interface IApplyGpuResult {
  exePath: string | null
  tier: GpuTier | null
  ok: boolean
}

/**
 * Versão síncrona usada no evento `launch_launch` (logo antes do `spawn` do
 * eml-lib, que não espera promessas). Também remove preferências de Javas
 * antigos para que trocar de Java ou voltar ao Automático não deixe lixo.
 */
export function applyGpuPreferenceSync(
  settings: Pick<IGameSettings, 'gpuAdapter' | 'gpuManagedPaths' | 'java' | 'javaPath'>,
  gameDir: string,
  adapters: IGpuAdapter[] = getCachedGpuAdapters(),
  run: RegRunner = defaultRegRunner
): IApplyGpuResult {
  if (process.platform !== 'win32') return { exePath: null, tier: null, ok: true }

  const exePath = resolveJavaExecutable(settings, gameDir)
  const tier = resolveGpuTier(settings.gpuAdapter, adapters)
  let ok = true

  const managed = Array.isArray(settings.gpuManagedPaths) ? settings.gpuManagedPaths : []
  for (const oldPath of managed) {
    if (tier === null || !exePath || oldPath.toLowerCase() !== exePath.toLowerCase()) {
      ok = setWindowsGpuPreference(oldPath, null, run) && ok
    }
  }

  if (exePath && tier) {
    ok = setWindowsGpuPreference(exePath, tier, run) && ok
  }

  return { exePath, tier, ok }
}
