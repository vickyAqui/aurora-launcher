import * as net from 'node:net'

/**
 * Sonda de status/ping do servidor (protocolo SLP do Minecraft).
 *
 * Por que não usar o `ping` do eml-lib direto: ele mede UMA amostra, do
 * `connect` até o primeiro byte da resposta de status. No nosso servidor
 * (Arclight), montar a resposta de status passa pela thread principal —
 * que vive lotada — então essa medida mistura "rede" com "servidor
 * ocupado" e já foi vista oscilando entre ~200 ms e ~8,7 s com 2 jogadores
 * online, enquanto o eco do pacote Ping (que o servidor responde na thread
 * de rede, igual ao keepalive que o cliente usa pro ping no TAB) ficava
 * numa fração disso.
 *
 * Aqui o `ping` devolvido é a mediana de 3 ecos do pacote Ping na mesma
 * conexão, logo depois do status. Jogadores/versão/MOTD vêm do JSON de
 * status como antes. Se o eco falhar, o ping cai para o tempo total até a
 * resposta de status (comportamento antigo), para nunca ficar sem medida.
 */

export interface ServerStatusResult {
  ping: number
  version: string
  motd: string
  players: { online: number; max: number }
}

export interface ProbeOptions {
  /** Ms sem receber nada antes de desistir da etapa atual. */
  inactivityTimeoutMs?: number
  /** Ms totais da sonda; depois disso, sem status = falha, com status = resolve com o ping de reserva. */
  deadlineMs?: number
  /** Quantos ecos de ping amostrar (a mediana deles é o ping devolvido). */
  pingSamples?: number
  /** Versão de protocolo do handshake de status (763 = 1.20.1). Para status, o servidor responde qualquer uma. */
  protocolVersion?: number
}

const DEFAULT_INACTIVITY_MS = 8000
const DEFAULT_DEADLINE_MS = 12000
const DEFAULT_PING_SAMPLES = 3
const PROTOCOL_1_20_1 = 763

export function encodeVarInt(value: number): Buffer {
  const bytes: number[] = []
  let remaining = value
  do {
    let byte = remaining & 0x7f
    remaining >>>= 7
    if (remaining !== 0) byte |= 0x80
    bytes.push(byte)
  } while (remaining !== 0)
  return Buffer.from(bytes)
}

/** Decodifica um VarInt; devolve null se o buffer ainda não tem todos os bytes. */
export function decodeVarInt(buffer: Buffer, offset: number): { value: number; bytes: number } | null {
  let value = 0
  let shift = 0
  for (let i = offset; i < buffer.length && i < offset + 5; i++) {
    const byte = buffer[i]
    value |= (byte & 0x7f) << shift
    shift += 7
    if ((byte & 0x80) === 0) return { value, bytes: i - offset + 1 }
  }
  return null
}

export function framePacket(packetId: number, payload: Buffer): Buffer {
  const body = Buffer.concat([encodeVarInt(packetId), payload])
  return Buffer.concat([encodeVarInt(body.length), body])
}

export function buildHandshakePacket(host: string, port: number, protocolVersion: number): Buffer {
  const hostBytes = Buffer.from(host, 'utf8')
  const portBytes = Buffer.alloc(2)
  portBytes.writeUInt16BE(port)
  const payload = Buffer.concat([
    encodeVarInt(protocolVersion),
    encodeVarInt(hostBytes.length),
    hostBytes,
    portBytes,
    encodeVarInt(1) // próximo estado: status
  ])
  return framePacket(0, payload)
}

export function buildStatusRequestPacket(): Buffer {
  return framePacket(0, Buffer.alloc(0))
}

export function buildPingPacket(payload: bigint): Buffer {
  const bytes = Buffer.alloc(8)
  bytes.writeBigInt64BE(payload)
  return framePacket(1, bytes)
}

/**
 * Tenta ler UM pacote completo do começo do buffer.
 * Devolve null enquanto faltar byte (comprimento ou corpo incompletos).
 */
export function parsePacketBuffer(
  buffer: Buffer
): { packetId: number; payload: Buffer; consumed: number } | null {
  const length = decodeVarInt(buffer, 0)
  if (!length) return null
  const total = length.bytes + length.value
  if (buffer.length < total) return null
  const id = decodeVarInt(buffer, length.bytes)
  if (!id) return null
  return {
    packetId: id.value,
    payload: buffer.subarray(length.bytes + id.bytes, total),
    consumed: total
  }
}

export function median(values: number[]): number {
  if (values.length === 0) return Number.NaN
  const sorted = [...values].sort((a, b) => a - b)
  const mid = Math.floor(sorted.length / 2)
  return sorted.length % 2 === 1 ? sorted[mid] : (sorted[mid - 1] + sorted[mid]) / 2
}

/** Texto puro de um campo `description` do status (string, {text}, {extra:[...]} aninhado). */
export function extractMotdText(description: unknown): string {
  if (typeof description === 'string') return description
  if (!description || typeof description !== 'object') return ''
  const obj = description as { text?: unknown; extra?: unknown }
  let out = typeof obj.text === 'string' ? obj.text : ''
  if (Array.isArray(obj.extra)) {
    for (const part of obj.extra) out += extractMotdText(part)
  }
  return out
}

/**
 * Payload do pacote de status = VarInt com o tamanho + o JSON em UTF-8.
 * Devolve só o texto do JSON (sem o prefixo de comprimento).
 */
export function decodeStatusPayload(payload: Buffer): string {
  const length = decodeVarInt(payload, 0)
  if (!length) throw new Error('Payload de status sem comprimento')
  const start = length.bytes
  const jsonBytes = payload.subarray(start, start + length.value)
  return jsonBytes.toString('utf8')
}

export function parseStatusJson(jsonText: string): Omit<ServerStatusResult, 'ping'> {
  const json = JSON.parse(jsonText) as {
    version?: { name?: unknown }
    players?: { online?: unknown; max?: unknown }
    description?: unknown
  }
  const online = typeof json.players?.online === 'number' ? json.players.online : 0
  const max = typeof json.players?.max === 'number' ? json.players.max : 0
  return {
    version: typeof json.version?.name === 'string' ? json.version.name : '',
    motd: extractMotdText(json.description),
    players: { online, max }
  }
}

interface ProbeOnceResult {
  status: Omit<ServerStatusResult, 'ping'>
  /** Connect até a resposta de status (a medida antiga do eml-lib). */
  statusPing: number
  /** Ida e volta do pacote Ping, ou null se o servidor fechou antes do eco. */
  echoRtt: number | null
}

/**
 * Uma conexão: handshake + status + UM eco de ping.
 *
 * Um eco por conexão porque o servidor fecha a conexão logo depois de
 * responder o Ping no estado de status — conferido ao vivo contra a host:
 * chegou 1 eco e o socket fechou em seguida. Quem manda um segundo Ping na
 * mesma conexão nunca recebe resposta.
 */
function probeOnce(
  ip: string,
  port: number,
  protocolVersion: number,
  timeoutMs: number
): Promise<ProbeOnceResult> {
  return new Promise((resolve, reject) => {
    const startedAt = Date.now()
    const socket = net.createConnection(port, ip)
    socket.setNoDelay(true)

    let buffer = Buffer.alloc(0)
    let status: Omit<ServerStatusResult, 'ping'> | null = null
    let statusPing = Number.NaN
    let pingSentAt = 0
    let settled = false

    const cleanup = () => {
      clearTimeout(attemptTimer)
      socket.destroy()
    }

    const done = (echoRtt: number | null) => {
      if (settled) return
      settled = true
      const result: ProbeOnceResult = { status: status!, statusPing, echoRtt }
      cleanup()
      resolve(result)
    }

    const fail = (err: Error) => {
      if (settled) return
      settled = true
      cleanup()
      reject(err)
    }

    // Com o status em mãos, estourar o prazo vira "sem eco desta vez"
    // (o chamador tenta outra conexão); sem status, é falha da tentativa.
    const attemptTimer = setTimeout(() => {
      if (status) done(null)
      else fail(new Error(`Sonda de status estourou o prazo de ${timeoutMs} ms`))
    }, timeoutMs)

    socket.setTimeout(timeoutMs, () => {
      if (status) done(null)
      else fail(new Error(`Servidor sem resposta por ${timeoutMs} ms`))
    })

    socket.once('error', (err) => {
      if (status) done(null)
      else fail(err instanceof Error ? err : new Error(String(err)))
    })
    socket.once('close', () => {
      if (status) done(null)
    })

    socket.on('connect', () => {
      socket.write(buildHandshakePacket(ip, port, protocolVersion))
      socket.write(buildStatusRequestPacket())
    })

    socket.on('data', (chunk: Buffer) => {
      buffer = Buffer.concat([buffer, chunk])
      let packet = parsePacketBuffer(buffer)
      while (packet) {
        buffer = buffer.subarray(packet.consumed)
        if (!status) {
          if (packet.packetId === 0) {
            try {
              status = parseStatusJson(decodeStatusPayload(packet.payload))
            } catch (err) {
              fail(err instanceof Error ? err : new Error(String(err)))
              return
            }
            statusPing = Date.now() - startedAt
            const payload = BigInt(Date.now()) ^ BigInt(Math.floor(Math.random() * 1_000_000_007))
            pingSentAt = Date.now()
            socket.write(buildPingPacket(payload))
          }
        } else if (packet.packetId === 1) {
          done(Date.now() - pingSentAt)
          return
        }
        packet = parsePacketBuffer(buffer)
      }
    })
  })
}

/**
 * Sonda completa: até `pingSamples` conexões sequenciais (1 eco cada),
 * dentro de um prazo total. O ping devolvido é a mediana dos ecos; sem
 * nenhum eco, cai para o tempo até o status da última tentativa boa.
 */
export async function probeServerStatus(
  ip: string,
  port: number,
  options: ProbeOptions = {}
): Promise<ServerStatusResult> {
  const deadlineMs = options.deadlineMs ?? DEFAULT_DEADLINE_MS
  const pingSamples = Math.max(1, options.pingSamples ?? DEFAULT_PING_SAMPLES)
  const protocolVersion = options.protocolVersion ?? PROTOCOL_1_20_1
  const deadlineAt = Date.now() + deadlineMs

  const echoRtts: number[] = []
  let lastStatus: Omit<ServerStatusResult, 'ping'> | null = null
  let lastStatusPing = Number.NaN
  let lastError: Error | null = null

  for (let attempt = 0; attempt < pingSamples; attempt++) {
    const remaining = deadlineAt - Date.now()
    if (remaining <= 0) break
    const attemptTimeout = Math.min(remaining, options.inactivityTimeoutMs ?? DEFAULT_INACTIVITY_MS)
    try {
      const result = await probeOnce(ip, port, protocolVersion, attemptTimeout)
      lastStatus = result.status
      lastStatusPing = result.statusPing
      if (result.echoRtt != null) echoRtts.push(result.echoRtt)
    } catch (err) {
      lastError = err instanceof Error ? err : new Error(String(err))
      if (lastStatus) break
    }
    if (echoRtts.length >= pingSamples) break
  }

  if (!lastStatus) {
    throw lastError ?? new Error('Sonda de status não conseguiu falar com o servidor')
  }
  const ping = echoRtts.length > 0 ? median(echoRtts) : lastStatusPing
  return { ...lastStatus, ping }
}
