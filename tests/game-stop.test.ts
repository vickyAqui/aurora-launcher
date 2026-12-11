import { describe, expect, it, vi } from 'vitest'
import Launcher from '../node_modules/eml-lib/lib/launcher/launcher.js'

/**
 * O `stop()` que o launcher usa para fechar o jogo vem do patch local do eml-lib
 * (`patches/eml-lib+2.3.5.patch`): sem ele a biblioteca nem guarda o processo do Minecraft,
 * então estes testes também vigiam o patch estar aplicado.
 */
function launcherWithFakeProcess(process: unknown) {
  const launcher = Object.create(Launcher.prototype) as InstanceType<typeof Launcher>
  launcher.minecraftProcess = process as InstanceType<typeof Launcher>['minecraftProcess']
  return launcher
}

const runningProcess = () => ({
  // PID que não existe: no Windows o stop usa `taskkill` e nada morre de verdade no teste.
  pid: 99999999,
  exitCode: null,
  signalCode: null,
  kill: vi.fn(() => true)
})

describe('Launcher.stop (fechar o jogo pelo launcher)', () => {
  it('retorna false quando não há jogo rodando', () => {
    expect(launcherWithFakeProcess(null).stop()).toBe(false)
  })

  it('retorna false quando o processo já encerrou', () => {
    const proc = { ...runningProcess(), exitCode: 0 }
    expect(launcherWithFakeProcess(proc).stop()).toBe(false)
    expect(proc.kill).not.toHaveBeenCalled()
  })

  it('pede o encerramento de um jogo rodando', () => {
    const proc = runningProcess()
    expect(launcherWithFakeProcess(proc).stop()).toBe(true)
    if (process.platform !== 'win32') {
      expect(proc.kill).toHaveBeenCalledWith('SIGTERM')
    }
  })
})
