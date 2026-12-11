import type { Account, IAvatar, ICape, ISkin } from 'eml-lib'
import logger from 'electron-log/renderer'
import shared from './shared'

export type ViewName = 'loading' | 'login' | 'home' | 'settings' | 'screenshots'
export type BlockingViewName = 'maintenance' | 'update'

export function getUser() {
  return shared.account
}

export async function setUser(account: Account, assets: { skins: ISkin[] | null; capes: ICape[] | null; avatar: IAvatar | null }) {
  shared.account = account
  shared.skins = assets.skins
  shared.capes = assets.capes
  shared.avatar = assets.avatar
  await updateUserInterface()
}

export function logout() {
  shared.account = null
  shared.skins = null
  shared.capes = null
  shared.avatar = null
  const nameEl = document.getElementById('user-name')
  if (nameEl) nameEl.innerText = ''
}

async function updateUserInterface() {
  if (!shared.account || !shared.skins) return

  logger.log('Updating UI for user:', shared.account.name)

  const nameEl = document.getElementById('user-name')
  const avatarEl = document.getElementById('user-avatar') as HTMLImageElement
  const nameSettingsEl = document.getElementById('settings-user-name')
  const uuidSettingsEl = document.getElementById('settings-user-uuid')
  const typeSettingsEl = document.getElementById('settings-user-type')
  const avatarSettingsEl = document.getElementById('settings-user-avatar') as HTMLImageElement

  if (nameEl) nameEl.innerText = shared.account.name
  if (avatarEl) avatarEl.src = shared.avatar?.url ?? 'https://minotar.net/avatar/steve/256.png'
  if (nameSettingsEl) nameSettingsEl.innerText = shared.account.name
  if (uuidSettingsEl) uuidSettingsEl.innerText = `UUID: ${shared.account.uuid}`
  if (typeSettingsEl) typeSettingsEl.innerHTML = getAccountIcon(shared.account.meta.type)
  if (avatarSettingsEl) avatarSettingsEl.src = shared.avatar?.url ?? 'https://minotar.net/avatar/steve/256.png'

  shared.resetMainView()
  shared.resetSkinViews()
  shared.resetCapesViews()
}

/** Destaca o item certo da barra lateral única para a tela/aba atual. */
export function syncMainNav(key: string) {
  // "settings" sem aba específica acende o primeiro item dela (Jogo).
  const effectiveKey = key === 'settings' ? 'game' : key
  document.querySelectorAll<HTMLElement>('.sidebar-item').forEach((item) => {
    const itemKey =
      item.dataset.tab ??
      (item.id === 'btn-home' ? 'home' : item.id === 'btn-screenshots' ? 'screenshots' : item.id === 'btn-settings' ? 'game' : '')

    const active = itemKey !== '' && itemKey === effectiveKey
    item.classList.toggle('active', active)
    if (active) item.setAttribute('aria-current', 'page')
    else item.removeAttribute('aria-current')
  })
}

let settingsLeaveGuard: ((destination: ViewName) => Promise<boolean>) | null = null

/** Registrado pelas Configurações: sair da tela salva antes (ou cancela a troca). */
export function setSettingsLeaveGuard(guard: ((destination: ViewName) => Promise<boolean>) | null) {
  settingsLeaveGuard = guard
}

export async function setView(view: ViewName, options?: { settingsTab?: string }): Promise<boolean> {
  const target = document.querySelector(`.view[data-view="${view}"]`) as HTMLElement
  if (!target) {
    logger.error(`View ${view} not found`)
    return false
  }

  const current = document.querySelector('.view.active')?.getAttribute('data-view') as ViewName | undefined

  // Sair das Configurações para outra tela salva primeiro; se a pessoa
  // cancelar o aviso de argumentos inválidos, a troca não acontece.
  if (current === 'settings' && view !== 'settings' && settingsLeaveGuard) {
    if (!(await settingsLeaveGuard(view))) return false
  }

  document.querySelectorAll('.view').forEach((el) => el.classList.remove('active'))
  target.classList.add('active')

  // A moldura com a barra lateral só aparece depois do login.
  document.getElementById('app')?.classList.toggle('in-app', view !== 'login')

  // A busca das Configurações filtra a barra lateral única: ao sair da tela,
  // o texto limpa para o menu voltar inteiro nas outras telas.
  if (view !== 'settings') {
    const searchInput = document.getElementById('settings-search-input') as HTMLInputElement | null
    if (searchInput?.value) {
      searchInput.value = ''
      searchInput.dispatchEvent(new Event('input'))
    }
  }

  if (view === 'home') syncMainNav('home')
  if (view === 'screenshots') syncMainNav('screenshots')
  if (view === 'settings') {
    if (options?.settingsTab) {
      // O clique na aba certa (em settings.ts) destaca o item da barra principal.
      document.querySelector<HTMLButtonElement>(`.nav-btn[data-tab="${options.settingsTab}"]`)?.click()
    } else {
      resetSettingsTab()
      syncMainNav('settings')
    }
  }

  return true
}

export function setBlockingView(view: BlockingViewName) {
  setTimeout(() => {
    document.querySelector('div#view-loading')?.classList.add('loaded')
  }, 400)
  setTimeout(() => {
    document.querySelector(`div#view-${view}`)?.classList.add('loaded')
  }, 200)
}

/** Chamadas antigas: fechar Configurações/Screenshots agora volta para a tela inicial. */
export function closeOverlay(view: ViewName) {
  if (view === 'settings' || view === 'screenshots') {
    void setView('home')
    return
  }
  document.querySelector(`.view[data-view="${view}"]`)?.classList.remove('active')
}

function getAccountIcon(type: 'msa' | 'yggdrasil' | 'azuriom' | 'crack') {
  switch (type) {
    case 'msa':
      return '<i class="fa-brands fa-microsoft"></i>Microsoft account'
    case 'yggdrasil':
      return '<i class="fa-solid fa-user"></i>Yggdrasil account'
    case 'azuriom':
      return '<i class="fa-brands fa-globe"></i>Azuriom account'
    case 'crack':
      return '<i class="fa-solid fa-user-slash"></i>Cracked account'
    default:
      return 'Unknown account type'
  }
}

function resetSettingsTab() {
  const tabButtons = document.querySelectorAll('.nav-btn')
  const tabContents = document.querySelectorAll('.tab-content')
  tabButtons.forEach((b) => b.classList.remove('active'))
  tabContents.forEach((content) => content.classList.remove('active'))

  tabButtons[0]?.classList.add('active')
  tabContents[0]?.classList.add('active')
}



