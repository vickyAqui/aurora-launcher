import { ipcMain } from 'electron'
import logger from 'electron-log/main'
import { refreshGpuAdapters } from '../gpu'

export function registerGpuHandlers() {
  ipcMain.handle('gpu:detect', async () => {
    try {
      return await refreshGpuAdapters()
    } catch (err) {
      logger.error('Error detecting GPUs:', err)
      return []
    }
  })
}
