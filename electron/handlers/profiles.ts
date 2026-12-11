import { ipcMain } from 'electron'
import { toPublicProfile } from '../const'

export function registerProfilesHandlers() {
  ipcMain.handle('profiles:get', async () => {
    // Versão pública, sem endereço: ip/port ficam só no processo principal.
    return [toPublicProfile()]
  })
}
