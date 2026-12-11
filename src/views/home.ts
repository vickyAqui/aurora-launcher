import { setView, getUser } from '../state'
import { game, mods, news, server, settings, profiles, stats, system } from '../ipc'
import { marked } from 'marked'
import DOMPurify from 'dompurify'
import logger from 'electron-log/renderer'
import { openScreenshots } from './screenshots'
import { setIndeterminate } from '../progress'
import { Dialog } from './dialog'
import {
  formatBytes,
  formatSpeed,
  formatPlayDuration,
  livePlayTimeMs,
  formatRunningTime,
  formatDownloadEta,
  formatDownloadedSize,
  formatRelativeDay,
  freeSlotsLabel,
  pingQualityLabel,
  escapeHtml,
  stripMinecraftFormatting,
  shouldShowWhatsNew,
  whatsNewForVersion,
  WHATS_NEW_SEEN_KEY,
  diskSpaceWarning,
  packSizeLabel
} from '../format'

marked.use({
  renderer: {
    link(link) {
      const href = link.href ?? '#'
      const titleAttr = link.title ? ` title="${link.title}"` : ''
      return `<a href="${href}" target="_blank" rel="noopener noreferrer"${titleAttr}>${link.text}</a>`
    }
  }
})

const formatDate = (value: string | Date) => {
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return ''
  return date.toLocaleDateString('pt-BR', { day: '2-digit', month: 'short', year: 'numeric' })
}

const parseNews = (rawContent: string) =>
  DOMPurify.sanitize(marked.parse(rawContent) as string, {
    ADD_ATTR: ['target']
  })

const HEX_COLOR = /^#[0-9a-fA-F]{6}$/

const isHexColor = (color: unknown): color is string => typeof color === 'string' && HEX_COLOR.test(color)

const backgroundColor = (color: string) => {
  if (!isHexColor(color)) return 'rgba(127, 119, 221, 0.12)'
  const r = parseInt(color.slice(1, 3), 16)
  const g = parseInt(color.slice(3, 5), 16)
  const b = parseInt(color.slice(5, 7), 16)
  return `rgba(${r}, ${g}, ${b}, 0.12)`
}

export function initHome() {
  const playBtn = document.getElementById('btn-play')
  const playHint = document.getElementById('play-hint')
  const playSummaryEl = document.getElementById('play-summary')
  const offlineHintEl = document.getElementById('server-offline-hint')
  const pingLabelEl = document.getElementById('server-ping-label')
  const runningPanel = document.getElementById('running-panel')
  const runningText = document.getElementById('running-text')
  const runningElapsed = document.getElementById('running-elapsed')
  const stopBtn = document.getElementById('btn-stop-game') as HTMLButtonElement | null
  const settingsBtn = document.getElementById('btn-settings')
  const progressContainer = document.getElementById('launch-progress-container')
  const progressBar = document.getElementById('launch-progress-bar')
  const progressLabel = document.getElementById('launch-progress-label')
  const progressPercent = document.getElementById('launch-progress-percent')
  const downloadList = document.getElementById('download-list')
  const statusDot = document.getElementById('server-status-dot')
  const statusText = document.getElementById('server-status-text')
  const statusIndicator = document.getElementById('server-status-indicator')
  const playerCount = document.getElementById('player-count')
  const newsList = document.getElementById('news-list')
  const progressSpeed = document.getElementById('launch-progress-speed')
  const progressSize = document.getElementById('launch-progress-size')
  const serverSlotsEl = document.getElementById('server-slots')
  const serverCardState = document.getElementById('server-card-state')
  const serverMotdEl = document.getElementById('server-motd')
  const serverPingEl = document.getElementById('server-ping')
  const serverVersionEl = document.getElementById('server-version')
  const playersBarFill = document.getElementById('players-bar-fill')
  const refreshNewsBtn = document.getElementById('btn-refresh-news')
  const failureLogsBtn = document.getElementById('btn-open-logs-on-failure')

  let selectedProfile: any = null
  let allProfiles: any[] = []
  let totalToDownload = 0
  let totalDownloadedByType: { type: string; size: number }[] = []
  let patchedProcessors = 0
  const downloadItems = new Map<string, HTMLElement>()

  let launching = false
  let gameRunning = false
  let serverOnline: boolean | null = null
  let stoppingGame = false
  let runningStartedAt = 0
  let runningTimer: ReturnType<typeof setInterval> | null = null
  let stopFallbackTimer: ReturnType<typeof setTimeout> | null = null

  // Último total buscado no processo principal: a tela soma o tempo corrido por cima
  // dele a cada segundo, então o tempo de jogo anda sozinho enquanto joga.
  let playStatsTotalMs: number | null = null
  let playStatsFetchedAt = 0

  const renderPlayTimeTotal = () => {
    const totalTimeEl = document.getElementById('stat-total-time')
    if (!totalTimeEl || playStatsTotalMs === null) return
    const total = gameRunning
      ? livePlayTimeMs(playStatsTotalMs, playStatsFetchedAt, runningStartedAt, Date.now())
      : playStatsTotalMs
    totalTimeEl.innerText = formatPlayDuration(total)
  }

  const updateStats = async () => {
    const totalTimeEl = document.getElementById('stat-total-time')
    const launchesEl = document.getElementById('stat-launches')
    const lastPlayedEl = document.getElementById('stat-last-played')
    try {
      const fetchedAt = Date.now()
      const playStats = await stats.get()
      playStatsTotalMs = playStats.totalPlayTimeMs
      playStatsFetchedAt = fetchedAt
      if (totalTimeEl) renderPlayTimeTotal()
      if (launchesEl) launchesEl.innerText = playStats.launches.toLocaleString('pt-BR')
      if (lastPlayedEl) {
        // "hoje"/"ontem"/"há 3 dias" na tela; a data completa continua no título (tooltip).
        const relative = playStats.lastPlayedAt ? formatRelativeDay(playStats.lastPlayedAt) : ''
        lastPlayedEl.innerText = relative || '—'
        if (playStats.lastPlayedAt) {
          lastPlayedEl.title = new Date(playStats.lastPlayedAt).toLocaleString('pt-BR')
        }
      }
    } catch (err) {
      logger.error('Error loading stats:', err)
    }
  }

  /** O aviso de servidor offline só aparece com a tela de jogo parada — nunca por cima do download. */
  const syncOfflineHint = () => {
    if (!offlineHintEl) return
    const show = serverOnline === false && !launching && !gameRunning
    offlineHintEl.classList.toggle('hidden', !show)
  }

  const hidePlayChrome = () => {
    playSummaryEl?.classList.add('hidden')
    offlineHintEl?.classList.add('hidden')
  }

  const showPlayChrome = () => {
    if (playSummaryEl && playSummaryEl.innerText.trim()) playSummaryEl.classList.remove('hidden')
    syncOfflineHint()
  }

  const setProgressAria = (pct: number) => {
    progressBar?.parentElement?.setAttribute('aria-valuenow', String(Math.round(Math.min(Math.max(pct, 0), 100))))
  }

  /**
   * Resumo do que vai abrir ao apertar Jogar (perfil · conta · RAM · tela), como o
   * "pronto para jogar" dos outros launchers. Recarrega ao fechar as Configurações,
   * onde RAM e tela são trocadas, sem precisar reiniciar o launcher.
   */
  const loadPlaySummary = async () => {
    if (!playSummaryEl) return
    try {
      // O tamanho do pack vem junto (como nos outros launchers): quem vai baixar 1,3 GB
      // pela primeira vez descobre antes de apertar Jogar, não no meio do download.
      const [config, packInfo] = await Promise.all([
        settings.get(),
        mods.downloadInfo().catch(() => null)
      ])
      const user = getUser()
      const parts: string[] = []
      if (selectedProfile?.name) parts.push(String(selectedProfile.name))
      if (user?.name) parts.push(user.name)
      if (config?.memory?.max) parts.push(`${config.memory.max} GB de RAM`)
      if (config?.resolution) {
        parts.push(
          config.resolution.fullscreen
            ? 'tela cheia'
            : `${config.resolution.width}×${config.resolution.height}`
        )
      }
      if (packInfo) {
        const sizeLabel = packSizeLabel(packInfo.totalBytes, packInfo.fileCount)
        if (sizeLabel) parts.push(sizeLabel)
      }
      playSummaryEl.innerText = parts.join(' · ')
      const visible = parts.length > 0 && !launching && !gameRunning
      playSummaryEl.classList.toggle('hidden', !visible)
    } catch (err) {
      logger.error('Error loading play summary:', err)
      playSummaryEl.classList.add('hidden')
    }
  }

  const loadProfiles = async () => {
    allProfiles = await profiles.get()
    if (allProfiles.length > 0) {
      selectedProfile = allProfiles[0]
      updateServerStatus()
      void loadPlaySummary()
    }
  }

  const updateServerStatus = async () => {
    const statOnline = document.getElementById('stat-online')
    if (statusDot) {
      statusDot.classList.remove('online', 'offline')
      statusDot.classList.add('pinging')
    }
    if (statusText) statusText.innerHTML = 'Verificando...'
    if (playerCount) playerCount.innerHTML = ''
    if (statOnline) statOnline.innerText = '—'
    if (serverCardState) {
      serverCardState.className = 'server-state'
      serverCardState.innerText = 'Verificando...'
    }
    if (serverPingEl) serverPingEl.innerText = '—'
    if (pingLabelEl) pingLabelEl.innerText = 'ping'
    if (serverVersionEl) serverVersionEl.innerText = '—'
    if (serverMotdEl) {
      serverMotdEl.innerText = ''
      serverMotdEl.classList.add('hidden')
    }
    if (playersBarFill) {
      playersBarFill.style.width = '0%'
      playersBarFill.parentElement?.setAttribute('aria-valuenow', '0')
    }
    if (serverSlotsEl) {
      serverSlotsEl.innerText = ''
      serverSlotsEl.classList.add('hidden')
    }

    // O endereço fica só no processo principal, para perguntar se o servidor está
    // online: a tela nunca o recebe nem o mostra.
    const status = selectedProfile ? await server.getStatus() : null

    if (status) {
      serverOnline = true
      if (statusDot) {
        statusDot.classList.remove('pinging', 'offline')
        statusDot.classList.add('online')
      }
      if (statusText) statusText.innerHTML = 'Online'
      if (serverCardState) {
        serverCardState.className = 'server-state online'
        serverCardState.innerText = 'Online'
      }
      if (playerCount) {
        playerCount.innerHTML = `<i class="fa-fw fa-solid fa-users"></i>&nbsp;&nbsp;${status.players.online.toLocaleString('pt-BR')} / ${status.players.max.toLocaleString('pt-BR')}`
      }
      if (statOnline) statOnline.innerText = status.players.online.toLocaleString('pt-BR')
      if (serverPingEl) serverPingEl.innerText = Number.isFinite(status.ping) ? `${Math.round(status.ping)} ms` : '—'
      if (pingLabelEl) pingLabelEl.innerText = pingQualityLabel(status.ping)
      if (serverVersionEl) {
        serverVersionEl.innerText = status.version?.trim() ? status.version.trim() : '—'
        serverVersionEl.title = status.version ?? ''
      }
      if (serverMotdEl) {
        const motd = stripMinecraftFormatting(status.motd ?? '')
        serverMotdEl.innerText = motd
        serverMotdEl.classList.toggle('hidden', !motd)
      }
      if (playersBarFill) {
        const pct = status.players.max > 0 ? Math.min((status.players.online / status.players.max) * 100, 100) : 0
        playersBarFill.style.width = `${pct}%`
        playersBarFill.parentElement?.setAttribute('aria-valuenow', String(Math.round(pct)))
        playersBarFill.parentElement?.setAttribute(
          'title',
          `Jogadores online: ${status.players.online.toLocaleString('pt-BR')} de ${status.players.max.toLocaleString('pt-BR')}`
        )
      }
      if (serverSlotsEl) {
        const slots = freeSlotsLabel(status.players.online, status.players.max)
        serverSlotsEl.innerText = slots
        serverSlotsEl.classList.toggle('hidden', !slots)
      }
      syncOfflineHint()
    } else {
      serverOnline = false
      if (statusDot) {
        statusDot.classList.remove('pinging', 'online')
        statusDot.classList.add('offline')
      }
      if (statusText) statusText.innerHTML = 'Offline'
      if (serverCardState) {
        serverCardState.className = 'server-state offline'
        serverCardState.innerText = 'Offline'
      }
      if (playerCount) playerCount.innerHTML = ''
      if (statOnline) statOnline.innerText = '0'
      if (serverPingEl) serverPingEl.innerText = '—'
      if (serverVersionEl) serverVersionEl.innerText = '—'
      syncOfflineHint()
    }
  }

  const showNewsFallback = (message: string, withRetry: boolean) => {
    if (!newsList) return
    newsList.innerHTML = `
      <article class="news-article">
        <div class="article-content"><p>${escapeHtml(message)}</p></div>
        ${withRetry ? '<button type="button" class="btn btn-ghost btn-sm news-retry" id="btn-retry-news"><i class="fa-solid fa-rotate"></i><span>Tentar de novo</span></button>' : ''}
      </article>
    `
    newsList.querySelector('#btn-retry-news')?.addEventListener('click', () => void loadNews())
  }

  const loadNews = async () => {
    if (!newsList) return
    newsList.innerHTML = '<div class="news-loading"><i class="fa-solid fa-spinner fa-spin"></i><span>Carregando novidades...</span></div>'

    let feed: any[] = []
    try {
      feed = (await news.getNews()) ?? []
    } catch (err) {
      logger.error('Error loading news:', err)
      showNewsFallback('Não deu para carregar as novidades agora.', true)
      return
    }

    newsList.innerHTML = ''

    if (feed.length === 0) {
      const defaultArticle = `
        <article class="news-article">
          <div class="article-meta">
            <div class="author">
              <i class="fa-solid fa-star" style="color: var(--accent-yellow)"></i>
              <span>Aurora Studios Team</span>
            </div>
            <span class="separator">•</span>
            <span class="date">${new Date().toLocaleDateString('pt-BR', { day: '2-digit', month: 'short', year: 'numeric' })}</span>
            <span class="separator">•</span>
            <div class="tags-container">
              <span class="tag" style="color: var(--accent-cyan); background-color: var(--accent-cyan-soft)">Servidor</span>
              <span class="tag" style="color: var(--accent-violet); background-color: var(--primary-soft)">Novo Universo</span>
            </div>
          </div>

          <h3>✦ Bem-vindo à Terra dos Sonhos ✦</h3>

          <div class="article-content">
            <p>O launcher oficial da Aurora Studios foi totalmente renovado com a estética <strong>Terra dos Sonhos</strong>!</p>
            <p>Explore nosso universo espacial mágico repleto de estrelas amarelas reluzentes, eventos estelares e muito mais.</p>
          </div>
        </article>
      `
      newsList.innerHTML = defaultArticle
      return
    }

    // Só as primeiras novidades aparecem de início; o resto fica recolhido atrás de "mostrar mais".
    const NEWS_VISIBLE_COUNT = 3
    feed.forEach((item: any, index: number) => {
      const authorName = item.author?.username ?? 'Equipe Aurora'
      const tags = Array.isArray(item.tags) ? item.tags : []
      let tagsHTML = ''
      tags.forEach((tag: any) => {
        const tagName = escapeHtml(String(tag?.name ?? tag?.title ?? 'Novidade'))
        const tagColor = isHexColor(tag?.color) ? tag.color : '#66d2ea'
        tagsHTML += `<span class="tag" style="color: ${tagColor}; background-color: ${backgroundColor(tag.color)}">${tagName}</span>`
      })
      const imageURL = typeof item.image === 'string' && /^https?:\/\//i.test(item.image) ? escapeHtml(item.image) : ''
      const articleHTML = `
        <article class="news-article${index >= NEWS_VISIBLE_COUNT ? ' hidden' : ''}">
          <div class="article-meta">
            <div class="author">
              <img src="https://minotar.net/helm/${encodeURIComponent(authorName)}/24" alt="" />
              <span>${escapeHtml(authorName)}</span>
            </div>
            <span class="separator">•</span>
            <span class="date">${formatDate(item.createdAt)}</span>
            ${tagsHTML ? `<span class="separator">•</span><div class="tags-container">${tagsHTML}</div>` : ''}
          </div>

          <h3>${escapeHtml(String(item.title ?? 'Novidade'))}</h3>

          ${imageURL ? `<img src="${imageURL}" alt="" onerror="this.style.display='none'"/>` : ''}

          <div class="article-content">
            ${parseNews(String(item.content ?? ''))}
          </div>
        </article>
      `

      newsList.insertAdjacentHTML('beforeend', articleHTML)
    })

    if (feed.length > NEWS_VISIBLE_COUNT) {
      const moreBtn = document.createElement('button')
      moreBtn.type = 'button'
      moreBtn.className = 'btn btn-ghost btn-sm news-more'
      moreBtn.innerHTML = `<i class="fa-solid fa-chevron-down"></i><span>Mostrar mais novidades (${feed.length - NEWS_VISIBLE_COUNT})</span>`
      moreBtn.addEventListener('click', () => {
        newsList.querySelectorAll('.news-article.hidden').forEach((el) => el.classList.remove('hidden'))
        moreBtn.remove()
      })
      newsList.appendChild(moreBtn)
    }
  }

  /**
   * Aviso de "o que mudou" uma única vez, na primeira abertura da versão nova
   * (padrão dos outros launchers): a versão vista é gravada antes de mostrar,
   * então fechar o launcher sem clicar não faz o aviso voltar toda vez.
   */
  const maybeShowWhatsNew = async () => {
    try {
      const info = await system.getInfo()
      const seen = localStorage.getItem(WHATS_NEW_SEEN_KEY)
      if (!shouldShowWhatsNew(seen, info.version)) return
      const highlights = whatsNewForVersion(info.version)
      if (!highlights) return
      localStorage.setItem(WHATS_NEW_SEEN_KEY, info.version)
      await Dialog.show(
        `O que chegou de novo:\n\n${highlights.join('\n')}`,
        [{ text: 'Entendi', type: 'ok' }],
        `Novidades da versão ${info.version}`
      )
    } catch (err) {
      logger.error('Error loading whats new:', err)
    }
  }

  loadProfiles()
  updateServerStatus()
  loadNews()
  updateStats()
  void loadPlaySummary()
  void maybeShowWhatsNew()

  // Fechar as Configurações (onde RAM e tela mudam) atualiza o resumo sem reiniciar o launcher.
  const settingsViewEl = document.getElementById('view-settings')
  if (settingsViewEl) {
    new MutationObserver(() => {
      if (!settingsViewEl.classList.contains('active')) void loadPlaySummary()
    }).observe(settingsViewEl, { attributes: true, attributeFilter: ['class'] })
  }

  // O tempo de jogo se atualiza sozinho: busca de novo de tempos em tempos e sempre
  // que a pessoa volta para a tela inicial, sem precisar fechar e abrir o jogo.
  setInterval(() => {
    if (!document.hidden) void updateStats()
  }, 30000)

  const homeViewEl = document.getElementById('view-home')
  if (homeViewEl) {
    new MutationObserver(() => {
      if (homeViewEl.classList.contains('active')) void updateStats()
    }).observe(homeViewEl, { attributes: true, attributeFilter: ['class'] })
  }

  statusIndicator?.addEventListener('click', () => updateServerStatus())
  const serverStatusInterval = setInterval(updateServerStatus, 60000)

  document.addEventListener('visibilitychange', () => {
    if (document.hidden) {
      clearInterval(serverStatusInterval)
    }
  })

  refreshNewsBtn?.addEventListener('click', () => void loadNews())

  // A falha ao abrir o jogo deixa o caminho para os logs na própria tela.
  failureLogsBtn?.addEventListener('click', () => {
    void setView('settings', { settingsTab: 'logs' })
  })

  document.getElementById('btn-home')?.addEventListener('click', () => {
    void setView('home')
  })

  settingsBtn?.addEventListener('click', () => {
    void setView('settings')
  })

  const screenshotsBtn = document.getElementById('btn-screenshots')
  screenshotsBtn?.addEventListener('click', () => {
    openScreenshots()
  })

  /** Confere o espaço em disco antes de baixar qualquer coisa; espaço curto pergunta antes. */
  const confirmDiskSpace = async (): Promise<boolean> => {
    try {
      const info = await mods.downloadInfo()
      const warning = diskSpaceWarning(info.freeBytes, info.neededBytes)
      if (!warning) return true
      return await Dialog.show(`${warning}\n\nContinuar mesmo assim?`, [
        { text: 'Voltar', type: 'cancel' },
        { text: 'Continuar', type: 'danger' }
      ], 'Pouco espaço em disco')
    } catch (err) {
      // Não deu para conferir: segue o jogo (o aviso de erro do download continua existindo).
      logger.error('Error checking disk space before launch:', err)
      return true
    }
  }

  const startLaunch = async () => {
    if (launching || gameRunning) return
    const user = getUser()
    if (!user) return
    if (!(await confirmDiskSpace())) return
    launching = true
    setIndeterminate(progressBar, progressPercent, true)
    if (playBtn) playBtn.style.display = 'none'
    if (playHint) playHint.style.display = 'none'
    hidePlayChrome()
    setProgressAria(0)
    if (progressContainer) progressContainer.classList.remove('hidden')
    if (progressBar) progressBar.style.width = '0%'
    if (progressPercent) progressPercent.innerText = '0%'
    if (progressSpeed) progressSpeed.innerText = ''
    if (progressSize) progressSize.innerText = ''
    if (downloadList) {
      downloadList.innerHTML = ''
      downloadItems.clear()
      totalDownloadedByType = []
    }
    failureLogsBtn?.classList.add('hidden')

    const config = await settings.get()

    const message = `
Ready to launch the game with the following settings:
      
👤 Account: ${user.name}
🧠 RAM: ${config.memory.min} - ${config.memory.max}
☕️ Java: ${config.java}
🖥️ Resolution: ${config.resolution.width}x${config.resolution.height}
🚀 Action on launch: ${config.launcherAction}
    `

    logger.log(message)
    try {
      await game.launch({ account: user, settings: config, profileSlug: selectedProfile?.slug })
    } catch (err) {
      logger.error('Falha ao chamar o launch:', err)
      showLaunchRefusal((err as Error).message)
    }
  }

  playBtn?.addEventListener('click', () => void startLaunch())

  // Enter joga quando a tela inicial está aberta e nada mais está em foco/usando a tecla.
  document.addEventListener('keydown', (event) => {
    if (event.key !== 'Enter' || launching || gameRunning) return
    if (!document.getElementById('view-home')?.classList.contains('active')) return
    const target = event.target as HTMLElement | null
    if (target && ['INPUT', 'TEXTAREA', 'SELECT', 'BUTTON', 'A'].includes(target.tagName)) return
    if (target?.isContentEditable) return
    event.preventDefault()
    void startLaunch()
  })

  function stopRunningTimers() {
    if (runningTimer) {
      clearInterval(runningTimer)
      runningTimer = null
    }
    if (stopFallbackTimer) {
      clearTimeout(stopFallbackTimer)
      stopFallbackTimer = null
    }
  }

  /**
   * Puts the Play button back and clears the progress/running readouts.
   *
   * Used when the game actually closes, so a player is left with a button they can press again
   * instead of a panel stuck on a message that will never change.
   */
  function resetLaunchUi() {
    launching = false
    gameRunning = false
    stoppingGame = false
    stopRunningTimers()
    if (runningText) runningText.innerText = 'Jogo rodando'
    if (runningElapsed) runningElapsed.innerText = '0:00'
    if (stopBtn) stopBtn.disabled = false
    if (runningPanel) runningPanel.classList.add('hidden')
    if (playBtn) playBtn.style.display = 'block'
    if (playHint) playHint.style.display = 'block'
    showPlayChrome()
    setProgressAria(0)
    if (progressContainer) progressContainer.classList.add('hidden')
    if (progressBar) progressBar.style.width = '0%'
    if (progressPercent) progressPercent.innerText = ''
    if (progressSpeed) progressSpeed.innerText = ''
    if (progressSize) progressSize.innerText = ''
    failureLogsBtn?.classList.add('hidden')
    void updateStats()
  }

  /**
   * Troca o botão Jogar pelo aviso de jogo aberto, com o tempo decorrido e o botão de fechar.
   *
   * Fica assim até o Minecraft fechar de verdade (`game:launch_close`): antes, o Jogar voltava
   * 10 segundos depois da abertura e permitia lançar uma segunda cópia por cima da que rodava.
   */
  function showRunningUi() {
    gameRunning = true
    stoppingGame = false
    runningStartedAt = Date.now()
    if (runningText) runningText.innerText = 'Jogo rodando'
    if (runningElapsed) runningElapsed.innerText = formatRunningTime(0)
    if (stopBtn) stopBtn.disabled = false
    if (progressContainer) progressContainer.classList.add('hidden')
    if (playBtn) playBtn.style.display = 'none'
    if (playHint) playHint.style.display = 'none'
    hidePlayChrome()
    if (runningPanel) runningPanel.classList.remove('hidden')
    stopRunningTimers()
    runningTimer = setInterval(() => {
      if (runningElapsed) runningElapsed.innerText = formatRunningTime(Date.now() - runningStartedAt)
      renderPlayTimeTotal()
    }, 1000)
    void updateStats()
  }

  /**
   * Shows why the launch was refused by the main process.
   *
   * The progress panel stays visible on purpose: it is the only part of the Home view with room for
   * a sentence, and the reason is the whole point of refusing. `game:launch` is fire-and-forget, so
   * without this channel a refused launch would just sit on "Preparando download..." forever.
   */
  function showLaunchRefusal(reason: string) {
    launching = false
    gameRunning = false
    stoppingGame = false
    stopRunningTimers()
    if (runningPanel) runningPanel.classList.add('hidden')
    setIndeterminate(progressBar, progressPercent, false)
    if (playBtn) playBtn.style.display = 'block'
    if (playHint) playHint.style.display = 'block'
    showPlayChrome()
    setProgressAria(0)
    if (progressContainer) progressContainer.classList.remove('hidden')
    if (progressBar) progressBar.style.width = '0%'
    if (progressPercent) progressPercent.innerText = ''
    if (progressSpeed) progressSpeed.innerText = ''
    if (progressSize) progressSize.innerText = ''
    if (progressLabel) progressLabel.innerText = `Não foi possível iniciar o jogo: ${reason}`
    failureLogsBtn?.classList.remove('hidden')
  }

  game.launchError((reason) => {
    logger.error('Launch recusado pelo processo principal:', reason)
    showLaunchRefusal(reason)
  })

  game.launchComputeDownload(() => {
    setIndeterminate(progressBar, progressPercent, true)
    if (progressLabel) progressLabel.innerText = 'Preparando download...'
    if (progressPercent) progressPercent.innerText = ''
    if (progressSpeed) progressSpeed.innerText = ''
    if (progressSize) progressSize.innerText = ''
  })
  game.launchDownload((download) => {
    setIndeterminate(progressBar, progressPercent, false)
    totalToDownload = download.total.size
    if (progressLabel) progressLabel.innerText = `Baixando arquivos...`
  })
  game.downloadProgress((progress) => {
    if (!totalDownloadedByType.find((t) => t.type === progress.type)) {
      totalDownloadedByType.push({ type: progress.type, size: progress.downloaded.size })
    } else {
      totalDownloadedByType[totalDownloadedByType.findIndex((t) => t.type === progress.type)].size = progress.downloaded.size
    }
    if (progressBar && progressLabel && progressPercent) {
      const downloadedSum = totalDownloadedByType.reduce((acc, curr) => acc + curr.size, 0)
      const pct = totalToDownload > 0 ? Math.min((downloadedSum / totalToDownload) * 100, 100) : 0
      progressBar.style.width = `${pct}%`
      setProgressAria(pct)
      progressLabel.innerText = `Baixando ${progress.type === 'JAVA' ? 'Java' : 'arquivos do jogo'}...`
      progressPercent.innerText = `${Math.round(pct)}%`
      if (progressSpeed) {
        // Velocidade sozinha não diz muito: junta o tempo restante estimado, como os outros launchers.
        const speedText = progress.speed && progress.speed > 0 ? formatSpeed(progress.speed) : ''
        const etaText = formatDownloadEta(downloadedSum, totalToDownload, progress.speed ?? 0)
        progressSpeed.innerText = [speedText, etaText].filter(Boolean).join(' · ')
      }
      // Percentual sozinho engana: "120 MB de 340 MB" mostra o tamanho real do download.
      if (progressSize) progressSize.innerText = formatDownloadedSize(downloadedSum, totalToDownload)
    }
    if (downloadList && progress.filename && progress.type === 'MOD') {
      updateDownloadItem(downloadList, downloadItems, progress.filename, progress)
    }
  })

  function updateDownloadItem(
    container: HTMLElement,
    items: Map<string, HTMLElement>,
    filename: string,
    progress: { fileSize?: number; fileDownloaded?: number; fileSpeed?: number }
  ) {
    let item = items.get(filename)
    if (!item) {
      item = document.createElement('div')
      item.className = 'download-item'
      item.innerHTML = `
        <div class="download-item-icon"><i class="fa-solid fa-cube"></i></div>
        <div class="download-item-main">
          <div class="download-item-name">${filename}</div>
          <div class="download-item-bar-bg"><div class="download-item-bar-fill"></div></div>
        </div>
        <div class="download-item-meta"><span class="download-item-status">0%</span></div>
      `
      container.appendChild(item)
      items.set(filename, item)
    }

    const fill = item.querySelector('.download-item-bar-fill') as HTMLElement
    const status = item.querySelector('.download-item-status') as HTMLElement
    const total = progress.fileSize ?? 0
    const downloaded = progress.fileDownloaded ?? 0
    const pct = total > 0 ? Math.min((downloaded / total) * 100, 100) : 0

    if (fill) fill.style.width = `${pct}%`

    if (total > 0 && downloaded >= total) {
      item.classList.add('done')
      status.innerText = 'Concluído'
    } else if (progress.fileSpeed) {
      status.innerText = `${formatSpeed(progress.fileSpeed)}`
    } else if (total > 0) {
      status.innerText = `${formatBytes(downloaded)} / ${formatBytes(total)}`
    } else {
      status.innerText = formatBytes(downloaded)
    }
  }

  game.launchInstallLoader(() => {
    setIndeterminate(progressBar, progressPercent, true)
    if (progressLabel) progressLabel.innerText = 'Extraindo arquivos...'
    if (progressPercent) progressPercent.innerText = ''
    if (progressSpeed) progressSpeed.innerText = ''
    if (progressSize) progressSize.innerText = ''
  })
  game.launchExtractNatives(() => {
    setIndeterminate(progressBar, progressPercent, true)
    if (progressLabel) progressLabel.innerText = 'Extraindo arquivos...'
  })
  game.launchCopyAssets(() => {
    setIndeterminate(progressBar, progressPercent, true)
    if (progressLabel) progressLabel.innerText = 'Extraindo arquivos...'
  })
  game.launchPatchLoader(() => {
    patchedProcessors = 0
    setIndeterminate(progressBar, progressPercent, true)
    if (progressLabel) progressLabel.innerText = 'Finalizando...'
  })
  game.patchProgress(() => {
    // O eml-lib só avisa quando um processador do Forge termina. Mostrar a contagem deixa claro
    // que a etapa ainda está andando, em vez de parecer travada em "Finalizando...".
    patchedProcessors++
    if (progressLabel) progressLabel.innerText = `Finalizando... (${patchedProcessors})`
  })
  game.launchLaunch(() => {
    setIndeterminate(progressBar, progressPercent, true)
    if (progressLabel) progressLabel.innerText = 'Abrindo o Minecraft...'
  })
  game.launched(() => {
    showRunningUi()
  })

  game.launchClose(() => {
    // O jogo fechou (pelo botão Fechar jogo ou pelo próprio Minecraft): Jogar volta.
    resetLaunchUi()
    updateStats()
  })

  stopBtn?.addEventListener('click', async () => {
    if (!gameRunning || stoppingGame) return

    const confirmed = await Dialog.show(
      'Fechar o jogo agora?\n\nO progresso que ainda não foi salvo pode ser perdido. Para sair sem perder nada, feche o jogo pelo menu dele.',
      [
        { text: 'Cancelar', type: 'cancel' },
        { text: 'Fechar jogo', type: 'danger' }
      ],
      'Fechar o jogo'
    )
    if (!confirmed || !gameRunning) return

    stoppingGame = true
    if (stopBtn) stopBtn.disabled = true
    if (runningText) runningText.innerText = 'Fechando o jogo...'

    try {
      const stopped = await game.stop()
      if (!stopped) {
        // Nada estava rodando no processo principal: a tela volta ao botão Jogar.
        resetLaunchUi()
        return
      }
      // O `launch_close` no processo principal volta a tela quando o processo morrer;
      // isto é só a rede de segurança caso esse aviso não chegue.
      if (gameRunning) {
        stopFallbackTimer = setTimeout(() => {
          if (gameRunning) resetLaunchUi()
        }, 15000)
      }
    } catch (err) {
      logger.error('Falha ao fechar o jogo:', err)
      stoppingGame = false
      if (stopBtn) stopBtn.disabled = false
      if (runningText) runningText.innerText = 'Jogo rodando'
      await Dialog.show('Não foi possível fechar o jogo. Feche ele pelo menu do Minecraft ou tente de novo.', [
        { text: 'OK', type: 'ok' }
      ])
    }
  })
}





