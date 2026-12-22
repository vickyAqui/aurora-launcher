import { ipcMain, BrowserWindow, app } from 'electron'
import { Launcher } from 'eml-lib'
import type { Account } from 'eml-lib'
import type { IGameSettings } from './settings'
import logger from 'electron-log/main'
import { DEFAULT_PROFILE } from '../const'
import { getAdminToolConfig } from '../admintool'
import { buildLauncherConfig } from '../launchConfig'
import { endSession, spawnPlaytimeWatcher, startSession } from './stats'
import { ModpackUnavailableError, prepareMods, type IPreparedMods } from './mods'
import { applySelectedModel } from './cpm'
import { applyPerformanceProfile, applyStoredPerformanceProfile, shouldAutoApplyDefaultProfile } from '../performance'
import { getGameDir } from '../gamedir'
import { ensureFreshAccount } from './auth'
import { parseJvmArgs } from '../../src/jvmArgs'
import { buildLauncherGuardArgs } from '../launcherGuard'
import { applyGpuPreferenceSync, refreshGpuAdapters } from '../gpu'
import { saveManagedGpuPaths } from './settings'

/**
 * Hands the filtered manifest to `eml-lib` through a `data:` URL, so the downloader only ever sees
 * the mods this player should have: the right `path`, and the right file name for a mod that is off.
 */
function toDataUrl(manifest: unknown): string {
  return 'data:application/json;base64,' + Buffer.from(JSON.stringify(manifest), 'utf8').toString('base64')
}

/**
 * Quanto tempo o lançamento pode ficar sem dar nenhum sinal de vida antes de avisarmos o jogador.
 *
 * `launcher.launch()` do eml-lib não tem timeout: se o processo de patch do Forge travar (ou o Java
 * nunca fechar), a promessa nunca resolve e a janela fica em "Finalizando..." para sempre. O
 * watchdog não cancela o lançamento, mas tira o jogador de um estado sem saída e diz onde travou.
 */
const LAUNCH_IDLE_TIMEOUT_MS = 5 * 60 * 1000
const WATCHDOG_INTERVAL_MS = 15 * 1000

/**
 * O FART (ForgeAutoRenamingTool) despeja uma linha `Patching ...` para cada classe do jogo — são
 * ~33 mil linhas no patch do 1.20.1. Elas não ajudam a diagnosticar nada e incham o `main.log`,
 * então só registramos o resto (download dos mappings, heartbeat, erros) e limitamos o total.
 */
const PATCH_DEBUG_LOG_LIMIT = 200
const FART_PROGRESS_LINE = /^\s+Patching /

/** Traduz o erro do eml-lib para algo que o jogador consiga entender. */
function describeLaunchError(err: unknown): string {
  const code = (err as { code?: string } | null)?.code

  if (code === 'DOWNLOAD_ERROR') {
    return 'Não foi possível baixar os arquivos do jogo. Verifique sua conexão e tente novamente.'
  }
  if (code === 'JAVA_ERROR' || code === 'EXEC_ERROR') {
    return 'Não foi possível iniciar o Java. Confira a opção de Java nas configurações e tente novamente.'
  }
  if (code === 'PATCHER_ERROR') {
    return 'Não foi possível finalizar a instalação do Forge. Tente novamente; se continuar, reinicie o launcher.'
  }

  const message = err instanceof Error ? err.message : typeof err === 'string' ? err : ''
  return message || 'Erro inesperado ao iniciar o jogo. Veja os logs para mais detalhes.'
}

export function registerLauncherHandlers(mainWindow: BrowserWindow) {
  /**
   * O processo do Minecraft continua escrevendo no stdout depois que a janela do launcher some (o
   * jogador fechou, ou `launcherAction: 'close'` encerrou o app). Mandar IPC para uma janela
   * destruída estoura `Object has been destroyed` de dentro do EventEmitter do socket, e o Electron
   * mostra isso como "A JavaScript error occurred in the main process".
   */
  const send = (channel: string, ...args: unknown[]) => {
    if (mainWindow.isDestroyed() || mainWindow.webContents.isDestroyed()) return
    mainWindow.webContents.send(channel, ...args)
  }

  /**
   * O lançamento em andamento (preparando ou rodando) e o `Launcher` dele.
   *
   * `launchInProgress` fica verdadeiro do clique em Jogar até o processo do Minecraft fechar:
   * é o que impede um segundo lançamento por cima do primeiro. `currentLauncher` é por onde o
   * botão "Fechar jogo" encerra a instância que está aberta.
   */
  let currentLauncher: Launcher | null = null
  let launchInProgress = false

  ipcMain.handle('game:stop', async () => {
    if (!currentLauncher) return false
    try {
      const stopped = currentLauncher.stop()
      logger.log(stopped ? 'Fechamento do jogo pedido pelo jogador.' : 'Não havia jogo rodando para fechar.')
      return stopped
    } catch (err) {
      logger.error('Não foi possível fechar o jogo:', err)
      return false
    }
  })

  ipcMain.handle('game:launch', async (_event, payload: { account: Account; settings: IGameSettings; profileSlug: string }) => {
    if (launchInProgress) {
      logger.warn('Launch ignorado: já existe um jogo sendo preparado ou rodando.')
      send('game:launch_error', 'O jogo já está aberto. Feche ele antes de jogar de novo.')
      return
    }
    launchInProgress = true
    const { settings, profileSlug } = payload

    /**
     * Estado do watchdog deste lançamento. Fica na closure do handler para que dois lançamentos
     * (por exemplo, um depois de um erro) não compartilhem o mesmo timer.
     */
    let phase = 'iniciando o launcher'
    let lastActivity = Date.now()
    let failureReported = false
    let watchdog: ReturnType<typeof setInterval> | null = null
    let patchDebugLogged = 0

    const stopWatchdog = () => {
      if (watchdog) {
        clearInterval(watchdog)
        watchdog = null
      }
    }

    /** Marca que o eml-lib continua trabalhando (e, opcionalmente, em qual etapa está). */
    const touch = (nextPhase?: string) => {
      lastActivity = Date.now()
      if (nextPhase) phase = nextPhase
    }

    const fail = (reason: string) => {
      launchInProgress = false
      if (failureReported) return
      failureReported = true
      stopWatchdog()
      logger.error(`Launch failed during "${phase}":`, reason)
      send('game:launch_error', reason)
    }

    const startWatchdog = () => {
      stopWatchdog()
      lastActivity = Date.now()
      watchdog = setInterval(() => {
        if (Date.now() - lastActivity < LAUNCH_IDLE_TIMEOUT_MS) return
        fail(
          `O jogo ficou mais de ${LAUNCH_IDLE_TIMEOUT_MS / 60000} minutos sem responder durante "${phase}". ` +
            'Feche o launcher, verifique sua conexão e tente novamente.'
        )
      }, WATCHDOG_INTERVAL_MS)
    }

    startWatchdog()

    // O token da Microsoft vale ~24h, e o launcher pode ficar aberto por muito mais que isso.
    // Renova antes de baixar/abrir qualquer coisa: com um token vencido o jogo sobe e só falha na
    // autenticação com o servidor.
    let account: Account
    try {
      touch('renovando a sessão da Microsoft')
      account = await ensureFreshAccount(payload.account)
    } catch (err) {
      logger.error('Launch refused: could not refresh the Microsoft session:', err)
      fail('Não foi possível renovar sua sessão da Microsoft. Entre na conta novamente.')
      return
    }

    // Atualiza a lista de placas antes do lançamento (a detecção é assíncrona; a
    // aplicação da preferência logo antes do spawn é síncrona, usando este cache).
    if (settings.gpuAdapter && settings.gpuAdapter !== 'auto') {
      await refreshGpuAdapters()
    }

    let java: { install: 'auto' } | { install: 'manual'; absolutePath: string }
    if (settings.java === 'system') {
      java = { install: 'manual' as const, absolutePath: 'java' }
    } else if (settings.java === 'path' && settings.javaPath) {
      java = { install: 'manual' as const, absolutePath: settings.javaPath }
    } else {
      java = { install: 'auto' as const }
    }

    logger.log('Launching')

    const slug = profileSlug || DEFAULT_PROFILE.slug

    // `prepareMods` throws when the manifest cannot be verified; the launch is refused rather than
    // continued on a manifest of unknown origin. The reason goes to the window, because
    // `game:launch` is invoked fire-and-forget and a rejection here would leave the UI waiting.
    let prepared: IPreparedMods
    try {
      touch('verificando os arquivos do modpack')
      prepared = await prepareMods(slug)
    } catch (err) {
      const reason = err instanceof ModpackUnavailableError ? err.reason : (err as Error).message
      logger.error('Launch refused:', err)
      fail(reason)
      return
    }

    // Sem URL configurada, `admin` é null e o launch segue idêntico ao modo GitHub Releases.
    const admin = getAdminToolConfig(slug)
    const modpackDataUrl = toDataUrl(prepared.manifest)

    // O CPM regrava `config/cpm.json` quando o jogo fecha, então a escolha feita na aba Modelos
    // é reaplicada agora, imediatamente antes de abrir o jogo. Sem escolha no launcher, nada muda.
    try {
      applySelectedModel(slug)
    } catch (err) {
      logger.error('Could not apply the CPM model before launch:', err)
    }

    // O jogo regrava `options.txt` e os configs ao fechar. O perfil de desempenho é reaplicado
    // agora, e as flags JVM vêm do mesmo perfil. O valor do slider de RAM vence o valor salvo.
    // Na primeira abertura (sem perfil e sem `options.txt`), o perfil equilibrado entra sozinho:
    // ninguém precisa descobrir a aba Desempenho depois de o jogo já ter rodado pesado uma vez.
    let javaArgs: string[] = []
    try {
      const gameDir = getGameDir(slug)
      const userDataDir = app.getPath('userData')
      let applied = applyStoredPerformanceProfile(gameDir, userDataDir, slug, settings.memory.max)
      if (!applied && shouldAutoApplyDefaultProfile(gameDir, userDataDir, slug)) {
        applied = applyPerformanceProfile({
          gameDir,
          userDataDir,
          slug,
          profileId: 'balanced',
          memory: settings.memory.max
        })
        logger.log('Perfil de desempenho equilibrado aplicado na primeira abertura.')
      }
      if (applied?.javaArgs) javaArgs = applied.javaArgs
    } catch (err) {
      logger.error('Could not apply the performance profile before launch:', err)
    }

    // Os argumentos digitados pelo jogador vêm DEPOIS do perfil, para poder sobrescrever
    // uma flag -D dele. settings.json também é filtrado na leitura/gravação, mas repetir
    // a validação aqui cobre arquivos editados diretamente.
    const parsedExtra = parseJvmArgs(settings.extraJvmArgs)
    if (parsedExtra.errors.length > 0) {
      logger.warn('Ignored invalid extra JVM arguments:', parsedExtra.errors)
    }

    // Assinatura do Aurora Launcher (handshake guard): o mod do servidor exige este token.
    const guardArgs = buildLauncherGuardArgs(account.uuid ?? account.name ?? 'unknown')
    logger.log('[aurora-core] launcher guard token injetado para', account.name ?? account.uuid)

    const allJavaArgs = [...javaArgs, ...guardArgs, ...parsedExtra.args]
    const javaWithArgs = allJavaArgs.length > 0 ? { ...java, args: allJavaArgs } : java

    let launcher: Launcher
    try {
      launcher = new Launcher(
        buildLauncherConfig({
          slug,
          admin,
          account,
          modpackDataUrl,
          java: javaWithArgs,
          memory: {
            min: +settings.memory.min * 1024,
            max: +settings.memory.max * 1024
          },
          window: {
            width: settings.resolution.width,
            height: settings.resolution.height,
            fullscreen: settings.resolution.fullscreen
          }
        })
      )
    } catch (err) {
      // Uma configuração inválida estoura aqui, antes de existir qualquer evento para a janela.
      logger.error('Could not create the launcher:', err)
      fail(describeLaunchError(err))
      return
    }

    currentLauncher = launcher

    launcher.on('launch_compute_download', () => {
      touch('calculando o download')
      logger.log('Computing download...')
      send('game:launch_compute_download')
    })

    launcher.on('launch_download', (download) => {
      touch('baixando arquivos')
      logger.log(`Downloading ${download.total.amount} files (${download.total.size} B).`)
      send('game:launch_download', download)
    })
    launcher.on('download_progress', (progress) => {
      touch()
      send('game:download_progress', progress)
    })
    launcher.on('download_error', (error) => {
      touch()
      logger.error(`Error downloading ${error.filename}: ${error.message}`)
      send('game:download_error', error)
    })
    launcher.on('download_end', (info) => {
      touch()
      logger.log(`Downloaded ${info.downloaded.amount} files.`)
      send('game:download_end', info)
    })

    launcher.on('launch_install_loader', (loader) => {
      touch('instalando o Forge')
      logger.log(`Installing loader ${loader.type} ${loader.loaderVersion}...`)
      send('game:launch_install_loader', loader)
    })

    launcher.on('launch_extract_natives', () => {
      touch('extraindo arquivos')
      logger.log('Extracting natives...')
      send('game:launch_extract_natives')
    })
    launcher.on('extract_progress', (progress) => {
      touch()
      logger.log(`Extracted ${progress.filename}.`)
      send('game:extract_progress', progress)
    })
    launcher.on('extract_end', (info) => {
      touch()
      logger.log(`Extracted ${info.amount} files.`)
      send('game:extract_end', info)
    })

    launcher.on('launch_copy_assets', () => {
      touch('copiando assets')
      logger.log('Copying assets...')
      send('game:launch_copy_assets')
    })
    launcher.on('copy_progress', (progress) => {
      touch()
      logger.log(`Copied ${progress.filename} to ${progress.dest}.`)
      send('game:copy_progress', progress)
    })
    launcher.on('copy_end', (info) => {
      touch()
      logger.log(`Copied ${info.amount} files.`)
      send('game:copy_end', info)
    })

    launcher.on('launch_patch_loader', () => {
      touch('finalizando a instalação do Forge')
      logger.log('Patching loader...')
      send('game:launch_patch_loader')
    })
    launcher.on('patch_progress', (progress) => {
      touch()
      logger.log(`Patched ${progress.filename}.`)
      send('game:patch_progress', progress)
    })
    launcher.on('patch_error', (error) => {
      touch()
      logger.error(`Error patching ${error.filename}: ${error.message}`)
      send('game:patch_error', error)
    })
    launcher.on('patch_end', (info) => {
      touch()
      logger.log(`Patched ${info.amount} files.`)
      send('game:patch_end', info)
    })

    launcher.on('launch_check_java', () => {
      touch('verificando o Java')
      logger.log('Checking Java...')
      send('game:launch_check_java')
    })
    launcher.on('java_info', (info) => {
      touch()
      logger.log(`Using Java ${info.version} ${info.arch}`)
      send('game:java_info', info)
    })

    launcher.on('launch_clean', () => {
      touch('limpando arquivos antigos')
      logger.log('Cleaning game directory...')
      send('game:launch_clean')
    })
    launcher.on('clean_progress', (progress) => {
      touch()
      send('game:clean_progress', progress)
    })
    launcher.on('clean_end', (info) => {
      touch()
      logger.log(`Cleaned ${info.amount} files.`)
      send('game:clean_end', info)
    })

    launcher.on('launch_launch', (info) => {
      // O Minecraft vai abrir: daqui em diante o silêncio é normal (o jogo está rodando).
      stopWatchdog()
      touch('abrindo o Minecraft')
      logger.log(`Launching Minecraft ${info.version} (${info.type}${info.loaderVersion ? ` ${info.loaderVersion}` : ''})...`)

      // `launch_launch` dispara logo antes do `spawn` do eml-lib, que não espera
      // promessas: a preferência de GPU do Windows precisa ser gravada aqui, de
      // forma síncrona, para o processo do Minecraft já nascer na placa escolhida.
      try {
        const applied = applyGpuPreferenceSync(settings, getGameDir(slug))
        if (applied.exePath && applied.tier) {
          logger.log(`Preferência de GPU do Windows: ${applied.tier} para ${applied.exePath}`)
          saveManagedGpuPaths([applied.exePath])
        } else if (!applied.tier && settings.gpuManagedPaths?.length) {
          saveManagedGpuPaths([])
        }
      } catch (err) {
        logger.error('Could not apply GPU preference before launch:', err)
      }

      send('game:launch_launch', info)
      const sessionStart = startSession()
      // Com a opção padrão o launcher fecha logo depois disto: sem um vigia separado,
      // ninguém estaria acordado para encerrar a sessão quando o Minecraft fechar.
      const gamePid = launcher.minecraftProcess?.pid
      if (gamePid) spawnPlaytimeWatcher(gamePid, sessionStart)
      if (settings.launcherAction === 'close') {
        setTimeout(() => app.quit(), 5000)
      } else if (settings.launcherAction === 'hide') {
        setTimeout(() => {
          if (!mainWindow.isDestroyed()) mainWindow.minimize()
        }, 5000)
      }
      send('game:launched')
    })
    launcher.on('launch_data', (message) => {
      logger.log(message)
      send('game:launch_data', message)
    })
    launcher.on('launch_close', (code) => {
      stopWatchdog()
      if (currentLauncher === launcher) currentLauncher = null
      logger.log(`Closed with code ${code}.`)
      endSession()
      send('game:launch_close', code)
    })

    launcher.on('launch_debug', (message) => {
      touch()
      send('game:launch_debug', message)
    })
    launcher.on('patch_debug', (message) => {
      touch()
      const line = typeof message === 'string' ? message : String(message)
      // As linhas por classe do FART não dizem nada sobre o progresso real do patch.
      if (!FART_PROGRESS_LINE.test(line)) {
        if (patchDebugLogged < PATCH_DEBUG_LOG_LIMIT) {
          patchDebugLogged++
          logger.log(`[patch] ${line}`)
        } else if (patchDebugLogged === PATCH_DEBUG_LOG_LIMIT) {
          patchDebugLogged++
          logger.log(`[patch] mais de ${PATCH_DEBUG_LOG_LIMIT} linhas de depuração; o restante foi omitido.`)
        }
      }
      send('game:patch_debug', message)
    })

    try {
      await launcher.launch()
    } catch (err) {
      // Sem isso a janela ficaria em "Finalizando..." para sempre: o `game:launch` é
      // fire-and-forget no renderer, então a rejeição nunca chegaria lá sozinha.
      logger.error('Launcher error:', err)
      fail(describeLaunchError(err))
    } finally {
      stopWatchdog()
      launchInProgress = false
      if (currentLauncher === launcher) currentLauncher = null
    }
  })
}
