import { describe, expect, it } from 'vitest'
import {
  crackUsernameError,
  escapeHtml,
  findSettingsTabs,
  formatDownloadEta,
  formatDownloadedSize,
  formatPlayDuration,
  livePlayTimeMs,
  formatRelativeDay,
  formatRunningTime,
  freeSlotsLabel,
  normalizeSearchText,
  pingQualityLabel,
  shouldShowWhatsNew,
  stripMinecraftFormatting,
  whatsNewForVersion,
  diskSpaceWarning,
  packSizeLabel
} from '../src/format'
import { summarizeModpackDownloads } from '../electron/mods'
import { DEFAULT_PROFILE, toPublicProfile } from '../electron/const'

describe('stripMinecraftFormatting (MOTD do servidor)', () => {
  it('remove códigos simples de cor e formatação', () => {
    expect(stripMinecraftFormatting('§aTerra dos Sonhos §l✦ §rOnline')).toBe('Terra dos Sonhos ✦ Online')
  })

  it('remove cor hexadecimal §x§1§2… sem deixar resíduos', () => {
    expect(stripMinecraftFormatting('§x§f§f§8§8§d§dAurora')).toBe('Aurora')
  })

  it('normaliza espaços e texto vazio', () => {
    expect(stripMinecraftFormatting('  Ola   mundo  ')).toBe('Ola mundo')
    expect(stripMinecraftFormatting('§a§l')).toBe('')
    expect(stripMinecraftFormatting('')).toBe('')
  })
})

describe('escapeHtml (novidades)', () => {
  it('escapa os caracteres que montam HTML', () => {
    expect(escapeHtml('<script>"x"</script>')).toBe('&lt;script&gt;&quot;x&quot;&lt;/script&gt;')
    expect(escapeHtml("a & b's")).toBe('a &amp; b&#39;s')
  })

  it('mantém texto comum intacto', () => {
    expect(escapeHtml('Bem-vindo à Terra dos Sonhos')).toBe('Bem-vindo à Terra dos Sonhos')
  })
})

describe('formatPlayDuration (sua jornada)', () => {
  it('formata zero, minutos e horas', () => {
    expect(formatPlayDuration(0)).toBe('0m')
    expect(formatPlayDuration(30_000)).toBe('0m')
    expect(formatPlayDuration(45 * 60_000)).toBe('45m')
    expect(formatPlayDuration(65 * 60_000)).toBe('1h 5m')
    expect(formatPlayDuration(12 * 3_600_000)).toBe('12h 0m')
  })

  it('trata valores inválidos como zero', () => {
    expect(formatPlayDuration(Number.NaN)).toBe('0m')
    expect(formatPlayDuration(-5)).toBe('0m')
  })
})

describe('livePlayTimeMs (tempo de jogo ao vivo)', () => {
  it('soma só o que passou depois da busca, sem contar em dobro', () => {
    // Buscou o total às 100s (sessão começou às 0s e o total já inclui esses 100s).
    expect(livePlayTimeMs(100_000, 100_000, 0, 130_000)).toBe(100_000)
    expect(livePlayTimeMs(100_000, 100_000, 40_000, 130_000)).toBe(130_000)
  })

  it('sem sessão aberta, devolve o total buscado', () => {
    expect(livePlayTimeMs(100_000, 100_000, 0, 999_000)).toBe(100_000)
    expect(livePlayTimeMs(100_000, 100_000, Number.NaN, 999_000)).toBe(100_000)
  })

  it('trata valores inválidos como zero e nunca volta para trás', () => {
    expect(livePlayTimeMs(Number.NaN, 0, 0, 0)).toBe(0)
    expect(livePlayTimeMs(-5, 0, 0, 0)).toBe(0)
    expect(livePlayTimeMs(50_000, 200_000, 100_000, 150_000)).toBe(50_000)
  })
})

describe('formatRunningTime (jogo rodando)', () => {
  it('formata segundos, minutos e horas', () => {
    expect(formatRunningTime(0)).toBe('0:00')
    expect(formatRunningTime(5_000)).toBe('0:05')
    expect(formatRunningTime(65_000)).toBe('1:05')
    expect(formatRunningTime(12 * 60_000 + 9_000)).toBe('12:09')
    expect(formatRunningTime(3600_000 + 2 * 60_000 + 3_000)).toBe('1:02:03')
  })

  it('trata valores inválidos como zero', () => {
    expect(formatRunningTime(-1)).toBe('0:00')
    expect(formatRunningTime(Number.NaN)).toBe('0:00')
    expect(formatRunningTime(Number.POSITIVE_INFINITY)).toBe('0:00')
  })
})

describe('pingQualityLabel (qualidade do ping)', () => {
  it('traduz a faixa em linguagem simples', () => {
    expect(pingQualityLabel(0)).toBe('ping · boa')
    expect(pingQualityLabel(42)).toBe('ping · boa')
    expect(pingQualityLabel(79)).toBe('ping · boa')
    expect(pingQualityLabel(80)).toBe('ping · razoável')
    expect(pingQualityLabel(179)).toBe('ping · razoável')
    expect(pingQualityLabel(180)).toBe('ping · alta')
    expect(pingQualityLabel(900)).toBe('ping · alta')
  })

  it('sem medida válida fica só "ping"', () => {
    expect(pingQualityLabel(null)).toBe('ping')
    expect(pingQualityLabel(undefined)).toBe('ping')
    expect(pingQualityLabel(Number.NaN)).toBe('ping')
    expect(pingQualityLabel(-1)).toBe('ping')
  })
})

describe('formatDownloadEta (tempo restante do download)', () => {
  it('estima a partir do que falta e da velocidade', () => {
    expect(formatDownloadEta(0, 10_000_000, 1_000_000)).toBe('faltam ~10s')
    expect(formatDownloadEta(5_000_000, 10_000_000, 1_000_000)).toBe('faltam ~5s')
    expect(formatDownloadEta(0, 125_000_000, 1_000_000)).toBe('faltam ~2m 5s')
    expect(formatDownloadEta(0, 120_000_000, 1_000_000)).toBe('faltam ~2m')
    expect(formatDownloadEta(0, 3_780_000_000, 1_000_000)).toBe('faltam ~1h 3m')
    expect(formatDownloadEta(0, 3_600_000_000, 1_000_000)).toBe('faltam ~1h')
  })

  it('sem velocidade, sem total ou concluído não estima', () => {
    expect(formatDownloadEta(0, 100, 0)).toBe('')
    expect(formatDownloadEta(0, 0, 100)).toBe('')
    expect(formatDownloadEta(100, 100, 100)).toBe('')
    expect(formatDownloadEta(Number.NaN, 100, 100)).toBe('')
  })
})

describe('formatRelativeDay (última vez que jogou)', () => {
  const now = new Date(2026, 11, 10, 15, 30)
  const daysAgo = (days: number) => {
    const d = new Date(now)
    d.setDate(d.getDate() - days)
    return d
  }

  it('hoje e ontem por dia corrido, não por 24h', () => {
    expect(formatRelativeDay(now, now)).toBe('hoje')
    expect(formatRelativeDay(new Date(2026, 11, 10, 0, 1), now)).toBe('hoje')
    expect(formatRelativeDay(new Date(2026, 11, 9, 23, 59), now)).toBe('ontem')
    expect(formatRelativeDay(daysAgo(1), now)).toBe('ontem')
  })

  it('dias, semanas, meses e anos', () => {
    expect(formatRelativeDay(daysAgo(3), now)).toBe('há 3 dias')
    expect(formatRelativeDay(daysAgo(7), now)).toBe('há 1 semana')
    expect(formatRelativeDay(daysAgo(14), now)).toBe('há 2 semanas')
    expect(formatRelativeDay(daysAgo(30), now)).toBe('há 1 mês')
    expect(formatRelativeDay(daysAgo(60), now)).toBe('há 2 meses')
    expect(formatRelativeDay(daysAgo(365), now)).toBe('há 1 ano')
    expect(formatRelativeDay(daysAgo(730), now)).toBe('há 2 anos')
  })

  it('data futura conta como hoje e inválida vira vazio', () => {
    expect(formatRelativeDay(daysAgo(-2), now)).toBe('hoje')
    expect(formatRelativeDay('não é data', now)).toBe('')
    expect(formatRelativeDay(Number.NaN, now)).toBe('')
  })
})

describe('normalizeSearchText (busca sem acento)', () => {
  it('remove acentos, maiúsculas e espaços dobrados', () => {
    expect(normalizeSearchText('  Memória  RAM ')).toBe('memoria ram')
    expect(normalizeSearchText('RESOLUÇÃO')).toBe('resolucao')
    expect(normalizeSearchText('')).toBe('')
  })
})

describe('findSettingsTabs (busca nas Configurações)', () => {
  it('consulta vazia devolve todas as abas, na ordem da barra', () => {
    expect(findSettingsTabs('')).toEqual(['game', 'performance', 'account', 'mods', 'packs', 'models', 'logs'])
    expect(findSettingsTabs('   ')).toEqual(['game', 'performance', 'account', 'mods', 'packs', 'models', 'logs'])
  })

  it('acha o ajuste pelo nome, com ou sem acento', () => {
    expect(findSettingsTabs('RAM')).toEqual(['game'])
    expect(findSettingsTabs('memoria')).toEqual(['game'])
    expect(findSettingsTabs('shader')).toEqual(['packs'])
    expect(findSettingsTabs('conta')).toEqual(['account'])
    expect(findSettingsTabs('logs')).toEqual(['logs'])
    expect(findSettingsTabs('modelo')).toEqual(['models'])
  })

  it('várias palavras precisam estar na mesma aba', () => {
    expect(findSettingsTabs('memoria ram')).toEqual(['game'])
    expect(findSettingsTabs('ram shader')).toEqual([])
  })

  it('termo que não existe não devolve aba nenhuma', () => {
    expect(findSettingsTabs('xpto inexistente')).toEqual([])
  })
})

describe('formatDownloadedSize (MB baixados de MB)', () => {
  it('mostra baixado e total', () => {
    expect(formatDownloadedSize(0, 356_000_000)).toBe('0 MB de 339.5 MB')
    expect(formatDownloadedSize(126_000_000, 356_000_000)).toBe('120.2 MB de 339.5 MB')
    expect(formatDownloadedSize(356_000_000, 356_000_000)).toBe('339.5 MB de 339.5 MB')
  })

  it('limita o baixado ao total e ignora total inválido', () => {
    expect(formatDownloadedSize(999_000_000, 356_000_000)).toBe('339.5 MB de 339.5 MB')
    expect(formatDownloadedSize(10, 0)).toBe('')
    expect(formatDownloadedSize(Number.NaN, 100)).toBe('')
  })
})

describe('freeSlotsLabel (vagas do servidor)', () => {
  it('traduz as vagas livres em linguagem simples', () => {
    expect(freeSlotsLabel(63, 100)).toBe('restam 37 vagas')
    expect(freeSlotsLabel(99, 100)).toBe('resta 1 vaga')
    expect(freeSlotsLabel(100, 100)).toBe('servidor cheio')
    expect(freeSlotsLabel(0, 100)).toBe('restam 100 vagas')
  })

  it('online além do máximo conta como cheio; inválido vira vazio', () => {
    expect(freeSlotsLabel(120, 100)).toBe('servidor cheio')
    expect(freeSlotsLabel(10, 0)).toBe('')
    expect(freeSlotsLabel(Number.NaN, 100)).toBe('')
  })
})

describe('toPublicProfile (endereço fora da tela)', () => {
  it('não manda ip nem porta para a tela', () => {
    const publicProfile = toPublicProfile()
    expect(publicProfile).not.toHaveProperty('ip')
    expect(publicProfile).not.toHaveProperty('port')
    expect(JSON.stringify(publicProfile)).not.toContain(DEFAULT_PROFILE.ip)
  })

  it('mantém o que a tela usa: nome e slug do perfil', () => {
    const publicProfile = toPublicProfile()
    expect(publicProfile.name).toBe(DEFAULT_PROFILE.name)
    expect(publicProfile.slug).toBe(DEFAULT_PROFILE.slug)
    expect(publicProfile.id).toBe(DEFAULT_PROFILE.id)
  })
})

describe('whatsNew (novidades uma vez após atualizar)', () => {
  it('versão nova ainda não vista mostra; já vista, não mostra de novo', () => {
    expect(shouldShowWhatsNew(null, '1.4.2')).toBe(true)
    expect(shouldShowWhatsNew('1.4.1', '1.4.2')).toBe(true)
    expect(shouldShowWhatsNew('1.4.2', '1.4.2')).toBe(false)
    expect(shouldShowWhatsNew(' 1.4.2 ', ' 1.4.2 ')).toBe(false)
  })

  it('versão sem novidades cadastradas não mostra aviso nenhum', () => {
    expect(whatsNewForVersion('9.9.9')).toBeNull()
    expect(shouldShowWhatsNew('1.4.1', '9.9.9')).toBe(false)
    expect(shouldShowWhatsNew(null, '')).toBe(false)
    expect(shouldShowWhatsNew(null, undefined)).toBe(false)
  })

  it('as novidades da 1.4.2 são textos em português', () => {
    const highlights = whatsNewForVersion('1.4.2') ?? []
    expect(highlights.length).toBeGreaterThan(0)
    expect(highlights.every((line) => line.trim().length > 0)).toBe(true)
  })

  it('a 1.4.3 tem novidades cadastradas e nunca vistas mostram uma vez', () => {
    expect(shouldShowWhatsNew('1.4.2', '1.4.3')).toBe(true)
    expect(shouldShowWhatsNew(null, '1.4.3')).toBe(true)
    expect(shouldShowWhatsNew('1.4.3', '1.4.3')).toBe(false)
    const highlights = whatsNewForVersion('1.4.3') ?? []
    expect(highlights.length).toBeGreaterThan(0)
    expect(highlights.every((line) => line.trim().length > 0)).toBe(true)
    expect(highlights.join(' ')).toContain('tempo de jogo')
  })
})

describe('crackUsernameError (login por nickname)', () => {
  it('aceita nicknames válidos do Minecraft', () => {
    expect(crackUsernameError('Steve')).toBeNull()
    expect(crackUsernameError('  Ana_2026  ')).toBeNull()
    expect(crackUsernameError('abc')).toBeNull()
    expect(crackUsernameError('a'.repeat(16))).toBeNull()
  })

  it('rejeita vazio, curto e longo com mensagens em português', () => {
    expect(crackUsernameError('')).toContain('Digite um nickname')
    expect(crackUsernameError('ab')).toContain('pelo menos 3')
    expect(crackUsernameError('a'.repeat(17))).toContain('no máximo 16')
  })

  it('rejeita espaços, símbolos e acentos', () => {
    expect(crackUsernameError('joao silva')).toContain('underline')
    expect(crackUsernameError('joão!')).toContain('underline')
    expect(crackUsernameError('a-b')).toContain('underline')
  })
})

describe('packSizeLabel (tamanho do pack na tela inicial)', () => {
  it('mostra a contagem de arquivos e o tamanho total', () => {
    expect(packSizeLabel(1_310_000_000, 542)).toContain('542 arquivos do pack')
    expect(packSizeLabel(1_310_000_000, 542)).toContain('GB')
  })

  it('some sem tamanho ou contagem válidos', () => {
    expect(packSizeLabel(0, 10)).toBe('')
    expect(packSizeLabel(1000, 0)).toBe('')
    expect(packSizeLabel(Number.NaN, 10)).toBe('')
  })
})

describe('diskSpaceWarning (espaço em disco antes de baixar)', () => {
  it('avisa quando o espaço livre não cobre o download que falta', () => {
    const warning = diskSpaceWarning(500_000_000, 1_300_000_000)
    expect(warning).toContain('Pouco espaço em disco')
    expect(warning).toContain('Libere espaço')
  })

  it('não avisa quando cabe, quando nada falta ou quando não dá para saber', () => {
    expect(diskSpaceWarning(2_000_000_000, 1_300_000_000)).toBe('')
    expect(diskSpaceWarning(0, 0)).toBe('')
    expect(diskSpaceWarning(null, 1_300_000_000)).toBe('')
    expect(diskSpaceWarning(undefined, 1_300_000_000)).toBe('')
    expect(diskSpaceWarning(Number.NaN, 1_300_000_000)).toBe('')
  })
})

describe('summarizeModpackDownloads (o que falta baixar)', () => {
  const manifest = {
    files: [
      { name: 'a.jar', path: 'mods/', url: 'https://x/a.jar', type: 'MOD' as const, size: 100, sha1: 'a' },
      { name: 'b.jar', path: 'mods/', url: 'https://x/b.jar', type: 'MOD' as const, size: 200, sha1: 'b' },
      { name: 'c.json', path: 'config/', url: 'https://x/c.json', type: 'CONFIG' as const, size: 50, sha1: 'c' },
      { name: 'mods', path: '', url: 'https://x/', type: 'FOLDER' as const }
    ]
  }

  it('conta só arquivos com tamanho e soma o que falta (ausente ou diferente)', () => {
    const onDisk = new Map<string, number>([['mods/a.jar', 100], ['mods/b.jar', 999]])
    const summary = summarizeModpackDownloads(manifest, (rel) => onDisk.get(rel) ?? null)
    expect(summary.fileCount).toBe(3)
    expect(summary.totalBytes).toBe(350)
    // b.jar divergiu de tamanho e c.json não existe: os dois voltam ao download.
    expect(summary.neededBytes).toBe(250)
  })

  it('nada falta quando tudo está no disco com o tamanho certo', () => {
    const onDisk = new Map<string, number>([['mods/a.jar', 100], ['mods/b.jar', 200], ['config/c.json', 50]])
    expect(summarizeModpackDownloads(manifest, (rel) => onDisk.get(rel) ?? null).neededBytes).toBe(0)
  })

  it('manifesto vazio não soma nada', () => {
    expect(summarizeModpackDownloads(null, () => null)).toEqual({ totalBytes: 0, neededBytes: 0, fileCount: 0 })
  })

  it('um mod que agora vem desligado já baixado com o nome antigo não entra como faltando', () => {
    const offManifest = {
      files: [{ name: 'Axiom.jar.disabled', path: 'mods/', url: 'https://x/Axiom.jar', type: 'MOD' as const, size: 100, sha1: 'a' }]
    }
    const onDisk = new Map<string, number>([['mods/Axiom.jar', 100]])
    expect(summarizeModpackDownloads(offManifest, (rel) => onDisk.get(rel) ?? null).neededBytes).toBe(0)
  })
})
