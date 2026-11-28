/**
 * Sincronização da organização da biblioteca no site (as regras ficam em core/librarySync): abas,
 * aba/prateleira/Estante de cada livro e livros removidos, pelas Mensagens salvas, em tempo real
 * enquanto o site estiver aberto.
 */
import { localChanges, mergeDocs, planFor, sameDoc, emptyDoc, SYNC_VERSION, type LocalBook, type SyncDoc } from '../core/librarySync'
import { tabOf } from '../core/tabs'
import { allItems, getPref, isFinished, onLibraryChange, removeItem, setPref, updateItem, type LibraryItem } from '../storage/library'
import { getTabs, onTabsChange, saveTabs } from '../storage/tabs'
import { bookKey } from '../storage/sync'
import { readConfig, writeConfig } from './telegramCloud'
import { savedApi, telegramSettings, watchConfigChanges } from './cloud'
import { cloudOff, sendingFinished, sendingStarted } from './status'

interface Mirror {
  doc: SyncDoc
  hadKeys: string[]
  hadTabs: string[]
  seeded: boolean
  /** Regras da primeira sincronização usadas (versões antigas refazem a primeira vez). */
  version?: number
}

const MIRROR = 'syncMirror'

async function snapshot(): Promise<{ books: Record<string, LocalBook>; ids: Map<string, LibraryItem> }> {
  const books: Record<string, LocalBook> = {}
  const ids = new Map<string, LibraryItem>()
  for (const item of await allItems()) {
    if (item.fileSize <= 0) continue
    const key = await bookKey(item.name, item.fileSize)
    books[key] = { name: item.name, size: item.fileSize, tab: tabOf(item), shelf: item.shelf, finished: isFinished(item) }
    ids.set(key, item)
  }
  return { books, ids }
}

let running: Promise<void> | null = null
let again = false
/** Enquanto aplica o que veio de fora, as mudanças na biblioteca não contam como locais. */
let applying = false

/** Uma rodada: junta o daqui com o da nuvem, aplica a diferença e grava se precisar. */
export function syncNow(): Promise<void> {
  if (running) {
    again = true
    return running
  }
  running = (async () => {
    try {
      if (!(await telegramSettings())?.session) return cloudOff()
      do {
        again = false
        sendingStarted()
        try {
          await round()
          sendingFinished()
        } catch (e) {
          sendingFinished(e)
          throw e
        }
      } while (again)
    } catch (e) {
      console.warn('Sincronização da biblioteca:', e)
    } finally {
      running = null
    }
  })()
  return running
}

async function round() {
  if (!(await telegramSettings())?.session) return
  const api = await savedApi()
  if (!api) return
  const mirror = (await getPref<Mirror>(MIRROR)) ?? { doc: emptyDoc(), hadKeys: [], hadTabs: [], seeded: false }
  const [{ books, ids }, tabs, remote] = await Promise.all([snapshot(), getTabs(), readConfig(api)])
  // Primeira vez (ou regras novas): compara com o que já está na nuvem, para a nuvem ganhar.
  const seed = !mirror.seeded || (mirror.version ?? 1) < SYNC_VERSION
  const base = seed ? mergeDocs(remote, mirror.doc) : mirror.doc
  const mine = localChanges(base, books, tabs, seed ? [] : mirror.hadKeys, seed ? [] : mirror.hadTabs, Date.now(), seed).doc
  const merged = mergeDocs(mine, remote)
  const plan = planFor(merged, books, tabs)
  applying = true
  try {
    if (plan.tabs) await saveTabs(plan.tabs)
    for (const u of plan.update) {
      const item = ids.get(u.key)
      if (item) await updateItem(item.id, () => ({ tab: u.tab === 'livros' ? undefined : u.tab, shelf: u.shelf, finishedAt: u.finished ? item.finishedAt || Date.now() : 0 }))
    }
    for (const key of plan.remove) {
      const item = ids.get(key)
      if (item) await removeItem(item.id)
    }
  } finally {
    applying = false
  }
  const saved = sameDoc(merged, remote) ? merged : await writeConfig(api, merged)
  const after = await snapshot()
  await setPref(MIRROR, { doc: saved, hadKeys: Object.keys(after.books), hadTabs: (await getTabs()).map((t) => t.id), seeded: true, version: SYNC_VERSION } satisfies Mirror)
}

let started = false
let stopWatch: (() => void) | null = null

/** Liga a sincronização (ao abrir o site e depois de entrar no Telegram). */
export async function startSiteSync() {
  if (started || !(await telegramSettings())?.session) return
  started = true
  let timer = 0
  const soon = () => {
    if (applying) return
    clearTimeout(timer)
    timer = window.setTimeout(() => syncNow(), 1500)
  }
  onLibraryChange(soon)
  onTabsChange(soon)
  let lastFocus = 0
  window.addEventListener('focus', () => {
    if (Date.now() - lastFocus < 30_000) return
    lastFocus = Date.now()
    syncNow()
  })
  await syncNow()
  try {
    stopWatch = await watchConfigChanges(() => syncNow())
  } catch {
    // Sem o aviso em tempo real, a sincronização continua ao abrir e ao voltar para a janela.
  }
}

export function stopSiteSync() {
  stopWatch?.()
  stopWatch = null
}
