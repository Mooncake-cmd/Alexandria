/**
 * Sincronização da organização da biblioteca no site (as regras ficam em core/librarySync): abas,
 * aba/prateleira/Estante de cada livro e livros removidos, pelas Mensagens salvas, em tempo real
 * enquanto o site estiver aberto.
 */
import { localChanges, mergeDocs, planFor, sameDoc, emptyDoc, SYNC_VERSION, type LocalBook, type SyncDoc } from '../core/librarySync'
import { tabOf } from '../core/tabs'
import { addNote, allBookmarks, allItems, allNotes, clearBookTime, clearStatistics, getPref, insertBookmark, isFinished, notifyLibraryChange, onLibraryChange, readingDays, removeBookmark, removeItem, removeNote, renameBookmark, setPref, updateItem, updateNote, type LibraryItem } from '../storage/library'
import { localMarkId, markChanges, markId, markPlan, mergeMarks, mergeResets, mergeStats, noResets, othersBook, othersDays, ownStats, STATS_EVERY, type LocalMark, type SyncResets } from '../core/dataSync'
import { forgetOthers, setOthers } from './remoteStats'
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
  /** Marcadores e anotações que o navegador tinha na última vez. */
  hadMarks?: string[]
  /** Os "zerar" do tempo de leitura já aplicados aqui. */
  appliedResets?: SyncResets
  dataSeeded?: boolean
}

const PENDING = 'syncPendingResets'

/** Id deste navegador para o tempo de leitura (fora dos backups: dois navegadores nunca têm o mesmo). */
async function deviceId(): Promise<string> {
  const saved = await getPref<string>('deviceId')
  if (saved) return saved
  const id = `site-${crypto.getRandomValues(new Uint32Array(2)).reduce((s, n) => s + n.toString(36), '')}`
  await setPref('deviceId', id)
  return id
}

/** Marcadores e anotações deste navegador, pela chave do livro. */
async function localMarks(keyOf: Map<number, string>): Promise<Record<string, LocalMark>> {
  const out: Record<string, LocalMark> = {}
  for (const b of await allBookmarks()) {
    const book = keyOf.get(b.itemId)
    if (book) {
      const m: LocalMark = { book, kind: 'bookmark', name: b.name, excerpt: '', text: '', position: Math.round(b.position), created: b.createdAt }
      out[localMarkId(m)] = m
    }
  }
  for (const n of await allNotes()) {
    const book = keyOf.get(n.itemId)
    if (book) {
      const m: LocalMark = { book, kind: 'note', name: '', excerpt: n.excerpt, text: n.text, position: Math.round(n.position), created: n.createdAt }
      out[localMarkId(m)] = m
    }
  }
  return out
}

/** Pede que o tempo de leitura seja zerado em todos os aparelhos (todo, ou só o do livro). */
export async function requestReset(item: LibraryItem | null) {
  const now = Date.now()
  const current = (await getPref<SyncResets>(PENDING)) ?? noResets()
  const key = item && item.fileSize > 0 ? await bookKey(item.name, item.fileSize) : null
  if (item && !key) return
  await setPref(PENDING, key ? { ...current, books: { ...current.books, [key]: now } } : { ...current, all: now })
  forgetOthers(item?.id ?? null)
  notifyLibraryChange()
  if ((await telegramSettings())?.session) syncNow()
}

/** Tempo dos outros aparelhos para as telas (do espelho), por livro deste navegador. */
async function publishOthers(doc: SyncDoc, ids: Map<string, LibraryItem>) {
  const me = await deviceId()
  const resets = mergeResets(doc.resets ?? noResets(), (await getPref<SyncResets>(PENDING)) ?? noResets())
  const stats = doc.stats ?? {}
  const byItem = new Map<number, number>()
  for (const [key, item] of ids) {
    const s = othersBook(stats, me, resets, key)
    if (s > 0) byItem.set(item.id, s)
  }
  setOthers(othersDays(stats, me, resets), byItem)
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
  const data = await syncData(mirror, base, remote, merged)
  const final = data.doc
  const saved = sameDoc(final, remote) ? final : await writeConfig(api, final)
  const after = await snapshot()
  await setPref(MIRROR, {
    doc: saved, hadKeys: Object.keys(after.books), hadTabs: (await getTabs()).map((t) => t.id), seeded: true, version: SYNC_VERSION,
    hadMarks: Object.keys(await localMarks(new Map([...after.ids].map(([k, i]) => [i.id, k])))), appliedResets: saved.resets ?? noResets(), dataSeeded: true
  } satisfies Mirror)
  await setPref(PENDING, null)
  await publishOthers(saved, after.ids)
  if (data.changedHere) {
    applying = true
    try {
      notifyLibraryChange()
    } finally {
      applying = false
    }
  }
  // Tempo daqui que ficou para depois (publicado no máximo a cada 5 min): outra rodada quando der.
  if (data.waiting) {
    clearTimeout(laterTimer)
    laterTimer = window.setTimeout(() => syncNow(), STATS_EVERY + 1000)
  }
}

let laterTimer = 0

/**
 * Junta marcadores, anotações e tempo: aplica aqui os "zerar" de outros aparelhos, publica o tempo
 * deste navegador e traz os marcadores e anotações dos livros que estão aqui.
 */
async function syncData(mirror: Mirror, base: SyncDoc, remote: SyncDoc, merged: SyncDoc): Promise<{ doc: SyncDoc; changedHere: boolean; waiting: boolean }> {
  const now = Date.now()
  const me = await deviceId()
  const firstTime = !mirror.dataSeeded
  const pending = (await getPref<SyncResets>(PENDING)) ?? noResets()
  const resets = mergeResets(merged.resets ?? noResets(), pending)
  // Na primeira vez, os "zerar" antigos já valeram para o tempo daqui (não apaga nada).
  const applied = firstTime ? resets : mergeResets(mirror.appliedResets ?? noResets(), pending)
  let cleared = false
  applying = true
  try {
    if (resets.all > applied.all) {
      await clearStatistics()
      cleared = true
    }
    const { ids } = await snapshot()
    for (const [key, at] of Object.entries(resets.books)) {
      if (at > Math.max(applied.all, applied.books[key] ?? 0) && at > resets.all) {
        const item = ids.get(key)
        if (item && item.readingSeconds > 0) {
          await clearBookTime(item.id)
          cleared = true
        }
      }
    }
  } finally {
    applying = false
  }
  const { ids } = await snapshot()
  const keyOf = new Map([...ids].map(([k, i]) => [i.id, k]))
  const books = new Set(ids.keys())
  const local = await localMarks(keyOf)
  const marks = markChanges(base.marks ?? {}, local, books, mirror.hadMarks ?? [], now, firstTime)
  const previous = (base.stats ?? {})[me] ?? (remote.stats ?? {})[me]
  const bookSeconds = Object.fromEntries([...ids].map(([k, i]) => [k, i.readingSeconds]))
  const days = await readingDays()
  const own = ownStats(previous, days, bookSeconds, resets, now, cleared || firstTime)
  const waiting = !own && !!previous && ownStats(previous, days, bookSeconds, resets, now, true) !== null
  const stats = own ? { ...(base.stats ?? {}), [me]: own } : base.stats ?? {}
  const doc: SyncDoc = {
    ...merged,
    marks: mergeMarks(marks, remote.marks ?? {}),
    stats: mergeStats(stats, remote.stats ?? {}),
    resets: mergeResets(resets, remote.resets ?? noResets())
  }
  const plan = markPlan(doc.marks ?? {}, local, books)
  applying = true
  try {
    const dbIds = new Map<string, number>()
    for (const b of await allBookmarks()) {
      const k = keyOf.get(b.itemId)
      if (k) dbIds.set(markId(k, 'bookmark', b.createdAt, Math.round(b.position)), b.id)
    }
    for (const n of await allNotes()) {
      const k = keyOf.get(n.itemId)
      if (k) dbIds.set(markId(k, 'note', n.createdAt, Math.round(n.position)), n.id)
    }
    for (const m of plan.add) {
      const item = ids.get(m.book)
      if (!item) continue
      if (m.kind === 'note') await addNote(item.id, m.excerpt, m.text, m.position, m.created)
      else await insertBookmark(item.id, m.name, m.position, m.created)
    }
    for (const id of plan.remove) {
      const dbId = dbIds.get(id)
      if (dbId === undefined) continue
      if (id.startsWith('n:')) await removeNote(dbId)
      else await removeBookmark(dbId)
    }
    for (const m of plan.change) {
      const dbId = dbIds.get(markId(m.book, m.kind, m.created, m.position))
      if (dbId === undefined) continue
      if (m.kind === 'note') await updateNote(dbId, m.text)
      else await renameBookmark(dbId, m.name)
    }
  } finally {
    applying = false
  }
  const othersChanged = JSON.stringify(othersDays(doc.stats ?? {}, me, doc.resets ?? noResets())) !== JSON.stringify(othersDays(base.stats ?? {}, me, base.resets ?? noResets()))
  return { doc, changedHere: cleared || othersChanged || plan.add.length + plan.remove.length + plan.change.length > 0, waiting }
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
  // Tempo dos outros aparelhos já conhecido (do espelho), antes da primeira rodada.
  const mirror = await getPref<Mirror>(MIRROR)
  if (mirror) {
    await publishOthers(mirror.doc, (await snapshot()).ids)
    applying = true
    try {
      notifyLibraryChange()
    } finally {
      applying = false
    }
  }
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
