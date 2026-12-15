import { describe, expect, it } from 'vitest'
import * as net from 'node:net'
import {
  buildHandshakePacket,
  buildPingPacket,
  decodeStatusPayload,
  buildStatusRequestPacket,
  decodeVarInt,
  encodeVarInt,
  extractMotdText,
  framePacket,
  median,
  parsePacketBuffer,
  parseStatusJson,
  probeServerStatus
} from '../electron/serverPing'

describe('encodeVarInt/decodeVarInt', () => {
  it('faz round-trip dos valores usados no protocolo SLP', () => {
    for (const value of [0, 1, 127, 128, 255, 300, 763, 774, 25565, 2_097_151]) {
      const encoded = encodeVarInt(value)
      expect(decodeVarInt(encoded, 0)).toEqual({ value, bytes: encoded.length })
    }
  })

  it('devolve null com buffer incompleto em vez de valor errado', () => {
    expect(decodeVarInt(Buffer.from([0x80]), 0)).toBeNull()
    expect(decodeVarInt(Buffer.alloc(0), 0)).toBeNull()
  })
})

describe('pacotes do probe', () => {
  it('framePacket/parsePacketBuffer fazem round-trip', () => {
    const wire = framePacket(0, Buffer.from('ola', 'utf8'))
    const parsed = parsePacketBuffer(wire)
    expect(parsed?.packetId).toBe(0)
    expect(parsed?.payload.toString('utf8')).toBe('ola')
    expect(parsed?.consumed).toBe(wire.length)
  })

  it('devolve null enquanto o pacote não chegou inteiro', () => {
    const wire = buildPingPacket(42n)
    expect(parsePacketBuffer(wire.subarray(0, wire.length - 1))).toBeNull()
    expect(parsePacketBuffer(Buffer.alloc(0))).toBeNull()
  })

  it('handshake parseia de volta com id 0 e o host dentro do payload', () => {
    const wire = buildHandshakePacket('exemplo.invalid', 25565, 763)
    const parsed = parsePacketBuffer(wire)
    expect(parsed?.packetId).toBe(0)
    expect(parsed?.payload.includes(Buffer.from('exemplo.invalid', 'utf8'))).toBe(true)
  })

  it('status request e ping têm o formato esperado', () => {
    expect(parsePacketBuffer(buildStatusRequestPacket())?.packetId).toBe(0)
    const ping = parsePacketBuffer(buildPingPacket(123456789n))
    expect(ping?.packetId).toBe(1)
    expect(ping?.payload.readBigInt64BE(0)).toBe(123456789n)
  })

  it('dois pacotes colados são lidos um por vez pelo consumed', () => {
    const first = buildStatusRequestPacket()
    const second = buildPingPacket(7n)
    const joined = Buffer.concat([first, second])
    const firstParsed = parsePacketBuffer(joined)
    expect(firstParsed?.consumed).toBe(first.length)
    const secondParsed = parsePacketBuffer(joined.subarray(firstParsed!.consumed))
    expect(secondParsed?.packetId).toBe(1)
    expect(secondParsed?.payload.readBigInt64BE(0)).toBe(7n)
  })
})

describe('median', () => {
  it('usa o valor do meio (ímpar) e a média dos dois do meio (par)', () => {
    expect(median([30, 10, 20])).toBe(20)
    expect(median([40, 10, 30, 20])).toBe(25)
    expect(median([42])).toBe(42)
  })

  it('descarta o pico isolado que uma amostra única mostraria', () => {
    // Três ecos em que um estourou (idioma do servidor ocupado): a mediana
    // fica no eco típico, não no pico.
    expect(median([45, 8735, 60])).toBe(60)
  })
})

describe('parseStatusJson/extractMotdText', () => {
  it('extrai versão, jogadores e TODOS os trechos extra[] do MOTD', () => {
    const json = JSON.stringify({
      version: { name: 'forge arclight/Trials 1.20.1', protocol: 763 },
      players: { max: 20, online: 2, sample: [{ name: 'AMSMP27' }] },
      description: {
        extra: [
          { text: 'Hello ', color: 'white' },
          { text: 'World', extra: [{ text: '!' }] }
        ]
      }
    })
    expect(parseStatusJson(json)).toEqual({
      version: 'forge arclight/Trials 1.20.1',
      motd: 'Hello World!',
      players: { online: 2, max: 20 }
    })
  })

  it('aceita description string e {text}, e devolve vazio no resto', () => {
    expect(extractMotdText('fixo')).toBe('fixo')
    expect(extractMotdText({ text: 'simples' })).toBe('simples')
    expect(extractMotdText(null)).toBe('')
    expect(extractMotdText(42)).toBe('')
    expect(extractMotdText({})).toBe('')
  })

  it('decodeStatusPayload remove o VarInt de comprimento antes do JSON', () => {
    // Formato real do pacote de status: [len][json]. Sem tirar o prefixo,
    // o JSON.parse quebra nos bytes do comprimento — foi assim que um probe
    // ao vivo pegou esse bug antes de ele ir pra produção.
    const json = '{"version":{"name":"x"}}'
    const jsonBytes = Buffer.from(json, 'utf8')
    const payload = Buffer.concat([encodeVarInt(jsonBytes.length), jsonBytes])
    const packet = parsePacketBuffer(framePacket(0, payload))
    expect(packet).not.toBeNull()
    expect(decodeStatusPayload(packet!.payload)).toBe(json)
  })

  it('lança em JSON inválido (a sonda cai para as reservas)', () => {
    expect(() => parseStatusJson('não é json')).toThrow()
  })
})

describe('probeServerStatus contra um servidor SLP falso', () => {
  it('coleta status + eco em conexões separadas (o servidor fecha após o eco)', { timeout: 15000 }, async () => {
    // Servidor mínimo que imita o comportamento real conferido na host:
    // responde o status, ecoa UM ping e fecha a conexão em seguida.
    const statusJson = JSON.stringify({
      version: { name: 'fake/1.0', protocol: 763 },
      players: { max: 20, online: 3 },
      description: { extra: [{ text: 'MOTD ' }, { text: 'falso' }] }
    })
    const statusPayload = Buffer.concat([
      encodeVarInt(Buffer.byteLength(statusJson)),
      Buffer.from(statusJson, 'utf8')
    ])
    const sockets = new Set<net.Socket>()
    let connections = 0
    const server = net.createServer((socket) => {
      connections++
      sockets.add(socket)
      socket.once('close', () => sockets.delete(socket))
      let buffer = Buffer.alloc(0)
      let sawStatusRequest = false
      socket.on('data', (chunk: Buffer) => {
        buffer = Buffer.concat([buffer, chunk])
        let packet = parsePacketBuffer(buffer)
        while (packet) {
          buffer = buffer.subarray(packet.consumed)
          if (packet.packetId === 0 && !sawStatusRequest) {
            // O primeiro id 0 é o handshake; o segundo é o pedido de status.
            sawStatusRequest = true
          } else if (packet.packetId === 0) {
            socket.write(framePacket(0, statusPayload))
          } else if (packet.packetId === 1) {
            socket.end(framePacket(1, packet.payload))
            return
          }
          packet = parsePacketBuffer(buffer)
        }
      })
    })
    await new Promise<void>((resolve) => server.listen(0, '127.0.0.1', resolve))
    try {
      const address = server.address()
      if (!address || typeof address === 'string') throw new Error('sem porta efêmera')
      const result = await probeServerStatus('127.0.0.1', address.port, {
        inactivityTimeoutMs: 2000,
        deadlineMs: 8000
      })
      expect(result.version).toBe('fake/1.0')
      expect(result.players).toEqual({ online: 3, max: 20 })
      expect(result.motd).toBe('MOTD falso')
      // Eco local: tem que ser rápido — é a medida de rede, não o tempo de status.
      expect(result.ping).toBeGreaterThanOrEqual(0)
      expect(result.ping).toBeLessThan(2000)
      // Uma conexão por eco: 3 amostras = 3 conexões.
      expect(connections).toBe(3)
    } finally {
      for (const socket of sockets) socket.destroy()
      await new Promise<void>((resolve) => server.close(() => resolve()))
    }
  })
})
