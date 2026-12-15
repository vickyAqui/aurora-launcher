import { ipcMain } from 'electron'
import { ServerStatus } from 'eml-lib'
import logger from 'electron-log/main'
import { DEFAULT_PROFILE } from '../const'
import { probeServerStatus } from '../serverPing'

export function registerServerHandlers() {
  // O endereço vem daqui, nunca da tela: qualquer argumento da chamada é ignorado,
  // para o endereço não precisar circular nem aparecer na interface.
  ipcMain.handle('server:status', async () => {
    const ip = DEFAULT_PROFILE.ip
    const port = DEFAULT_PROFILE.port

    // Sonda própria: o ping é a mediana dos ecos do pacote Ping logo após o
    // status (ver electron/serverPing.ts). O `ping` de uma amostra do eml-lib
    // até a resposta de status mistura a fila da thread principal do servidor
    // — que no Arclight responde o status — e já marcou 8,7 s com 2 jogadores
    // online, enquanto o eco de rede ficava em dezenas de ms.
    try {
      const status = await probeServerStatus(ip, port)
      if (status) return status
    } catch (err) {
      logger.error('Failed to probe server status:', err)
    }

    // Reservas: primeiro o caminho moderno do eml-lib (prazo mais folgado que
    // o padrão de 5 s, para um status lento não virar "offline"), depois o legado.
    try {
      const server = new ServerStatus(ip, port, 'modern', 774, 8)
      const status = await server.getStatus()
      if (status) return status
    } catch (err) {
      logger.error('Failed to get modern server status:', err)
    }

    try {
      const server = new ServerStatus(ip, port, '1.6', -1, 3)
      return await server.getStatus()
    } catch (err) {
      logger.error('Failed to get legacy server status:', err)
      return null
    }
  })
}
