import { ipcMain, shell } from 'electron'
import fs from 'node:fs'
import path from 'node:path'
import logger from 'electron-log/main'
import { MODPACK_URL, DEFAULT_PROFILE, MINECRAFT } from '../const'
import { adminToolManifestUrl, getAdminToolConfig } from '../admintool'
import { getGameDir, getModsDir } from '../gamedir'
import { scanModsDir, type IModScanResult } from '../modscan'
import {
  buildLaunchManifest,
  buildModEntries,
  defaultOffCompanionPrefixes,
  disabledPathOf,
  emptyChoices,
  findForeignModFiles,
  findStrayModFiles,
  indexManifest,
  isModFileName,
  isModOff,
  isSafeName,
  listDiskMods,
  parseChoices,
  parseManifest,
  serializeChoices,
  summarizeModpackDownloads,
  toCanonicalName,
  type IModChoices,
  type IModEntry,
  type IModpackManifest
} from '../mods'

export type { IModEntry, IModScanResult }

const DISABLED_STORE = 'disabled-mods.json'

/** The modpack manifest changes only when a new modpack is published; a short cache avoids refetching it on every tab open. */
const MANIFEST_TTL_MS = 60_000

/** Successful fetches, keyed by URL: the AdminTool and the GitHub release can be cached separately. */
const manifestCache = new Map<string, { at: number; manifest: IModpackManifest }>()

function getDisabledStorePath(slug: string = DEFAULT_PROFILE.slug): string {
  return path.join(getGameDir(slug), DISABLED_STORE)
}

function readChoices(slug: string = DEFAULT_PROFILE.slug): IModChoices {
  try {
    return parseChoices(fs.readFileSync(getDisabledStorePath(slug), 'utf8'))
  } catch {
    return emptyChoices()
  }
}

function writeChoices(choices: IModChoices, slug: string = DEFAULT_PROFILE.slug): boolean {
  try {
    const storePath = getDisabledStorePath(slug)
    fs.mkdirSync(path.dirname(storePath), { recursive: true })
    fs.writeFileSync(storePath, serializeChoices(choices))
    return true
  } catch (err) {
    logger.error('Error saving mod choices:', err)
    return false
  }
}

/**
 * Why the launch cannot continue, phrased for the player.
 *
 * Distinct from an unexpected error on purpose: this is the launch being refused because the
 * modpack could not be downloaded, and the message has to say so instead of reading like a crash.
 */
export class ModpackUnavailableError extends Error {
  constructor(public reason: string) {
    super(reason)
    this.name = 'ModpackUnavailableError'
  }
}

/**
 * Sources for the manifest, in order. When the AdminTool is configured it is the primary source and
 * the GitHub release remains the fallback: a local/offline panel must not stop the game from opening.
 */
function manifestUrls(slug: string): string[] {
  const admin = getAdminToolConfig(slug)
  if (!admin) return [MODPACK_URL]
  return [adminToolManifestUrl(admin), MODPACK_URL]
}

async function downloadManifest(url: string): Promise<IModpackManifest> {
  const manifestRes = await fetch(url)
  if (!manifestRes.ok) throw new ModpackUnavailableError(`manifesto indisponível (HTTP ${manifestRes.status})`)

  const bytes = Buffer.from(await manifestRes.arrayBuffer())
  const parsed = parseManifest(JSON.parse(bytes.toString('utf8')))
  if (!parsed) throw new ModpackUnavailableError('formato inesperado')
  return parsed
}

async function fetchManifest(force = false, slug: string = DEFAULT_PROFILE.slug): Promise<IModpackManifest> {
  const urls = manifestUrls(slug)
  const cacheKey = urls[0]
  const cached = manifestCache.get(cacheKey)
  if (!force && cached && Date.now() - cached.at < MANIFEST_TTL_MS) return cached.manifest

  let manifest: IModpackManifest | null = null
  let failure: string | null = null

  for (const url of urls) {
    try {
      manifest = await downloadManifest(url)
      break
    } catch (err) {
      failure =
        err instanceof ModpackUnavailableError
          ? err.reason
          : `não foi possível baixar o modpack: ${(err as Error).message}`
      logger.warn(`Could not fetch modpack from ${url}: ${failure}`)
    }
  }

  if (manifest) {
    manifestCache.set(cacheKey, { at: Date.now(), manifest })
    return manifest
  }

  if (cached) {
    // Offline or a release mid-publish: the last manifest still decides the files, so a hiccup costs
    // a moment of waiting instead of blocking the launch outright.
    logger.warn(`Using the last cached modpack manifest (${failure}).`)
    return cached.manifest
  }

  throw new ModpackUnavailableError(failure ?? 'modpack indisponível')
}

/**
 * Manifest for the Mods tab.
 *
 * Returns `null` when the modpack cannot be fetched, unlike `prepareMods`: the tab only lists what
 * the launcher would install, so with nothing to show it returns `null`.
 */
export async function fetchModpack(force = false, slug: string = DEFAULT_PROFILE.slug): Promise<IModpackManifest | null> {
  try {
    return await fetchManifest(force, slug)
  } catch (err) {
    logger.error('Modpack manifest unavailable:', err)
    return null
  }
}

async function listMods(slug: string = DEFAULT_PROFILE.slug): Promise<{ mods: IModEntry[]; modsDir: string }> {
  const manifest = await fetchModpack(false, slug)
  // Block external mods not in the official modpack list as soon as we know the manifest.
  if (manifest) pruneForeignMods(manifest, slug)
  return { mods: buildModEntries(manifest, listDiskMods(getModsDir(slug)), readChoices(slug)), modsDir: getModsDir(slug) }
}

/**
 * Renames a mod between its enabled and disabled file name.
 *
 * Returns whether the folder ended up in the requested state; when it already was, the rename is
 * skipped but the stored choice is still updated, which is what lets the player turn on a mod that
 * has not been downloaded yet.
 */
function applyFileState(modsDir: string, name: string, enabled: boolean): boolean {
  const enabledPath = path.join(modsDir, name)
  const disabledPath = path.join(modsDir, disabledPathOf(name))
  const hasEnabled = fs.existsSync(enabledPath)
  const hasDisabled = fs.existsSync(disabledPath)

  if (enabled) {
    if (hasEnabled) {
      // The enabled copy is the one the game loads; drop any leftover disabled copy.
      if (hasDisabled) fs.rmSync(disabledPath, { force: true })
      return true
    }
    if (hasDisabled) {
      fs.renameSync(disabledPath, enabledPath)
      return true
    }
    return false
  }

  if (hasDisabled) {
    if (hasEnabled) fs.rmSync(enabledPath, { force: true })
    return true
  }
  if (hasEnabled) {
    fs.renameSync(enabledPath, disabledPath)
    return true
  }
  return false
}

function setModEnabled(name: string, enabled: boolean, slug: string = DEFAULT_PROFILE.slug): boolean {
  if (!isSafeName(name) || !isModFileName(name)) return false

  const modsDir = getModsDir(slug)
  const canonical = toCanonicalName(name)
  const choices = readChoices(slug)

  const next: IModChoices = {
    disabled: new Set(choices.disabled),
    enabledOverrides: new Set(choices.enabledOverrides)
  }

  const recordChoice = (target: string) => {
    if (enabled) {
      next.disabled.delete(target)
      next.enabledOverrides.add(target)
    } else {
      next.disabled.add(target)
      next.enabledOverrides.delete(target)
    }
  }
  recordChoice(canonical)

  // Paired default-off mods (ItemEditor <-> BabelCore) toggle together: one declares the other
  // mandatory, so enabling only one would crash the next launch on the missing dependency.
  const companions: string[] = []
  try {
    applyFileState(modsDir, canonical, enabled)

    const companionPrefixes = defaultOffCompanionPrefixes(canonical)
    if (companionPrefixes.length > 0 && fs.existsSync(modsDir)) {
      for (const file of fs.readdirSync(modsDir)) {
        if (!isModFileName(file)) continue
        const companion = toCanonicalName(file)
        if (!companionPrefixes.some((prefix) => companion.toLowerCase().startsWith(prefix))) continue
        recordChoice(companion)
        applyFileState(modsDir, companion, enabled)
        companions.push(companion)
      }
    }
  } catch (err) {
    logger.error(`Error toggling mod ${name}:`, err)
    return false
  }

  if (!writeChoices(next, slug)) return false

  logger.log(`${enabled ? 'Enabled' : 'Disabled'} mod: ${canonical}`)
  if (companions.length > 0) {
    logger.log(`Paired mod(s) ${enabled ? 'enabled' : 'disabled'} together: ${companions.join(', ')}`)
  }
  return true
}

function migrateStrayMods(manifest: IModpackManifest, slug: string = DEFAULT_PROFILE.slug): number {
  const gameDir = getGameDir(slug)
  const modsDir = getModsDir(slug)
  const strays = findStrayModFiles(gameDir, manifest)
  if (strays.length === 0) return 0

  let moved = 0
  for (const name of strays) {
    try {
      fs.mkdirSync(modsDir, { recursive: true })
      fs.renameSync(path.join(gameDir, name), path.join(modsDir, name))
      moved++
    } catch (err) {
      logger.error(`Failed to move stray mod ${name} into the mods folder:`, err)
    }
  }

  if (moved > 0) logger.log(`Moved ${moved} mod(s) into the mods folder (they were in the game directory root).`)
  return moved
}

function pruneForeignMods(manifest: IModpackManifest, slug: string = DEFAULT_PROFILE.slug): number {
  const modsDir = getModsDir(slug)
  const foreign = findForeignModFiles(modsDir, manifest)
  if (foreign.length === 0) return 0

  let removed = 0
  for (const { rel, kind } of foreign) {
    const full = path.join(modsDir, rel)
    try {
      // A symlink is unlinked rather than deleted through: `rmSync` on a link to a folder removes
      // the link, but reading what it points at is never part of the decision to remove it.
      if (kind === 'symlink') fs.unlinkSync(full)
      else fs.rmSync(full, { recursive: kind === 'dir', force: true })

      removed++
      logger.log(`Removed ${kind === 'dir' ? 'folder' : 'mod'} not in the modpack: ${rel}`)
    } catch (err) {
      logger.error(`Failed to remove ${rel}:`, err)
    }
  }
  return removed
}

/**
 * KubeJS rejects any file under `kubejs/assets` or `kubejs/data` whose path contains uppercase
 * letters ("Invalid file name: Uppercase 'O' in kubejs/assets/...") and blocks the game from
 * starting. The modpack shipped two license files like that (`OFL-*.txt`); renaming them in the
 * manifest does not remove the old copies already on players' disks (the eml-lib cleaner is
 * disabled), so sweep any such file out of the KubeJS resource folders before launch. Player
 * resource packs live outside `kubejs/`, so nothing of theirs is touched.
 */
function pruneInvalidKubeJSFiles(slug: string = DEFAULT_PROFILE.slug): number {
  const gameDir = getGameDir(slug)
  let removed = 0

  for (const folder of ['assets', 'data']) {
    const root = path.join(gameDir, 'kubejs', folder)
    if (!fs.existsSync(root)) continue

    const walk = (dir: string, rel: string): void => {
      for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
        const full = path.join(dir, entry.name)
        const entryRel = rel ? `${rel}/${entry.name}` : entry.name
        if (entry.isDirectory()) {
          walk(full, entryRel)
        } else if (entry.isFile() && /[A-Z]/.test(entryRel)) {
          try {
            fs.rmSync(full, { force: true })
            removed++
            logger.log(`Removed invalid KubeJS file (uppercase path): ${path.relative(gameDir, full)}`)
          } catch (err) {
            logger.error(`Failed to remove invalid KubeJS file ${full}:`, err)
          }
        }
      }
    }

    try {
      walk(root, '')
    } catch (err) {
      logger.error(`Failed to scan KubeJS folder ${root}:`, err)
    }
  }

  return removed
}

export interface IModpackDownloadInfo {
  /** Total size of the pack files the launcher would install for this player. */
  totalBytes: number
  /** Bytes still missing on disk. */
  neededBytes: number
  fileCount: number
  /** Free space on the game folder's drive, or `null` when it could not be read. */
  freeBytes: number | null
}

/**
 * Size of the pack and of what is still missing, plus the free space where the game lives.
 * Like the other launchers, the home screen shows the size up front and Jogar warns before a
 * download that does not fit — a full disk mid-download leaves a broken half-install.
 */
export async function getModpackDownloadInfo(slug: string = DEFAULT_PROFILE.slug): Promise<IModpackDownloadInfo> {
  const gameDir = getGameDir(slug)
  const manifest = await fetchModpack(false, slug)
  const launch = manifest ? buildLaunchManifest(manifest, readChoices(slug)) : null
  const summary = summarizeModpackDownloads(launch, (rel) => {
    try {
      const stat = fs.statSync(path.join(gameDir, rel))
      return stat.isFile() ? stat.size : null
    } catch {
      return null
    }
  })

  let freeBytes: number | null = null
  try {
    const stats = fs.statfsSync(gameDir)
    freeBytes = stats.bavail * stats.bsize
  } catch {
    freeBytes = null
  }

  return { ...summary, freeBytes }
}

export interface IPreparedMods {
  /** Manifest to hand to `eml-lib`. Not optional: a launch either gets one or does not launch. */
  manifest: IModpackManifest
}

/**
 * Puts the mods folder in the expected state and builds the manifest for this launch.
 *
 * Runs before the downloader so a jar that the player turned off is never fetched again, a jar left
 * in the game directory root by an older build is reused instead of re-downloaded, and a jar the
 * modpack no longer ships is dropped.
 *
 * Throws `ModpackUnavailableError` when the manifest cannot be fetched, which is what stops the
 * launch rather than letting the game start without the modpack it expects.
 */
export async function prepareMods(slug: string = DEFAULT_PROFILE.slug): Promise<IPreparedMods> {
  const manifest = await fetchManifest(false, slug)

  migrateStrayMods(manifest, slug)
  pruneForeignMods(manifest, slug)
  pruneInvalidKubeJSFiles(slug)
  reconcileOffMods(manifest, slug)

  return { manifest: buildLaunchManifest(manifest, readChoices(slug)) }
}

/**
 * Renames every mod that is off for this launch to its `.disabled` file, before the downloader runs.
 *
 * A mod the player turned off in the Mods tab was already renamed then, but a mod that only starts
 * shipping off by default (the launcher's default-off list, or a newly published shipped-off entry)
 * still sits on disk under its enabled name from the previous build. Without this step Forge would
 * load that enabled copy anyway — and the downloader would fetch a second copy as `.disabled`.
 * Renaming reuses the jar already downloaded, so nothing is fetched again. Mods the player
 * explicitly turned on are left alone.
 */
function reconcileOffMods(manifest: IModpackManifest, slug: string = DEFAULT_PROFILE.slug): number {
  const modsDir = getModsDir(slug)
  const choices = readChoices(slug)
  const { byName, shippedDisabled } = indexManifest(manifest)

  let renamed = 0
  for (const name of byName.keys()) {
    if (!isModOff(name, shippedDisabled, choices)) continue

    try {
      if (applyFileState(modsDir, name, false)) renamed++
    } catch (err) {
      logger.error(`Failed to turn off ${name} before launch:`, err)
    }
  }

  if (renamed > 0) logger.log(`Turned off ${renamed} mod(s) that ship off by default.`)
  return renamed
}

export function registerModsHandlers() {
  ipcMain.handle('mods:list', async (_event, slug?: string) => {
    try {
      return await listMods(slug)
    } catch (err) {
      logger.error('Error listing mods:', err)
      return { mods: [], modsDir: getModsDir(slug) }
    }
  })

  ipcMain.handle('mods:diagnose', async (_event, slug?: string): Promise<IModScanResult> => {
    try {
      const target = slug ?? DEFAULT_PROFILE.slug
      const manifest = await fetchModpack(false, target)
      if (manifest) pruneForeignMods(manifest, target)
      return await scanModsDir(getModsDir(target), {
        minecraftVersion: MINECRAFT.version,
        loaderVersion: MINECRAFT.loader.version
      })
    } catch (err) {
      logger.error('Error diagnosing mods:', err)
      return { mods: [], issues: [], scanned: 0 }
    }
  })

  ipcMain.handle('mods:download_info', async (_event, slug?: string): Promise<IModpackDownloadInfo> => {
    try {
      return await getModpackDownloadInfo(slug)
    } catch (err) {
      logger.error('Error reading modpack download info:', err)
      return { totalBytes: 0, neededBytes: 0, fileCount: 0, freeBytes: null }
    }
  })

  ipcMain.handle('mods:set_enabled', async (_event, name: string, enabled: boolean, slug?: string) => {
    try {
      return setModEnabled(name, enabled, slug)
    } catch (err) {
      logger.error('Error toggling mod:', err)
      return false
    }
  })

  ipcMain.handle('mods:open_folder', async (_event, slug?: string) => {
    try {
      const modsDir = getModsDir(slug)
      if (!fs.existsSync(modsDir)) fs.mkdirSync(modsDir, { recursive: true })
      await shell.openPath(modsDir)
      return true
    } catch (err) {
      logger.error('Error opening mods folder:', err)
      return false
    }
  })
}
