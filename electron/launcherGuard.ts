import { createHmac } from 'crypto'

/**
 * Handshake "Aurora Core" (launcher <-> mod servidor).
 * O launcher assina (uuid + ts) com um segredo compartilhado; o mod no servidor
 * valida antes de deixar o jogador ficar. Sem esse token (outro launcher / join
 * direto), o servidor derruba a conexão.
 *
 * IMPORTANTE: manter em sincronia com LauncherGuardServer.SHARED_SECRET e o
 * formato de payload em computeToken().
 */
const SHARED_SECRET = 'AuroraCore-v1-9fK2mP7qR4sT8wX1zB6nH3jL5cV0yD'

export function buildLauncherGuardArgs(playerUuid: string): string[] {
  const ts = Math.floor(Date.now() / 1000) // segundos (igual ao servidor)
  const uuid = (playerUuid || 'unknown').toLowerCase()
  const payload = `${uuid}|${ts}|v1`
  const token = createHmac('sha256', SHARED_SECRET).update(payload).digest('hex')
  return [
    `-Daurora.launcher.token=${token}`,
    `-Daurora.launcher.ts=${ts}`,
    `-Daurora.launcher.uuid=${uuid}`
  ]
}
