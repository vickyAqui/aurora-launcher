import { app, BrowserWindow, Menu, nativeTheme, net, protocol, shell } from 'electron'
import path from 'node:path'
import { pathToFileURL } from 'node:url'
import { registerAuthHandlers } from './handlers/auth'
import { registerLauncherHandlers } from './handlers/launcher'
import { registerSettingsHandlers } from './handlers/settings'
import { registerServerHandlers } from './handlers/server'
import { registerNewsHandlers } from './handlers/news'
import { registerMaintenanceHandlers } from './handlers/maintenance'
import { registerBootstrapHandlers } from './handlers/bootstraps'
import logger from 'electron-log/main'
import { registerProfilesHandlers } from './handlers/profiles'
import { registerSkinHandlers } from './handlers/skin'
import { registerJavaHandlers } from './handlers/java'
import { registerGpuHandlers } from './handlers/gpu'
import { registerScreenshotsHandlers } from './handlers/screenshots'
import { registerStatsHandlers, runPlaytimeWatcherIfRequested } from './handlers/stats'
import { registerPacksHandlers } from './handlers/packs'
import { registerModsHandlers } from './handlers/mods'
import { registerCpmHandlers } from './handlers/cpm'
import { registerPerformanceHandlers } from './handlers/performance'
import { registerUpdateHandlers } from './handlers/update'
import { registerLogsHandlers } from './handlers/logs'

const APP_TITLE = 'Aurora Studios'
const BG_COLOR = '#06041c'

let mainWindow: BrowserWindow | null = null

protocol.registerSchemesAsPrivileged([
  { scheme: 'screenshot', privileges: { secure: true, standard: true, stream: true, supportFetchAPI: true } }
])

if (process.env.VITE_DEV_SERVER_URL) {
  app.setName(APP_TITLE)
}

function createWindow() {
  nativeTheme.themeSource = 'dark'

  mainWindow = new BrowserWindow({
    width: 1280,
    height: 720,
    minWidth: 1000,
    minHeight: 700,
    title: APP_TITLE,
    autoHideMenuBar: true,
    backgroundColor: BG_COLOR,
    show: false,
    icon: path.join(__dirname, '../build/icon.png'),
    webPreferences: {
      preload: path.join(__dirname, 'preload.js'),
      nodeIntegration: false,
      contextIsolation: true,
      devTools: !app.isPackaged
    }
  })

  mainWindow.webContents.setWindowOpenHandler(({ url }) => {
    if (url.startsWith('https:') || url.startsWith('http:')) {
      shell.openExternal(url)
    }
    return { action: 'deny' }
  })

  // mainWindow.removeMenu()

  mainWindow.once('ready-to-show', () => {
    mainWindow?.show()
  })

  if (process.env.VITE_DEV_SERVER_URL) {
    mainWindow.loadURL(process.env.VITE_DEV_SERVER_URL)
  } else {
    mainWindow.loadFile(path.join(__dirname, '../dist/index.html'))
  }
}

function configureAppMenu() {
  app.setAboutPanelOptions({
    applicationName: APP_TITLE,
    applicationVersion: app.getVersion(),
    version: 'Build 2026.1',
    copyright: 'Copyright © 2026 Aurora Studios',
    credits: 'Aurora Studios · Powered by EML Lib',
    iconPath: path.join(__dirname, '../build/icon.png')
  })

  const template: any[] = [
    ...(process.platform === 'darwin'
      ? [
          {
            label: app.name,
            submenu: [
              { role: 'about' },
              { type: 'separator' },
              { role: 'services' },
              { type: 'separator' },
              { role: 'hide' },
              { role: 'hideOthers' },
              { role: 'unhide' },
              { type: 'separator' },
              { role: 'quit' }
            ]
          }
        ]
      : []),

    {
      label: 'File',
      submenu: [{ role: 'close' }]
    },

    {
      label: 'Edit',
      submenu: [{ role: 'undo' }, { role: 'redo' }, { type: 'separator' }, { role: 'cut' }, { role: 'copy' }, { role: 'paste' }, { role: 'selectAll' }]
    },

    {
      label: 'View',
      submenu: [{ role: 'reload' }, { role: 'forceReload' }, { role: 'toggleDevTools' }, { type: 'separator' }, { role: 'togglefullscreen' }]
    }
  ]

  const menu = Menu.buildFromTemplate(template)
  Menu.setApplicationMenu(menu)
}

// Processo-vigia do tempo de jogo: nasceu só para esperar o Minecraft fechar e gravar
// o tempo (o launcher principal pode já ter fechado pelo "fechar ao jogar"). Sem janela.
if (runPlaytimeWatcherIfRequested()) {
  // `runPlaytimeWatcherIfRequested` já está vigiando; o resto do app não sobe neste processo.
} else {
app.whenReady().then(() => {
  logger.initialize()
  configureAppMenu()

  protocol.handle('screenshot', (request) => {
    try {
      const url = new URL(request.url)
      const filePath = decodeURIComponent(url.pathname.replace(/^\//, ''))
      return net.fetch(pathToFileURL(filePath).toString())
    } catch (err) {
      logger.error('Error serving screenshot:', err)
      return new Response(null, { status: 404 })
    }
  })

  createWindow()

  if (mainWindow) {
    registerAuthHandlers(mainWindow)
    registerProfilesHandlers()
    registerServerHandlers()
    registerSkinHandlers()
    registerNewsHandlers()
    registerMaintenanceHandlers()
    registerBootstrapHandlers(mainWindow)
    registerLauncherHandlers(mainWindow)
    registerSettingsHandlers()
    registerJavaHandlers()
    registerGpuHandlers()
    registerScreenshotsHandlers()
    registerStatsHandlers()
    registerPacksHandlers()
    registerModsHandlers()
    registerCpmHandlers()
    registerPerformanceHandlers()
    registerUpdateHandlers(mainWindow)
    registerLogsHandlers()
  }
})

app.on('window-all-closed', () => {
  app.quit()
})
}

