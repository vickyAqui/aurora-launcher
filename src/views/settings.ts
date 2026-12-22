import { setView, setSettingsLeaveGuard, syncMainNav, type ViewName } from '../state'
import { settings, system, java, gpu, packs, update, logs, mods, cpm } from '../ipc'
import { logoutCurrentAccount } from '../account'
import { Dialog } from './dialog'
import { enhanceSelect, type CustomSelect } from './dropdown'
import type { IGameSettings } from '../../electron/handlers/settings'
import type { IDetectedJava } from '../../electron/handlers/java'
import type { IGpuAdapter } from '../../electron/gpu'
import type { IPackEntry } from '../../electron/handlers/packs'
import type { IModEntry } from '../../electron/handlers/mods'
import type { ICpmState } from '../../electron/handlers/cpm'
import logger from 'electron-log/renderer'
import { formatRemaining, formatSpeed, formatBytes, findSettingsTabs } from '../format'
import { CpmViewer } from '../cpmViewer'
import { initPerformanceTab, refreshPerformanceTab } from './performance'
import { initModDiagnosis } from './modDiagnosis'
import type { UpdateProgress } from '../../electron/handlers/update'
import { normalizeJvmArgs, parseJvmArgs } from '../jvmArgs'

const resolutionList = [
  { label: 'Auto (default)', value: '854x480', width: 854, height: 480 },
  { label: 'Fullscreen', value: 'fullscreen', width: 854, height: 480 },
  { label: '2560x1440 (1440p)', value: '2560x1440', width: 2560, height: 1440 },
  { label: '1920x1080 (1080p)', value: '1920x1080', width: 1920, height: 1080 },
  { label: '1600x900', value: '1600x900', width: 1600, height: 900 },
  { label: '1366x768', value: '1366x768', width: 1366, height: 768 },
  { label: '1280x1024', value: '1280x1024', width: 1280, height: 1024 },
  { label: '1280x720 (720p)', value: '1280x720', width: 1280, height: 720 },
  { label: '1024x768', value: '1024x768', width: 1024, height: 768 },
  { label: '800x600', value: '800x600', width: 800, height: 600 }
]

let currentSettings: IGameSettings
const customSelects = new Map<string, CustomSelect>()

export async function initSettings() {
  const sysInfo = await system.getInfo()
  currentSettings = await settings.get()

  initUIListeners()
  initDualSlider(sysInfo.totalMem)
  initFormValues(sysInfo.resolution)
  enhanceSettingsSelects()
  initJavaDetection()
  initGpuDetection()
  initModsTab()
  initPacksTab()
  initCpmTab()
  initPerformanceTab()
  initUpdateCheck()
  initLogsTab()

  const versionElem = document.getElementById('version')
  if (versionElem) versionElem.innerText = `Aurora Studios v${sysInfo.version}`
}

function enhanceSettingsSelects() {
  for (const id of ['resolution-select', 'launcher-action-select', 'java-select', 'gpu-select']) {
    const el = document.getElementById(id) as HTMLSelectElement | null
    if (el && !customSelects.has(id)) customSelects.set(id, enhanceSelect(el))
  }
}

/** Sair da tela de Configurações salva primeiro (uma vez só, quando é logout, sem salvar). */
let leaveWithoutSaving = false

function initUIListeners() {
  const closeBtn = document.getElementById('btn-close-settings')
  const tabContents = document.querySelectorAll('.tab-content')
  const tabButtons = document.querySelectorAll('.nav-btn')
  const logoutBtn = document.getElementById('btn-logout')

  setSettingsLeaveGuard(async (destination: ViewName) => {
    if (destination === 'login' || leaveWithoutSaving) {
      leaveWithoutSaving = false
      return true
    }
    return saveSettings()
  })

  closeBtn?.addEventListener('click', () => {
    void setView('home')
  })

  logoutBtn?.addEventListener('click', async () => {
    if (
      await Dialog.show('Sair da conta?', [
        { text: 'Cancelar', type: 'cancel' },
        { text: 'Sair', type: 'danger' }
      ])
    ) {
      leaveWithoutSaving = true
      const hasNext = await logoutCurrentAccount()
      void setView(hasNext ? 'home' : 'login')
    }
  })

  tabButtons.forEach((btn) => {
    btn.addEventListener('click', () => {
      const targetTab = btn.getAttribute('data-tab')
      if (!targetTab) return
      // As abas vivem na barra lateral única: clicar nelas fora das
      // Configurações troca de tela de verdade para a aba escolhida
      // (o setView clica a aba de novo, já com a tela ativa).
      if (!document.getElementById('view-settings')?.classList.contains('active')) {
        void setView('settings', { settingsTab: targetTab })
        return
      }
      tabButtons.forEach((b) => b.classList.remove('active'))
      btn.classList.add('active')
      tabContents.forEach((c) => (c.id === `tab-${targetTab}` ? c.classList.add('active') : c.classList.remove('active')))
      document.getElementById('settings-content')?.scrollTo({ top: 0 })
      syncMainNav(targetTab)
      if (targetTab === 'models') loadCpmModels(true)
      if (targetTab === 'performance') void refreshPerformanceTab()
    })
  })

  initSettingsSearch()
  initJvmArgsField()
}

/**
 * Busca no topo das Configurações: digitar "RAM" ou "shader" esconde, na
 * barra lateral única, as abas que não casam e leva para a primeira aba que
 * casa — como nos outros launchers, sem caçar o ajuste aba por aba.
 * Apagar o texto mostra tudo de novo.
 */
function initSettingsSearch() {
  const input = document.getElementById('settings-search-input') as HTMLInputElement | null
  if (!input) return
  const emptyEl = document.getElementById('settings-search-empty')
  const sidebarEl = document.querySelector('.home-sidebar')
  const tabButtons = document.querySelectorAll<HTMLButtonElement>('.nav-btn')

  const applySearch = () => {
    const query = input.value.trim()
    const matches = findSettingsTabs(input.value)

    // Buscando, os títulos de grupo somem: só as abas que casam ficam na lista.
    sidebarEl?.classList.toggle('is-searching', query !== '')

    tabButtons.forEach((btn) => {
      const tab = btn.getAttribute('data-tab') ?? ''
      btn.classList.toggle('hidden', query !== '' && !matches.includes(tab))
    })
    emptyEl?.classList.toggle('hidden', !(query !== '' && matches.length === 0))

    if (!query || matches.length === 0) return
    const first = matches[0]
    const activeTab = document.querySelector('.nav-btn.active')?.getAttribute('data-tab')
    if (first && (!activeTab || !matches.includes(activeTab))) {
      document.querySelector<HTMLButtonElement>(`.nav-btn[data-tab="${first}"]`)?.click()
    }
  }

  input.addEventListener('input', applySearch)
  input.addEventListener('keydown', (event) => {
    if (event.key !== 'Enter') return
    const first = findSettingsTabs(input.value)[0]
    if (first) document.querySelector<HTMLButtonElement>(`.nav-btn[data-tab="${first}"]`)?.click()
  })
}

function initDualSlider(maxRamSystem: number) {
  maxRamSystem = Math.min(maxRamSystem, 16)
  const minInput = document.getElementById('ram-min') as HTMLInputElement
  const maxInput = document.getElementById('ram-max') as HTMLInputElement
  const fill = document.getElementById('ram-track-fill')
  const minLabel = document.getElementById('ram-min-label')
  const maxLabel = document.getElementById('ram-max-label')

  if (!minInput || !maxInput || !fill) return

  minInput.max = maxRamSystem.toString()
  maxInput.max = maxRamSystem.toString()

  const gap = 0.5
  const updateSlider = (e?: Event) => {
    let minVal = parseFloat(minInput.value)
    let maxVal = parseFloat(maxInput.value)

    if (maxVal - minVal < gap) {
      if (e?.target === minInput) {
        minInput.value = (maxVal - gap).toString()
        minVal = parseFloat(minInput.value)
      } else {
        maxInput.value = (minVal + gap).toString()
        maxVal = parseFloat(maxInput.value)
      }
    }

    if (minLabel) minLabel.innerText = `${minVal} GB`
    if (maxLabel) maxLabel.innerText = `${maxVal} GB`

    const range = maxRamSystem - parseFloat(minInput.min)
    const minPercent = ((minVal - parseFloat(minInput.min)) / range) * 100
    const maxPercent = ((maxVal - parseFloat(maxInput.min)) / range) * 100

    fill.style.left = `${minPercent}%`
    fill.style.width = `${maxPercent - minPercent}%`
  }

  minInput.addEventListener('input', updateSlider)
  maxInput.addEventListener('input', updateSlider)
  updateSlider()
}

function initFormValues(resolution: { width: number; height: number }) {
  if (!currentSettings) return

  const minInput = document.getElementById('ram-min') as HTMLInputElement
  const maxInput = document.getElementById('ram-max') as HTMLInputElement
  const resolutionSelect = document.getElementById('resolution-select') as HTMLSelectElement
  const launcherActionSelect = document.getElementById('launcher-action-select') as HTMLSelectElement
  const javaSelect = document.getElementById('java-select') as HTMLSelectElement

  if (minInput) minInput.value = currentSettings.memory.min + ''
  if (maxInput) maxInput.value = currentSettings.memory.max + ''
  if (resolutionSelect) {
    const availableResolutions = getAvailableResolutions(resolution)
    resolutionSelect.innerHTML = ''
    availableResolutions.forEach((res) => {
      const option = document.createElement('option')
      option.value = res.value
      option.innerText = res.label
      resolutionSelect.appendChild(option)
    })

    resolutionSelect.value = currentSettings.resolution.fullscreen
      ? 'fullscreen'
      : `${currentSettings.resolution.width}x${currentSettings.resolution.height}`
  }
  if (launcherActionSelect) launcherActionSelect.value = currentSettings.launcherAction
  if (javaSelect) javaSelect.value = currentSettings.java === 'bundled' || currentSettings.java === 'system' || currentSettings.java === 'path' ? currentSettings.java : 'bundled'

  const gpuSelect = document.getElementById('gpu-select') as HTMLSelectElement | null
  if (gpuSelect) {
    gpuSelect.value = currentSettings.gpuAdapter && currentSettings.gpuAdapter !== 'auto' ? currentSettings.gpuAdapter : 'auto'
  }

  const jvmArgsInput = document.getElementById('extra-jvm-args') as HTMLTextAreaElement | null
  if (jvmArgsInput) {
    jvmArgsInput.value = currentSettings.extraJvmArgs ?? ''
    renderJvmArgsStatus(jvmArgsInput.value)
  }

  minInput.dispatchEvent(new Event('input'))
}

function initJvmArgsField() {
  const input = document.getElementById('extra-jvm-args') as HTMLTextAreaElement | null
  input?.addEventListener('input', () => renderJvmArgsStatus(input.value))
}

function renderJvmArgsStatus(raw: string) {
  const status = document.getElementById('jvm-args-status')
  if (!status) return

  const result = parseJvmArgs(raw)
  status.classList.remove('ok', 'error')
  if (result.errors.length > 0) {
    status.classList.add('error')
    status.innerText = result.errors.join(' ')
  } else if (result.args.length > 0) {
    status.classList.add('ok')
    status.innerText = `${result.args.length} argumento(s) válido(s).${result.warnings.length ? ' ' + result.warnings.join(' ') : ''}`
  } else {
    status.innerText = result.warnings.join(' ')
  }
}

/** Retorna false quando o jogador cancela o aviso de argumentos inválidos. */
async function saveSettings(): Promise<boolean> {
  const minInput = document.getElementById('ram-min') as HTMLInputElement
  const maxInput = document.getElementById('ram-max') as HTMLInputElement
  const launcherActionSelect = document.getElementById('launcher-action-select') as HTMLSelectElement
  const resolutionSelect = document.getElementById('resolution-select') as HTMLSelectElement
  const javaSelect = document.getElementById('java-select') as HTMLSelectElement
  const jvmArgsInput = document.getElementById('extra-jvm-args') as HTMLTextAreaElement | null
  const rawJvmArgs = jvmArgsInput?.value ?? ''
  const jvmArgsResult = parseJvmArgs(rawJvmArgs)

  if (jvmArgsResult.errors.length > 0) {
    const salvar = await Dialog.show(
      'Estes argumentos JVM foram ignorados:\n\n' +
        jvmArgsResult.errors.join('\n') +
        '\n\nSalvar apenas os argumentos válidos?',
      [
        { text: 'Voltar', type: 'cancel' },
        { text: 'Salvar sem eles', type: 'ok' }
      ],
      'Argumentos JVM'
    )
    if (!salvar) return false
  }

  const extraJvmArgs = normalizeJvmArgs(rawJvmArgs)
  if (jvmArgsInput) {
    jvmArgsInput.value = extraJvmArgs
    renderJvmArgsStatus(extraJvmArgs)
  }

  const gpuSelect = document.getElementById('gpu-select') as HTMLSelectElement | null
  const gpuAdapter = gpuSelect?.value && gpuSelect.value !== 'auto' ? gpuSelect.value : 'auto'

  const newSettings: IGameSettings = {
    ...currentSettings,
    memory: {
      min: parseFloat(minInput.value),
      max: parseFloat(maxInput.value)
    },
    resolution: {
      height: resolutionList.find((r) => r.value === resolutionSelect.value)?.height ?? 854,
      width: resolutionList.find((r) => r.value === resolutionSelect.value)?.width ?? 480,
      fullscreen: resolutionSelect.value === 'fullscreen'
    },
    java: javaSelect.value === 'bundled' ? 'bundled' : javaSelect.value === 'system' ? 'system' : 'path',
    javaPath: currentSettings.javaPath,
    launcherAction: launcherActionSelect.value as 'close' | 'keep' | 'hide',
    extraJvmArgs,
    gpuAdapter,
    gpuManagedPaths: currentSettings.gpuManagedPaths ?? []
  }

  await settings.set(newSettings)
  currentSettings = newSettings
  return true
}

function getAvailableResolutions(systemResolution: { width: number; height: number }) {
  return resolutionList.filter((res) => res.width <= systemResolution.width && res.height <= systemResolution.height)
}

function initJavaDetection() {
  const detectBtn = document.getElementById('btn-detect-java') as HTMLButtonElement
  const pickBtn = document.getElementById('btn-pick-java') as HTMLButtonElement

  detectBtn?.addEventListener('click', () => {
    detectJava()
  })

  pickBtn?.addEventListener('click', async () => {
    const picked = await settings.pickJava()
    if (!picked) return
    currentSettings.javaPath = picked
    customSelects.get('java-select')?.setValue('path')
    detectJava()
  })

  detectJava()
}

async function detectJava() {
  const detectBtn = document.getElementById('btn-detect-java') as HTMLButtonElement
  const original = detectBtn.innerHTML

  detectBtn.disabled = true
  detectBtn.innerHTML = '<i class="fa-solid fa-spinner fa-spin"></i>'

  try {
    const list = await java.detect()
    renderDetectedJava(list)
  } catch (err) {
    logger.error('Error detecting Java:', err)
    renderDetectedJava([])
  } finally {
    detectBtn.disabled = false
    detectBtn.innerHTML = original
  }
}

function renderDetectedJava(list: IDetectedJava[]) {
  const container = document.getElementById('java-detected-list')!
  const status = document.getElementById('java-detected-status')!
  const javaSelect = document.getElementById('java-select') as HTMLSelectElement

  const pathOption = javaSelect.querySelector<HTMLOptionElement>('option[value="path"]')
  if (pathOption && currentSettings.javaPath) {
    const active = list.find((e) => e.path === currentSettings.javaPath)
    pathOption.textContent = active
      ? `Java ${active.version} · ${active.path}`
      : `Java personalizado · ${currentSettings.javaPath}`
  }
  customSelects.get('java-select')?.refresh()

  container.innerHTML = ''

  if (list.length === 0) {
    status.innerText = 'Nenhum Java encontrado no sistema.'
    return
  }

  status.innerText = ''

  for (const entry of list) {
    const item = document.createElement('div')
    item.className = 'java-detected-item'
    if (currentSettings.java === 'path' && currentSettings.javaPath === entry.path) {
      item.classList.add('active')
    }
    item.innerHTML = `
      <div class="java-detected-info">
        <span class="java-detected-version">Java ${entry.version}</span>
        <span class="java-detected-path">${entry.path}</span>
      </div>
      <span class="java-detected-badge">${entry.arch}${entry.fromPath ? ' · PATH' : ''}</span>
    `
    item.addEventListener('click', () => {
      currentSettings.javaPath = entry.path
      customSelects.get('java-select')?.setValue('path')
      renderDetectedJava(list)
    })
    container.appendChild(item)
  }
}

function initGpuDetection() {
  const detectBtn = document.getElementById('btn-detect-gpus') as HTMLButtonElement | null
  detectBtn?.addEventListener('click', () => {
    void detectGpus()
  })
  void detectGpus()
}

async function detectGpus() {
  const detectBtn = document.getElementById('btn-detect-gpus') as HTMLButtonElement | null
  const original = detectBtn?.innerHTML ?? ''

  if (detectBtn) {
    detectBtn.disabled = true
    detectBtn.innerHTML = '<i class="fa-solid fa-spinner fa-spin"></i>'
  }

  try {
    const list = await gpu.detect()
    renderDetectedGpus(list)
  } catch (err) {
    logger.error('Error detecting GPUs:', err)
    renderDetectedGpus([])
  } finally {
    if (detectBtn) {
      detectBtn.disabled = false
      detectBtn.innerHTML = original
    }
  }
}

function renderDetectedGpus(list: IGpuAdapter[]) {
  const container = document.getElementById('gpu-detected-list')
  const status = document.getElementById('gpu-detected-status')
  const select = document.getElementById('gpu-select') as HTMLSelectElement | null
  if (!container || !status || !select) return

  const saved = currentSettings.gpuAdapter || 'auto'
  select.innerHTML = ''
  const auto = document.createElement('option')
  auto.value = 'auto'
  auto.textContent = 'Automático (Windows decide)'
  select.appendChild(auto)

  for (const adapter of list) {
    const option = document.createElement('option')
    option.value = adapter.id
    const tierLabel = adapter.tier === 'high-performance' ? 'dedicada · alta performance' : 'integrada · economia'
    option.textContent = `${adapter.name} (${tierLabel})`
    select.appendChild(option)
  }

  const selectedStillExists = saved === 'auto' || list.some((a) => a.id === saved)
  select.value = selectedStillExists ? saved : 'auto'
  if (!selectedStillExists && saved !== 'auto') {
    status.innerText = 'A placa escolhida antes não foi encontrada; usando "Automático".'
  }
  customSelects.get('gpu-select')?.refresh()

  container.innerHTML = ''
  if (list.length === 0) {
    status.innerText = 'Nenhuma placa detectada (ou recurso indisponível neste sistema). O Minecraft vai usar a configuração padrão do sistema.'
    return
  }

  if (selectedStillExists) status.innerText = ''

  for (const adapter of list) {
    const item = document.createElement('div')
    item.className = 'java-detected-item'
    if (select.value === adapter.id) item.classList.add('active')
    const ram = adapter.adapterRamMB ? ` · ${adapter.adapterRamMB >= 1024 ? `${(adapter.adapterRamMB / 1024).toFixed(1)} GB` : `${adapter.adapterRamMB} MB`}` : ''
    const tierLabel = adapter.tier === 'high-performance' ? 'Alta performance' : 'Economia'
    item.innerHTML = `
      <div class="java-detected-info">
        <span class="java-detected-version">${adapter.name}</span>
        <span class="java-detected-path">${tierLabel}${ram}</span>
      </div>
      <span class="java-detected-badge">${adapter.tier === 'high-performance' ? 'dedicada' : 'integrada'}</span>
    `
    item.addEventListener('click', () => {
      customSelects.get('gpu-select')?.setValue(adapter.id)
      renderDetectedGpus(list)
    })
    container.appendChild(item)
  }
}

let allMods: IModEntry[] = []

function initModsTab() {
  const searchInput = document.getElementById('mods-search-input') as HTMLInputElement | null
  const openBtn = document.getElementById('btn-open-mods')
  const refreshBtn = document.getElementById('btn-refresh-mods')

  searchInput?.addEventListener('input', () => renderMods())
  openBtn?.addEventListener('click', async () => {
    await mods.openFolder()
  })
  refreshBtn?.addEventListener('click', () => {
    loadMods()
  })

  initModDiagnosis(() => {
    void loadMods()
  })

  loadMods()
}

async function loadMods() {
  const container = document.getElementById('mods-list')!

  container.innerHTML = '<div class="mods-loading"><i class="fa-solid fa-spinner fa-spin"></i><span>Carregando...</span></div>'

  try {
    const data = await mods.list()
    allMods = data.mods
    renderMods()
  } catch (err) {
    logger.error('Error loading mods:', err)
    container.innerHTML = '<p class="mods-error">Erro ao carregar mods.</p>'
  }
}

function updateModsCount(visible: number = allMods.length) {
  const countEl = document.getElementById('mods-count')
  if (!countEl) return

  const total = allMods.length
  const enabledCount = allMods.filter((mod) => mod.enabled).length
  const scope = visible === total ? `${total} mods` : `${visible} de ${total} mods`

  countEl.innerText = `${scope} · ${enabledCount} ativos`
}

function renderMods() {
  const container = document.getElementById('mods-list')
  if (!container) return

  const searchInput = document.getElementById('mods-search-input') as HTMLInputElement | null
  const term = (searchInput?.value ?? '').trim().toLowerCase()
  const visible = term ? allMods.filter((mod) => mod.name.toLowerCase().includes(term)) : allMods

  updateModsCount(visible.length)

  container.innerHTML = ''

  if (visible.length === 0) {
    container.innerHTML = `<p class="mods-empty">${term ? 'Nenhum mod encontrado.' : 'Nenhum mod no modpack.'}</p>`
    return
  }

  for (const mod of visible) {
    container.appendChild(buildModItem(mod))
  }
}

function buildModItem(mod: IModEntry): HTMLElement {
  const item = document.createElement('div')
  item.className = `mod-item${mod.enabled ? '' : ' disabled'}`

  item.innerHTML = `
    <div class="mod-info">
      <div class="mod-icon">
        <i class="fa-solid fa-cube"></i>
      </div>
      <div class="mod-details">
        <span class="mod-name"></span>
        <span class="mod-filename"></span>
      </div>
    </div>
    <div class="pack-item-actions">
      <label class="mod-toggle" title="${mod.installed ? '' : 'Disponível após o primeiro download do modpack'}">
        <input type="checkbox" ${mod.enabled ? 'checked' : ''} ${mod.installed ? '' : 'disabled'} />
        <span class="mod-toggle-slider"></span>
      </label>
    </div>
  `

  const nameEl = item.querySelector('.mod-name') as HTMLElement
  const filenameEl = item.querySelector('.mod-filename') as HTMLElement
  nameEl.textContent = mod.name

  const refreshFilename = () => {
    const status = !mod.installed
      ? 'será instalado no próximo início'
      : mod.enabled
        ? 'ativo'
        : mod.defaultOff
          ? 'vem desligado no pack · você pode ligar'
          : 'desativado'
    filenameEl.textContent = `${mod.size ? formatBytes(mod.size) + ' · ' : ''}${status}`
  }
  refreshFilename()

  const checkbox = item.querySelector('input[type="checkbox"]') as HTMLInputElement
  checkbox.addEventListener('change', async () => {
    const ok = await mods.setEnabled(mod.name, checkbox.checked)

    if (!ok) {
      checkbox.checked = !checkbox.checked
      await Dialog.show('Não foi possível alterar este mod.', [{ text: 'OK', type: 'ok' }])
      return
    }

    mod.enabled = checkbox.checked
    item.classList.toggle('disabled', !mod.enabled)
    refreshFilename()
    updateModsCount()
  })

  return item
}

async function initPacksTab() {
  const openResourcepacks = document.getElementById('btn-open-resourcepacks')
  const openShaderpacks = document.getElementById('btn-open-shaderpacks')

  openResourcepacks?.addEventListener('click', async () => {
    const data = await packs.list()
    await packs.openFolder(data.resourcePacksDir)
  })

  openShaderpacks?.addEventListener('click', async () => {
    const data = await packs.list()
    await packs.openFolder(data.shaderPacksDir)
  })

  await loadPacks()
}

async function loadPacks() {
  const resourceList = document.getElementById('resourcepacks-list')!
  const shaderList = document.getElementById('shaderpacks-list')!

  try {
    const data = await packs.list()
    renderPackList(resourceList, data.resourcePacks, 'resource')
    renderPackList(shaderList, data.shaderPacks, 'shader')
  } catch (err) {
    logger.error('Error loading packs:', err)
    resourceList.innerHTML = '<p class="mods-error">Erro ao carregar packs.</p>'
    shaderList.innerHTML = ''
  }
}

function renderPackList(container: HTMLElement, packEntries: IPackEntry[], kind: 'resource' | 'shader') {
  container.innerHTML = ''

  if (packEntries.length === 0) {
    container.innerHTML = `<p class="mods-empty">Nenhum ${kind === 'resource' ? 'resource pack' : 'shader pack'} instalado.</p>`
    return
  }

  for (const pack of packEntries) {
    const item = document.createElement('div')
    item.className = 'mod-item'
    item.innerHTML = `
      <div class="mod-info">
        <div class="mod-icon" style="color: ${pack.type === 'zip' ? 'var(--accent-yellow)' : 'var(--accent-cyan)'}">
          <i class="fa-solid ${pack.type === 'zip' ? 'fa-file-zipper' : 'fa-folder'}"></i>
        </div>
        <div class="mod-details">
          <span class="mod-name">${pack.name}</span>
          <span class="mod-filename">${pack.type === 'zip' ? 'arquivo .zip' : 'pasta'}</span>
        </div>
      </div>
      <div class="pack-item-actions">
        <label class="mod-toggle">
          <input type="checkbox" ${pack.enabled ? 'checked' : ''} />
          <span class="mod-toggle-slider"></span>
        </label>
        <button class="btn btn-ghost btn-delete-pack" title="Excluir">
          <i class="fa-solid fa-trash"></i>
        </button>
      </div>
    `

    const checkbox = item.querySelector('input[type="checkbox"]') as HTMLInputElement
    checkbox.addEventListener('change', async () => {
      const ok = kind === 'resource' ? await packs.setResourcePack(pack.name, checkbox.checked) : await packs.setShaderPack(pack.name, checkbox.checked)
      if (!ok) {
        checkbox.checked = !checkbox.checked
        await Dialog.show('Não foi possível alterar este pack.', [{ text: 'OK', type: 'ok' }])
      }
    })

    const deleteBtn = item.querySelector('.btn-delete-pack') as HTMLButtonElement
    deleteBtn.addEventListener('click', async (e) => {
      e.stopPropagation()
      const confirmed = await Dialog.show(`Excluir "${pack.name}"?`, [
        { text: 'Cancelar', type: 'cancel' },
        { text: 'Excluir', type: 'danger' }
      ])
      if (!confirmed) return

      const ok = await packs.delete(pack.path)
      if (ok) {
        await loadPacks()
      } else {
        await Dialog.show('Não foi possível excluir este pack.', [{ text: 'OK', type: 'ok' }])
      }
    })

    container.appendChild(item)
  }
}

let cpmState: ICpmState | null = null
let cpmViewer: CpmViewer | null = null
let cpmPreviewName: string | null | undefined
let cpmPreviewToken = 0

function initCpmTab() {
  const openBtn = document.getElementById('btn-open-models')
  const refreshBtn = document.getElementById('btn-refresh-models')
  const applyBtn = document.getElementById('btn-apply-model')

  openBtn?.addEventListener('click', async () => {
    await cpm.openFolder()
  })

  refreshBtn?.addEventListener('click', () => {
    loadCpmModels(false)
  })

  applyBtn?.addEventListener('click', () => {
    if (cpmPreviewName !== undefined) applyCpmModel(cpmPreviewName)
  })

  loadCpmModels(false)
}

/** Creates the 3D viewer the first time it is needed, once the canvas is on screen. */
function ensureCpmViewer(): CpmViewer | null {
  if (cpmViewer) return cpmViewer

  const canvas = document.getElementById('cpm-preview-canvas') as HTMLCanvasElement | null
  if (!canvas) return null

  try {
    cpmViewer = new CpmViewer(canvas, () => {
      const view = document.getElementById('view-settings')
      const tab = document.getElementById('tab-models')
      return view?.classList.contains('active') === true && tab?.classList.contains('active') === true
    })
  } catch (err) {
    logger.error('Error starting the CPM preview:', err)
    setCpmPreviewStatus('Não foi possível iniciar a prévia 3D neste computador.', false, true)
    return null
  }

  return cpmViewer
}

async function loadCpmModels(resetPreview = false) {
  const container = document.getElementById('models-list')
  if (!container) return

  container.innerHTML = '<div class="mods-loading"><i class="fa-solid fa-spinner fa-spin"></i><span>Carregando...</span></div>'

  try {
    cpmState = await cpm.list()
    renderCpmModels()

    const previewGone =
      cpmPreviewName !== undefined &&
      cpmPreviewName !== null &&
      !cpmState.models.some((model) => model.name === cpmPreviewName)

    if (resetPreview || previewGone) await showCpmPreview(cpmState.selected, true)
    else updateCpmPreviewHighlight()
  } catch (err) {
    logger.error('Error loading CPM models:', err)
    container.innerHTML = '<p class="mods-error">Erro ao carregar os modelos.</p>'
  }
}

function renderCpmModels() {
  const container = document.getElementById('models-list')
  if (!container || !cpmState) return

  const { models, selected, savedInLauncher } = cpmState
  container.innerHTML = ''

  const countEl = document.getElementById('models-count')
  if (countEl) {
    const total = `${models.length} ${models.length === 1 ? 'modelo' : 'modelos'}`
    if (!selected) countEl.innerText = `${total} · usando a skin padrão`
    else if (savedInLauncher) countEl.innerText = `${total} · em uso: ${selected} · reaplicado ao iniciar`
    else countEl.innerText = `${total} · em uso: ${selected} · definido no jogo`
  }

  container.appendChild(buildCpmModelItem(null, 'Skin padrão', 'Nenhum modelo CPM aplicado', selected === null))

  for (const model of models) {
    const label = model.name.replace(/\.cpmmodel$/i, '')
    container.appendChild(buildCpmModelItem(model.name, label, `${formatBytes(model.size)} · arquivo .cpmmodel`, model.name === selected))
  }

  if (selected && !models.some((model) => model.name === selected)) {
    const warning = document.createElement('p')
    warning.className = 'mods-empty'
    warning.innerText = `O modelo "${selected}" está selecionado no CPM, mas o arquivo não está mais na pasta player_models.`
    container.appendChild(warning)
  }

  updateCpmPreviewHighlight()
}

function buildCpmModelItem(name: string | null, title: string, subtitle: string, active: boolean): HTMLElement {
  const item = document.createElement('div')
  item.className = `mod-item cpm-model${active ? ' active' : ''}`
  item.dataset.model = name ?? ''

  item.innerHTML = `
    <div class="mod-info">
      <div class="mod-icon">
        <i class="fa-solid ${name === null ? 'fa-user' : 'fa-user-astronaut'}"></i>
      </div>
      <div class="mod-details">
        <span class="mod-name"></span>
        <span class="mod-filename"></span>
      </div>
    </div>
    <div class="pack-item-actions"></div>
  `

  const nameEl = item.querySelector('.mod-name') as HTMLElement
  const filenameEl = item.querySelector('.mod-filename') as HTMLElement
  nameEl.textContent = title
  filenameEl.textContent = subtitle

  const actions = item.querySelector('.pack-item-actions') as HTMLElement

  item.addEventListener('click', () => showCpmPreview(name))

  if (active) {
    const badge = document.createElement('span')
    badge.className = 'java-detected-badge'
    badge.innerText = 'Em uso'
    actions.appendChild(badge)
    return item
  }

  const applyBtn = document.createElement('button')
  applyBtn.className = 'btn btn-ghost btn-sm'
  applyBtn.innerText = 'Aplicar'
  applyBtn.addEventListener('click', (e) => {
    e.stopPropagation()
    applyCpmModel(name)
  })
  actions.appendChild(applyBtn)

  return item
}

/** Shows `name` in the preview, or the vanilla skin placeholder when it is `null`. */
async function showCpmPreview(name: string | null, force = false) {
  if (!force && cpmPreviewName === name) return

  cpmPreviewName = name
  const token = ++cpmPreviewToken

  updateCpmPreviewHighlight()
  updateCpmPreviewActions()

  const nameEl = document.getElementById('cpm-preview-name')
  const descEl = document.getElementById('cpm-preview-desc')
  const iconEl = document.getElementById('cpm-preview-icon') as HTMLImageElement | null
  const hintEl = document.getElementById('cpm-preview-hint')

  if (name === null) {
    cpmViewer?.clear()
    if (nameEl) nameEl.textContent = 'Skin padrão'
    if (descEl) descEl.textContent = 'Nenhum modelo CPM aplicado'
    if (iconEl) {
      iconEl.removeAttribute('src')
      iconEl.style.visibility = 'hidden'
    }
    hintEl?.classList.add('hidden')
    setCpmPreviewStatus('Selecione um modelo para ver a prévia 3D.')
    return
  }

  if (nameEl) nameEl.textContent = name.replace(/\.cpmmodel$/i, '')
  if (descEl) descEl.textContent = 'Lendo o modelo...'
  if (iconEl) {
    iconEl.removeAttribute('src')
    iconEl.style.visibility = 'hidden'
  }
  hintEl?.classList.add('hidden')
  setCpmPreviewStatus('Carregando modelo...', true)

  try {
    const res = await cpm.preview(name)
    if (token !== cpmPreviewToken) return

    if (!res.ok) {
      cpmViewer?.clear()
      if (descEl) descEl.textContent = res.error
      setCpmPreviewStatus('Não foi possível abrir este modelo.', false, true)
      return
    }

    const model = res.model
    if (nameEl) nameEl.textContent = model.name || name.replace(/\.cpmmodel$/i, '')
    if (descEl) descEl.textContent = model.description || `${model.cubes.length} ${model.cubes.length === 1 ? 'cubo' : 'cubos'}`
    if (iconEl && model.icon) {
      iconEl.src = model.icon
      iconEl.style.visibility = 'visible'
    }

    const viewer = ensureCpmViewer()
    if (!viewer) return

    await viewer.setModel(model)
    if (token !== cpmPreviewToken) return

    hintEl?.classList.remove('hidden')
    setCpmPreviewStatus(null)
  } catch (err) {
    if (token !== cpmPreviewToken) return
    logger.error('Error loading the CPM preview:', err)
    cpmViewer?.clear()
    if (descEl) descEl.textContent = 'Falha ao ler o arquivo do modelo.'
    setCpmPreviewStatus('Não foi possível abrir este modelo.', false, true)
  }
}

function setCpmPreviewStatus(text: string | null, spinning = false, error = false) {
  const el = document.getElementById('cpm-preview-status')
  if (!el) return

  if (!text) {
    el.classList.remove('visible', 'error')
    return
  }

  el.classList.add('visible')
  el.classList.toggle('error', error)

  const icon = spinning
    ? '<i class="fa-solid fa-spinner fa-spin"></i>'
    : error
      ? '<i class="fa-solid fa-triangle-exclamation"></i>'
      : ''
  el.innerHTML = `${icon}<span></span>`
  el.querySelector('span')!.textContent = text
}

function updateCpmPreviewHighlight() {
  const container = document.getElementById('models-list')
  if (!container) return

  container.querySelectorAll<HTMLElement>('.cpm-model').forEach((item) => {
    const name = item.dataset.model || null
    item.classList.toggle('previewing', cpmPreviewName !== undefined && name === cpmPreviewName)
  })
}

function updateCpmPreviewActions() {
  const applyBtn = document.getElementById('btn-apply-model') as HTMLButtonElement | null
  if (!applyBtn) return

  const selected = cpmState?.selected ?? null
  const previewing = cpmPreviewName !== undefined
  applyBtn.disabled = !previewing || cpmPreviewName === selected
  applyBtn.innerText = previewing && cpmPreviewName === selected ? 'Em uso' : 'Aplicar'
}

async function applyCpmModel(name: string | null) {
  const ok = await cpm.setModel(name)

  if (!ok) {
    await Dialog.show('Não foi possível aplicar este modelo.', [{ text: 'OK', type: 'ok' }])
    return
  }

  await loadCpmModels(false)
  if (cpmPreviewName !== name) await showCpmPreview(name, true)
  updateCpmPreviewActions()
}

function initUpdateCheck() {
  const checkBtn = document.getElementById('btn-check-update') as HTMLButtonElement
  const statusEl = document.getElementById('update-status')!
  if (!checkBtn) return

  const setStatus = (text: string) => (statusEl.innerText = text)
  const setBusy = (busy: boolean) => {
    checkBtn.disabled = busy
    const icon = checkBtn.querySelector('i')!
    icon.className = busy ? 'fa-fw fa-solid fa-spinner fa-spin' : 'fa-fw fa-solid fa-cloud-arrow-down'
  }

  update.status((status) => {
    if (!status) return
    switch (status.state) {
      case 'checking':
        setStatus('Verificando...')
        break
      case 'available':
        checkBtn.querySelector('span')!.innerText = 'Baixar atualização'
        setStatus(`Versão ${status.version} disponível!`)
        break
      case 'up-to-date':
        checkBtn.querySelector('span')!.innerText = 'Verificar atualização'
        setStatus('Você está na versão mais recente.')
        setBusy(false)
        break
      case 'downloaded':
        checkBtn.querySelector('span')!.innerText = 'Reiniciar agora'
        setStatus(`Versão ${status.version} pronta para instalar.`)
        setBusy(false)
        break
      case 'error':
        checkBtn.querySelector('span')!.innerText = 'Verificar atualização'
        setStatus('Falha ao verificar atualização.')
        setBusy(false)
        break
    }
  })

  update.progress((progress: UpdateProgress) => {
    setBusy(true)
    setStatus(`Baixando... ${progress.percent.toFixed(0)}% · faltam ${formatRemaining(progress.transferred, progress.total)} · ${formatSpeed(progress.bytesPerSecond)}`)
  })

  checkBtn.addEventListener('click', async () => {
    const label = checkBtn.querySelector('span')!.innerText

    if (label === 'Reiniciar agora') {
      await update.install()
      return
    }

    if (label === 'Baixar atualização') {
      setBusy(true)
      setStatus('Preparando download...')
      const res = await update.download()
      if (!res.ok) {
        setBusy(false)
        checkBtn.querySelector('span')!.innerText = 'Verificar atualização'
        setStatus('Não foi possível baixar a atualização.')
      }
      return
    }

    setBusy(true)
    const res = await update.check()
    if (!res.ok) {
      setBusy(false)
      setStatus(res.dev ? 'Indisponível no modo de desenvolvimento.' : 'Falha ao verificar atualização.')
    }
  })
}

function initLogsTab() {
  const openBtn = document.getElementById('btn-open-logs')
  const refreshBtn = document.getElementById('btn-refresh-logs')

  openBtn?.addEventListener('click', async () => {
    await logs.openFolder()
  })

  refreshBtn?.addEventListener('click', () => {
    loadLogFiles()
  })

  loadLogFiles()
}

async function loadLogFiles() {
  const container = document.getElementById('logs-files')!
  const viewerContent = document.getElementById('log-viewer-content')!
  const viewerTitle = document.getElementById('log-viewer-title')!

  try {
    const files = await logs.list()
    container.innerHTML = ''

    if (files.length === 0) {
      container.innerHTML = '<p class="mods-empty">Nenhum arquivo de log encontrado.</p>'
      return
    }

    for (const file of files) {
      const item = document.createElement('button')
      item.className = 'log-file-item'
      const sizeLabel = file.size >= 1024 * 1024 ? `${(file.size / 1024 / 1024).toFixed(1)} MB` : `${Math.max(1, Math.round(file.size / 1024))} KB`
      item.innerHTML = `
        <i class="fa-fw fa-solid fa-file-lines"></i>
        <span class="log-file-name">${file.name}</span>
        <span class="log-file-size">${sizeLabel}</span>
      `
      item.addEventListener('click', async () => {
        // Marca o log aberto na lista, para dar para ver qual arquivo está no visor.
        container.querySelectorAll('.log-file-item.active').forEach((el) => el.classList.remove('active'))
        item.classList.add('active')
        viewerTitle.innerText = file.name
        viewerContent.innerText = 'Carregando...'
        const content = await logs.read(file.path)
        viewerContent.innerText = content || '(log vazio)'
      })
      container.appendChild(item)
    }
  } catch (err) {
    logger.error('Error loading logs:', err)
    container.innerHTML = '<p class="mods-error">Erro ao carregar logs.</p>'
  }
}

