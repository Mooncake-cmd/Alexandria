/**
 * Sincronização da organização da biblioteca entre aparelhos (as mesmas regras no app): abas,
 * prateleira, aba e Estante de cada livro, e livros removidos. Fica num arquivo nas Mensagens salvas
 * (alexandria-config.json); cada item tem a hora da última mudança e vale a mais recente.
 *
 * O aparelho guarda o último documento combinado ("espelho") e a lista dos livros que tinha. Uma
 * mudança local é descoberta comparando a biblioteca com o espelho; a remota, combinando o
 * documento que chega com o espelho e aplicando a diferença na biblioteca.
 */
import type { CloudChat } from '../cloud/gramApi'
import type { AppTab, TabType } from './tabs'
import { marksJson, mergeMarks, mergeResets, mergeStats, noResets, parseMarks, parseResets, parseStats, resetsJson, statsJson, type SyncMark, type SyncResets, type SyncStats } from './dataSync'

export interface SyncBook {
  name: string
  size: number
  tab: string
  shelf: string
  finished: boolean
  removed: boolean
  updated: number
}

export interface SyncTab {
  name: string
  type: TabType
  chat: CloudChat | null
  order: number
  deleted: boolean
  updated: number
}

export interface SyncDoc {
  tabs: Record<string, SyncTab>
  books: Record<string, SyncBook>
  /** Marcadores e anotações (ver core/dataSync). */
  marks?: Record<string, SyncMark>
  /** Tempo de leitura publicado por aparelho. */
  stats?: Record<string, SyncStats>
  resets?: SyncResets
}

/** Como um livro está neste aparelho (pela chave nome+tamanho). */
export interface LocalBook {
  name: string
  size: number
  tab: string
  shelf: string
  finished: boolean
}

export const CONFIG_TAG = '#alexandria_config'
export const CONFIG_FILE = 'alexandria-config.json'
/** Hora das entradas criadas na primeira sincronização: qualquer mudança de verdade vale mais. */
export const SEED = 1

export const emptyDoc = (): SyncDoc => ({ tabs: {}, books: {}, marks: {}, stats: {}, resets: noResets() })

export function parseDoc(json: string | null | undefined): SyncDoc {
  if (!json) return emptyDoc()
  try {
    const raw = JSON.parse(json) as Partial<SyncDoc>
    return {
      tabs: raw.tabs && typeof raw.tabs === 'object' ? raw.tabs : {},
      books: raw.books && typeof raw.books === 'object' ? raw.books : {},
      marks: parseMarks(raw.marks),
      stats: parseStats(raw.stats),
      resets: parseResets(raw.resets)
    }
  } catch {
    return emptyDoc()
  }
}

export function serializeDoc(doc: SyncDoc): string {
  const sort = <T>(r: Record<string, T>) => Object.fromEntries(Object.keys(r).sort().map((k) => [k, r[k]]))
  return JSON.stringify({
    format: 'alexandria-config', version: 1, tabs: sort(doc.tabs), books: sort(doc.books),
    marks: marksJson(doc.marks ?? {}), stats: statsJson(doc.stats ?? {}), resets: resetsJson(doc.resets ?? noResets())
  }, null, 1)
}

/**
 * Junta dois documentos: em cada item, vale o mudado por último. Empate: o primeiro, menos numa aba,
 * em que a que tem grupo ganha da que não tem (o grupo é a informação que não se pode perder).
 */
export function mergeDocs(a: SyncDoc, b: SyncDoc): SyncDoc {
  const pick = <T extends { updated: number }>(x: Record<string, T>, y: Record<string, T>, tie: (old: T, other: T) => boolean = () => false) => {
    const out: Record<string, T> = { ...x }
    for (const [k, v] of Object.entries(y)) if (!out[k] || v.updated > out[k].updated || (v.updated === out[k].updated && tie(out[k], v))) out[k] = v
    return out
  }
  return {
    tabs: pick(a.tabs, b.tabs, (old, other) => !old.chat && !!other.chat),
    books: pick(a.books, b.books),
    marks: mergeMarks(a.marks ?? {}, b.marks ?? {}),
    stats: mergeStats(a.stats ?? {}, b.stats ?? {}),
    resets: mergeResets(a.resets ?? noResets(), b.resets ?? noResets())
  }
}

/** Versão das regras da primeira sincronização (subir faz os aparelhos refazerem a primeira vez). */
export const SYNC_VERSION = 2

export const sameDoc = (a: SyncDoc, b: SyncDoc) => serializeDoc(a) === serializeDoc(b)

const sameBook = (e: SyncBook, b: LocalBook) => !e.removed && e.tab === b.tab && e.shelf === b.shelf && e.finished === b.finished
const sameTab = (e: SyncTab, t: AppTab, order: number) =>
  !e.deleted && e.name === t.name && e.type === t.type && (e.chat?.id ?? null) === (t.chat?.id ?? null) && e.order === order

/**
 * Mudanças feitas neste aparelho desde o espelho. [hadKeys]: livros que o aparelho tinha na última
 * sincronização (os que sumiram de lá foram removidos aqui); [hadTabs], o mesmo para as abas.
 * Na primeira vez ([seed]), as entradas novas valem pouco: a organização que já está na nuvem ganha.
 */
export function localChanges(mirror: SyncDoc, books: Record<string, LocalBook>, tabs: AppTab[], hadKeys: string[], hadTabs: string[], now: number, seed = false): { doc: SyncDoc; changed: boolean } {
  const doc: SyncDoc = { ...mirror, tabs: { ...mirror.tabs }, books: { ...mirror.books } }
  let changed = false
  const stamp = seed ? SEED : now
  const had = new Set(hadKeys)
  for (const [key, b] of Object.entries(books)) {
    const e = doc.books[key]
    if (e && sameBook(e, b)) continue
    // Na primeira vez, ou num livro que acabou de chegar (baixado da nuvem), vale o que a nuvem sabe
    // dele (aba, prateleira, Estante). Só um livro removido e importado de novo volta a valer daqui.
    if (e && (seed || (!had.has(key) && !e.removed))) continue
    doc.books[key] = { name: b.name, size: b.size, tab: b.tab, shelf: b.shelf, finished: b.finished, removed: false, updated: stamp }
    changed = true
  }
  for (const key of hadKeys) {
    const e = doc.books[key]
    if (!books[key] && e && !e.removed) {
      doc.books[key] = { ...e, removed: true, updated: now }
      changed = true
    }
  }
  tabs.forEach((t, order) => {
    const e = doc.tabs[t.id]
    if (e && sameTab(e, t, order)) return
    if (seed && e) {
      // Na primeira vez a nuvem ganha, menos quando ela só sabe a aba sem grupo e aqui há um grupo.
      if (e.updated <= SEED && !e.chat && t.chat && e.type === t.type) {
        doc.tabs[t.id] = { ...e, chat: t.chat, updated: SEED + 1 }
        changed = true
      }
      return
    }
    doc.tabs[t.id] = { name: t.name, type: t.type, chat: t.chat, order, deleted: false, updated: stamp }
    changed = true
  })
  const present = new Set(tabs.map((t) => t.id))
  for (const id of hadTabs) {
    const e = doc.tabs[id]
    if (!present.has(id) && e && !e.deleted && id !== 'livros') {
      doc.tabs[id] = { ...e, deleted: true, updated: now }
      changed = true
    }
  }
  return { doc, changed }
}

export interface Plan {
  /** Livros a tirar deste aparelho (removidos em outro). */
  remove: string[]
  /** Livros a reorganizar (aba, prateleira, Estante). */
  update: { key: string; tab: string; shelf: string; finished: boolean }[]
  /** Abas como devem ficar (null: como estão). */
  tabs: AppTab[] | null
}

/** O que mudar neste aparelho para ficar como o documento combinado. */
export function planFor(doc: SyncDoc, books: Record<string, LocalBook>, tabs: AppTab[]): Plan {
  const remove: string[] = []
  const update: Plan['update'] = []
  const liveTabs = Object.entries(doc.tabs).filter(([, t]) => !t.deleted)
  const known = new Set(['livros', ...liveTabs.map(([id]) => id)])
  for (const [key, b] of Object.entries(books)) {
    const e = doc.books[key]
    if (!e) continue
    if (e.removed) remove.push(key)
    else {
      // Livro numa aba apagada (ou ainda desconhecida aqui) fica na principal.
      const tab = known.has(e.tab) ? e.tab : 'livros'
      if (tab !== b.tab || e.shelf !== b.shelf || e.finished !== b.finished) update.push({ key, tab, shelf: e.shelf, finished: e.finished })
    }
  }
  const wanted: AppTab[] = liveTabs
    .sort(([a, x], [b, y]) => (a === 'livros' ? -1 : b === 'livros' ? 1 : x.order - y.order || a.localeCompare(b)))
    .map(([id, t]) => ({ id, name: t.name, type: id === 'livros' ? 'livros' : t.type, chat: t.chat }))
  if (!wanted.some((t) => t.id === 'livros')) {
    const main = tabs.find((t) => t.id === 'livros')
    if (main) wanted.unshift(main)
  }
  const same = wanted.length === tabs.length && wanted.every((t, i) => t.id === tabs[i].id && t.name === tabs[i].name && t.type === tabs[i].type && (t.chat?.id ?? null) === (tabs[i].chat?.id ?? null))
  // Documento sem abas (ainda não sincronizado): as abas daqui ficam como estão.
  return { remove, update, tabs: same || Object.keys(doc.tabs).length === 0 ? null : wanted }
}
