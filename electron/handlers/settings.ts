import { ipcMain, app, screen, dialog } from 'electron'
import logger from 'electron-log/main'
import fs from 'node:fs'
import path from 'node:path'
import os from 'node:os'
import { normalizeJvmArgs } from '../../src/jvmArgs'
import { applyGpuPreferenceSync, GPU_AUTO, refreshGpuAdapters } from '../gpu'
import { getGameDir } from '../gamedir'
import { DEFAULT_PROFILE } from '../const'

const settingsPath = path.join(app.getPath('userData'), 'settings.json')

export interface ISystemInfo {
  totalMem: number // in GB
  resolution: {
    width: number
    height: number
  }
  version: string
}

export interface IGameSettings {
  java: string
  javaPath: string
  memory: {
    min: number
    max: number
  }
  resolution: {
    width: number
    height: number
    fullscreen: boolean
  }
  launcherAction: 'close' | 'keep' | 'hide'
  /** Argumentos JVM extras digitados pelo jogador, um por linha. */
  extraJvmArgs: string
  /** ID da placa de vídeo escolhida para o Minecraft, ou `auto` (decisão do Windows). */
  gpuAdapter: string
  /** Caminhos de java.exe onde gravamos preferência de GPU, para limpeza ao trocar/voltar a auto. */
  gpuManagedPaths: string[]
}

export const DEFAULT_SETTINGS: IGameSettings = {
  java: 'bundled',
  javaPath: '',
  memory: {
    min: 1,
    max: 4
  },
  resolution: {
    width: 1280,
    height: 720,
    fullscreen: false
  },
  launcherAction: 'close',
  extraJvmArgs: '',
  gpuAdapter: GPU_AUTO,
  gpuManagedPaths: []
}

/** Atualiza só a lista de Javas gerenciados, sem sobrescrever o resto do settings.json. */
export function saveManagedGpuPaths(paths: string[]): void {
  try {
    if (!fs.existsSync(settingsPath)) return
    const stored = JSON.parse(fs.readFileSync(settingsPath, 'utf-8')) as Partial<IGameSettings>
    stored.gpuManagedPaths = paths
    fs.writeFileSync(settingsPath, JSON.stringify(stored, null, 2))
  } catch (err) {
    logger.error('Error saving GPU managed paths:', err)
  }
}

export function registerSettingsHandlers() {
  ipcMain.handle('settings:get', async () => {
    try {
      if (!fs.existsSync(settingsPath)) {
        fs.writeFileSync(settingsPath, JSON.stringify(DEFAULT_SETTINGS, null, 2))
        return DEFAULT_SETTINGS
      }
      const data = fs.readFileSync(settingsPath, 'utf-8')
      const stored = JSON.parse(data) as Partial<IGameSettings>
      return {
        ...DEFAULT_SETTINGS,
        ...stored,
        // settings.json também pode ser editado à mão: filtra de novo na leitura.
        extraJvmArgs: normalizeJvmArgs(stored.extraJvmArgs),
        gpuAdapter: typeof stored.gpuAdapter === 'string' && stored.gpuAdapter ? stored.gpuAdapter : GPU_AUTO,
        gpuManagedPaths: Array.isArray(stored.gpuManagedPaths)
          ? stored.gpuManagedPaths.filter((p): p is string => typeof p === 'string')
          : []
      }
    } catch (err) {
      logger.error('Error reading settings:', err)
      return DEFAULT_SETTINGS
    }
  })

  ipcMain.handle('settings:set', async (_event, newSettings: IGameSettings) => {
    try {
      // Caminhos gerenciados vêm do disco (fonte confiável) para limpar entries
      // antigas mesmo que o renderer esteja com estado desatualizado.
      let storedManaged: string[] = []
      try {
        if (fs.existsSync(settingsPath)) {
          const prev = JSON.parse(fs.readFileSync(settingsPath, 'utf-8')) as Partial<IGameSettings>
          if (Array.isArray(prev.gpuManagedPaths)) storedManaged = prev.gpuManagedPaths.filter((p): p is string => typeof p === 'string')
        }
      } catch {
        /* ignora leitura anterior */
      }

      const toSave: IGameSettings = {
        ...DEFAULT_SETTINGS,
        ...newSettings,
        extraJvmArgs: normalizeJvmArgs(newSettings?.extraJvmArgs),
        gpuAdapter: typeof newSettings?.gpuAdapter === 'string' && newSettings.gpuAdapter ? newSettings.gpuAdapter : GPU_AUTO,
        gpuManagedPaths: storedManaged
      }
      // Aplica a preferência assim que o jogador salva (Windows). Quando está em
      // "Automático" e não há nada para limpar, evita tocar no registro/FS do jogo.
      const shouldApplyGpu = process.platform === 'win32' && (toSave.gpuAdapter !== GPU_AUTO || toSave.gpuManagedPaths.length > 0)
      if (shouldApplyGpu) {
        if (toSave.gpuAdapter !== GPU_AUTO) await refreshGpuAdapters().catch(() => undefined)
        const applied = applyGpuPreferenceSync(toSave, getGameDir(DEFAULT_PROFILE.slug))
        toSave.gpuManagedPaths = applied.exePath && applied.tier ? [applied.exePath] : []
      } else if (toSave.gpuAdapter === GPU_AUTO) {
        toSave.gpuManagedPaths = []
      }
      fs.writeFileSync(settingsPath, JSON.stringify(toSave, null, 2))
      return true
    } catch (err) {
      logger.error('Error writing settings:', err)
      return false
    }
  })

  ipcMain.handle('system:info', async () => {
    const totalMemBytes = os.totalmem()
    const totalMemGB = Math.round(totalMemBytes / 1024 / 1024 / 1024)

    const primaryDisplay = screen.getPrimaryDisplay()
    const { width, height } = primaryDisplay.workAreaSize

    return {
      totalMem: totalMemGB,
      resolution: { width, height },
      version: app.getVersion()
    }
  })

  ipcMain.handle('settings:pick_java', async () => {
    const result = await dialog.showOpenDialog({
      properties: ['openFile'],
      filters: [{ name: 'Java Executable', extensions: ['exe', 'bin', ''] }]
    })
    return result.filePaths[0] ?? null
  })
}

