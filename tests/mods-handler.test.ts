import { existsSync, mkdirSync, readFileSync, writeFileSync } from 'node:fs'
import path from 'node:path'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { MANIFEST_URL } from './helpers'
import { manifestOf, modEntry, useTempGame, writeJar, type TempGame } from './helpers'

const ipcHandlers = new Map<string, (...args: unknown[]) => unknown>()

vi.mock('electron', () => ({
  ipcMain: {
    handle: (channel: string, handler: (...args: unknown[]) => unknown) => ipcHandlers.set(channel, handler)
  },
  shell: { openPath: vi.fn().mockResolvedValue('') }
}))

vi.mock('electron-log/main', () => ({
  default: { log: vi.fn(), error: vi.fn(), warn: vi.fn(), info: vi.fn() }
}))

let tmp: TempGame
let gameDir: string
let modsDir: string
let storePath: string
let fetchMock: ReturnType<typeof vi.fn>

const SLUG = 'aurora-studios'

async function loadHandler() {
  vi.resetModules()
  return await import('../electron/handlers/mods')
}

/** Answers the manifest URL; any other request means the launcher is fetching something unexpected. */
function routeFetch(handler: () => unknown) {
  fetchMock.mockImplementation(async (url: string) => {
    if (url !== MANIFEST_URL) throw new Error(`unexpected fetch of ${url}`)
    const response = handler()
    if (response instanceof Error) throw response
    return response
  })
}

/** Response bytes: bytes pass through untouched, so a manifest stays intact through the mock. */
const body = (value: unknown) =>
  Buffer.isBuffer(value) ? value : Buffer.from(typeof value === 'string' ? value : JSON.stringify(value))
const okBytes = (value: unknown) => ({ ok: true, status: 200, arrayBuffer: async () => body(value) })
const httpError = (status: number) => ({ ok: false, status })

/** Serves `manifest` as the modpack: the only response that may reach the game. */
function respondWith(manifest: unknown) {
  const bytes = body(manifest)
  routeFetch(() => okBytes(bytes))
}

beforeEach(() => {
  // Estes testes exercitam o fluxo do GitHub; o painel é ligado só nos casos específicos.
  process.env.AURORA_ADMIN_URL = ''
  tmp = useTempGame('aurora-handler-')
  gameDir = tmp.gameDir
  modsDir = tmp.modsDir
  storePath = tmp.storePath
  tmp.ensureModsDir()
  ipcHandlers.clear()
  fetchMock = vi.fn()
  vi.stubGlobal('fetch', fetchMock)
})

afterEach(() => {
  delete process.env.AURORA_ADMIN_URL
  delete process.env.AURORA_ADMIN_SLUG
  vi.unstubAllGlobals()
  tmp.cleanup()
})

describe('prepareMods', () => {
  it('serves a manifest where every mod lands in the mods folder', async () => {
    respondWith(manifestOf(modEntry('a.jar', { path: '' }), modEntry('b.jar')))
    const { prepareMods } = await loadHandler()

    const prepared = await prepareMods(SLUG)

    expect(prepared.manifest?.files.map((f: { path: string }) => f.path)).toEqual(['mods/', 'mods/'])
  })

  it('moves a mod an older build put in the game directory root into the mods folder', async () => {
    writeJar(path.join(gameDir, 'a.jar'), 'jar')
    respondWith(manifestOf(modEntry('a.jar')))
    const { prepareMods } = await loadHandler()

    await prepareMods(SLUG)

    expect(existsSync(path.join(modsDir, 'a.jar'))).toBe(true)
    expect(existsSync(path.join(gameDir, 'a.jar'))).toBe(false)
  })

  it('does not re-download a mod the player turned off', async () => {
    writeJar(path.join(modsDir, 'a.jar'))
    writeJar(path.join(modsDir, 'b.jar'))
    respondWith(manifestOf(modEntry('a.jar'), modEntry('b.jar')))
    const { prepareMods, registerModsHandlers } = await loadHandler()
    registerModsHandlers()

    expect(await ipcHandlers.get('mods:set_enabled')?.(null, 'b.jar', false, SLUG)).toBe(true)
    expect(existsSync(path.join(modsDir, 'b.jar.disabled'))).toBe(true)

    const prepared = await prepareMods(SLUG)
    const b = prepared.manifest?.files.find((f: { name: string }) => f.name.startsWith('b.jar'))

    // The entry is requested as `b.jar.disabled`, which is the file already on disk: the sha1
    // matches, so the downloader skips it instead of fetching `b.jar` on every single launch.
    expect(b?.name).toBe('b.jar.disabled')
    expect(b?.sha1).toBe(modEntry('b.jar').sha1)
  })

  it('removes mods the modpack no longer ships, but never configs or folders', async () => {
    writeJar(path.join(modsDir, 'stale.jar'))
    writeJar(path.join(modsDir, 'kept.jar'))
    writeFileSync(path.join(modsDir, 'my-config.toml'), 'a=1')
    mkdirSync(path.join(modsDir, 'my-pack'), { recursive: true })
    respondWith(manifestOf(modEntry('kept.jar')))
    const { prepareMods } = await loadHandler()

    await prepareMods(SLUG)

    expect(existsSync(path.join(modsDir, 'stale.jar'))).toBe(false)
    expect(existsSync(path.join(modsDir, 'kept.jar'))).toBe(true)
    expect(existsSync(path.join(modsDir, 'my-config.toml'))).toBe(true)
    expect(existsSync(path.join(modsDir, 'my-pack'))).toBe(true)
  })

  it('removes kubejs resource files with uppercase paths, which KubeJS rejects', async () => {
    const bad = path.join(gameDir, 'kubejs/assets/aurora_books/licenses/OFL-lora.txt')
    // Different stem on purpose: Windows cannot hold OFL-lora.txt and ofl-lora.txt side by side.
    const good = path.join(gameDir, 'kubejs/assets/aurora_books/licenses/ofl-unifrakturcook.txt')
    const outside = path.join(gameDir, 'KEEP-TOP.txt')
    for (const file of [bad, good, outside]) {
      mkdirSync(path.dirname(file), { recursive: true })
      writeFileSync(file, 'license')
    }
    respondWith(manifestOf(modEntry('a.jar')))
    const { prepareMods } = await loadHandler()

    await prepareMods(SLUG)

    expect(existsSync(bad)).toBe(false)
    expect(existsSync(good)).toBe(true)
    expect(existsSync(outside)).toBe(true)
  })

  it('refuses to launch and touches nothing when the modpack cannot be reached', async () => {
    writeJar(path.join(modsDir, 'stale.jar'))
    writeJar(path.join(gameDir, 'stray.jar'))
    routeFetch(() => httpError(503))
    const { prepareMods } = await loadHandler()

    // Fail closed: the launch is refused, and no jar is deleted or moved on the way out.
    await expect(prepareMods(SLUG)).rejects.toThrow(/manifesto indisponível/)
    expect(existsSync(path.join(modsDir, 'stale.jar'))).toBe(true)
    expect(existsSync(path.join(gameDir, 'stray.jar'))).toBe(true)
  })

  it('refuses to launch when the request throws', async () => {
    routeFetch(() => new Error('offline'))
    const { prepareMods } = await loadHandler()

    await expect(prepareMods(SLUG)).rejects.toThrow(/offline/)
  })

  it('refuses a manifest with an unexpected shape', async () => {
    routeFetch(() => okBytes({ files: 'not-an-array' }))
    const { prepareMods } = await loadHandler()

    await expect(prepareMods(SLUG)).rejects.toThrow(/formato/)
  })

  it('keeps the last cached manifest when the modpack goes offline afterwards', async () => {
    respondWith(manifestOf(modEntry('a.jar')))
    const { fetchModpack } = await loadHandler()
    await fetchModpack()

    // Offline after a successful fetch: the last manifest still decides the files, so the launch
    // continues instead of being blocked by a network hiccup.
    routeFetch(() => new Error('offline'))

    await expect(fetchModpack(true)).resolves.toMatchObject({ files: [{ name: 'a.jar' }] })
  })

  it('reports the manifest as unavailable for the Mods tab without throwing', async () => {
    routeFetch(() => httpError(500))
    const { fetchModpack } = await loadHandler()

    // The tab has nothing to show without a manifest; only the launch refuses.
    await expect(fetchModpack()).resolves.toBeNull()
  })

  it('reads the manifest from the AdminTool when it is configured', async () => {
    process.env.AURORA_ADMIN_URL = 'https://at.example.com'
    const adminUrl = 'https://at.example.com/api/files-updater/aurora-studios'
    const urls: string[] = []
    fetchMock.mockImplementation(async (url: string) => {
      urls.push(url)
      if (url !== adminUrl) throw new Error(`unexpected fetch of ${url}`)
      return okBytes(manifestOf(modEntry('a.jar')))
    })
    const { fetchModpack } = await loadHandler()

    await expect(fetchModpack()).resolves.toMatchObject({ files: [{ name: 'a.jar' }] })
    expect(urls).toEqual([adminUrl])
  })

  it('falls back to the GitHub release when the AdminTool is offline', async () => {
    process.env.AURORA_ADMIN_URL = 'https://at.example.com'
    const adminUrl = 'https://at.example.com/api/files-updater/aurora-studios'
    const urls: string[] = []
    fetchMock.mockImplementation(async (url: string) => {
      urls.push(url)
      if (url === adminUrl) return httpError(503)
      if (url === MANIFEST_URL) return okBytes(manifestOf(modEntry('a.jar')))
      throw new Error(`unexpected fetch of ${url}`)
    })
    const { fetchModpack } = await loadHandler()

    await expect(fetchModpack(true)).resolves.toMatchObject({ files: [{ name: 'a.jar' }] })
    expect(urls).toEqual([adminUrl, MANIFEST_URL])
  })
})

describe('set_enabled', () => {
  it('renames the file and records the choice', async () => {
    writeJar(path.join(modsDir, 'a.jar'))
    respondWith(manifestOf(modEntry('a.jar')))
    const { registerModsHandlers } = await loadHandler()
    registerModsHandlers()

    expect(await ipcHandlers.get('mods:set_enabled')?.(null, 'a.jar', false, SLUG)).toBe(true)

    expect(existsSync(path.join(modsDir, 'a.jar'))).toBe(false)
    expect(existsSync(path.join(modsDir, 'a.jar.disabled'))).toBe(true)
    expect(JSON.parse(readFileSync(storePath, 'utf8')).disabled).toEqual(['a.jar'])
  })

  it('turns a mod back on and drops the disabled copy', async () => {
    writeJar(path.join(modsDir, 'a.jar.disabled'))
    respondWith(manifestOf(modEntry('a.jar')))
    const { registerModsHandlers } = await loadHandler()
    registerModsHandlers()

    expect(await ipcHandlers.get('mods:set_enabled')?.(null, 'a.jar', true, SLUG)).toBe(true)

    expect(existsSync(path.join(modsDir, 'a.jar'))).toBe(true)
    expect(existsSync(path.join(modsDir, 'a.jar.disabled'))).toBe(false)
    expect(JSON.parse(readFileSync(storePath, 'utf8'))).toEqual({ disabled: [], enabledOverrides: ['a.jar'] })
  })

  it('keeps the loaded copy when both files exist', async () => {
    writeJar(path.join(modsDir, 'a.jar'), 'enabled')
    writeJar(path.join(modsDir, 'a.jar.disabled'), 'disabled')
    respondWith(manifestOf(modEntry('a.jar')))
    const { registerModsHandlers } = await loadHandler()
    registerModsHandlers()

    expect(await ipcHandlers.get('mods:set_enabled')?.(null, 'a.jar', true, SLUG)).toBe(true)

    expect(readFileSync(path.join(modsDir, 'a.jar'), 'utf8')).toBe('enabled')
    expect(existsSync(path.join(modsDir, 'a.jar.disabled'))).toBe(false)
  })

  it('turns on a mod that ships off, and it stays on next launch', async () => {
    writeJar(path.join(modsDir, 'a.jar.disabled'))
    respondWith(manifestOf(modEntry('a.jar.disabled')))
    const { prepareMods, registerModsHandlers } = await loadHandler()
    registerModsHandlers()

    await ipcHandlers.get('mods:set_enabled')?.(null, 'a.jar', true, SLUG)
    const prepared = await prepareMods(SLUG)

    expect(prepared.manifest?.files[0].name).toBe('a.jar')
  })

  it('refuses a name that could escape the mods folder', async () => {
    writeJar(path.join(gameDir, 'evil.jar'))
    respondWith(manifestOf(modEntry('a.jar')))
    const { registerModsHandlers } = await loadHandler()
    registerModsHandlers()

    expect(await ipcHandlers.get('mods:set_enabled')?.(null, '../evil.jar', false, SLUG)).toBe(false)
    expect(existsSync(path.join(gameDir, 'evil.jar'))).toBe(true)
  })

  it('refuses a name that is not a mod', async () => {
    writeFileSync(path.join(modsDir, 'config.toml'), 'a=1')
    respondWith(manifestOf())
    const { registerModsHandlers } = await loadHandler()
    registerModsHandlers()

    expect(await ipcHandlers.get('mods:set_enabled')?.(null, 'config.toml', false, SLUG)).toBe(false)
  })

  it('records the choice for a mod that has not been downloaded yet', async () => {
    respondWith(manifestOf(modEntry('a.jar')))
    const { prepareMods, registerModsHandlers } = await loadHandler()
    registerModsHandlers()

    expect(await ipcHandlers.get('mods:set_enabled')?.(null, 'a.jar', false, SLUG)).toBe(true)
    expect((await prepareMods(SLUG)).manifest?.files[0].name).toBe('a.jar.disabled')
  })

  it('honours the legacy array store', async () => {
    writeFileSync(storePath, JSON.stringify(['a.jar']))
    writeJar(path.join(modsDir, 'a.jar'))
    respondWith(manifestOf(modEntry('a.jar')))
    const { prepareMods } = await loadHandler()

    expect((await prepareMods(SLUG)).manifest?.files[0].name).toBe('a.jar.disabled')
  })

  it('turns a default-off heavy mod off on disk before launch, reusing the downloaded jar', async () => {
    const axiom = 'Axiom-6.0.5-for-MC1.20.1.jar'
    writeJar(path.join(modsDir, axiom))
    respondWith(manifestOf(modEntry(axiom)))
    const { prepareMods } = await loadHandler()

    const prepared = await prepareMods(SLUG)

    expect(prepared.manifest.files[0].name).toBe(`${axiom}.disabled`)
    expect(existsSync(path.join(modsDir, axiom))).toBe(false)
    expect(existsSync(path.join(modsDir, `${axiom}.disabled`))).toBe(true)
  })

  it('turns the paired BabelCore on together with ItemEditor (mandatory dependency)', async () => {
    const itemeditor = 'itemeditor-2.0.0.jar'
    const babel = 'babel_core-2.0.0.jar'
    writeJar(path.join(modsDir, `${itemeditor}.disabled`))
    writeJar(path.join(modsDir, `${babel}.disabled`))
    respondWith(manifestOf(modEntry(itemeditor), modEntry(babel)))
    const { registerModsHandlers } = await loadHandler()
    registerModsHandlers()

    expect(await ipcHandlers.get('mods:set_enabled')?.(null, itemeditor, true, SLUG)).toBe(true)
    expect(existsSync(path.join(modsDir, itemeditor))).toBe(true)
    expect(existsSync(path.join(modsDir, babel))).toBe(true)
    expect(existsSync(path.join(modsDir, `${babel}.disabled`))).toBe(false)

    // Turning one off turns the pair off too.
    expect(await ipcHandlers.get('mods:set_enabled')?.(null, babel, false, SLUG)).toBe(true)
    expect(existsSync(path.join(modsDir, itemeditor))).toBe(false)
    expect(existsSync(path.join(modsDir, `${itemeditor}.disabled`))).toBe(true)
  })

  it('keeps a default-off heavy mod on when the player turned it on', async () => {
    const axiom = 'Axiom-6.0.5-for-MC1.20.1.jar'
    writeFileSync(storePath, JSON.stringify({ disabled: [], enabledOverrides: [axiom] }))
    writeJar(path.join(modsDir, axiom))
    respondWith(manifestOf(modEntry(axiom)))
    const { prepareMods } = await loadHandler()

    const prepared = await prepareMods(SLUG)

    expect(prepared.manifest.files[0].name).toBe(axiom)
    expect(existsSync(path.join(modsDir, axiom))).toBe(true)
    expect(existsSync(path.join(modsDir, `${axiom}.disabled`))).toBe(false)
  })
})

describe('list', () => {
  it('merges the modpack with the mods folder', async () => {
    writeJar(path.join(modsDir, 'a.jar'))
    respondWith(manifestOf(modEntry('a.jar'), modEntry('b.jar')))
    const { registerModsHandlers } = await loadHandler()
    registerModsHandlers()

    const result = (await ipcHandlers.get('mods:list')?.(null, undefined, SLUG)) as {
      mods: { name: string; installed: boolean }[]
      modsDir: string
    }

    expect(result.modsDir).toBe(modsDir)
    expect(result.mods.map((m) => [m.name, m.installed])).toEqual([
      ['a.jar', true],
      ['b.jar', false]
    ])
  })

  it('opens the mods folder, creating it when missing', async () => {
    respondWith(manifestOf())
    const { shell } = await import('electron')
    const { registerModsHandlers } = await loadHandler()
    registerModsHandlers()

    expect(await ipcHandlers.get('mods:open_folder')?.(null, undefined, SLUG)).toBe(true)
    expect(shell.openPath).toHaveBeenCalledWith(modsDir)
  })
})

describe('manifest cache', () => {
  it('does not refetch the modpack for every request', async () => {
    respondWith(manifestOf(modEntry('a.jar')))
    const { fetchModpack } = await loadHandler()

    await fetchModpack()
    await fetchModpack()

    // One request, once: the manifest is cached.
    expect(fetchMock).toHaveBeenCalledTimes(1)
  })

  it('keeps serving the cached manifest when a later request fails', async () => {
    respondWith(manifestOf(modEntry('a.jar')))
    const { fetchModpack } = await loadHandler()
    await fetchModpack()

    routeFetch(() => new Error('offline'))
    await expect(fetchModpack(true)).resolves.toMatchObject({ files: [{ name: 'a.jar' }] })
  })
})