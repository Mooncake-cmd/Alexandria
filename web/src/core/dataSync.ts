/**
 * Marcadores, anotações e tempo de leitura entre aparelhos (as mesmas regras do app, em DataSync.kt).
 * Vão no mesmo arquivo da organização da biblioteca (alexandria-config.json).
 *
 * - Marcadores e anotações: id fixo (livro + hora de criação + posição) e hora da última mudança;
 *   vale a mais recente. Apagar deixa uma marca de "removido".
 * - Tempo de leitura: cada aparelho publica só o próprio tempo (por dia e por livro), e cada um
 *   mostra o seu mais o dos outros.
 * - Zerar as estatísticas (ou o tempo de um livro) vale em todos: fica a hora em `resets`, e cada
 *   aparelho apaga o seu ao ver; o tempo dos outros publicado antes disso deixa de contar.
 */
export type MarkKind = 'bookmark' | 'note'

export interface SyncMark {
  book: string
  kind: MarkKind
  name: string
  excerpt: string
  text: string
  position: number
  created: number
  removed: boolean
  updated: number
}

/** Tempo publicado por um aparelho: segundos por dia e por livro. */
export interface SyncStats {
  updated: number
  days: Record<string, number>
  books: Record<string, number>
}

export interface SyncResets {
  all: number
  books: Record<string, number>
}

/** Marcador ou anotação como está neste aparelho. */
export interface LocalMark {
  book: string
  kind: MarkKind
  name: string
  excerpt: string
  text: string
  position: number
  created: number
}

export const noResets = (): SyncResets => ({ all: 0, books: {} })
export const markId = (book: string, kind: MarkKind, created: number, position: number) => `${kind[0]}:${book.slice(0, 16)}:${created}:${position}`
export const localMarkId = (m: LocalMark) => markId(m.book, m.kind, m.created, m.position)
export const resetFor = (r: SyncResets, key: string) => Math.max(r.all, r.books[key] ?? 0)

/** Hora das entradas criadas na primeira sincronização (como SEED da organização). */
const SEED = 1
/** Intervalo mínimo entre duas publicações do tempo deste aparelho (o tempo muda a cada minuto lido). */
export const STATS_EVERY = 5 * 60_000

// ---------- leitura tolerante do arquivo ----------

const num = (v: unknown) => (typeof v === 'number' && Number.isFinite(v) ? v : 0)
const str = (v: unknown) => (typeof v === 'string' ? v : '')
const obj = (v: unknown): Record<string, unknown> => (v && typeof v === 'object' && !Array.isArray(v) ? (v as Record<string, unknown>) : {})
const numbers = (v: unknown): Record<string, number> => Object.fromEntries(Object.entries(obj(v)).map(([k, x]) => [k, num(x)]))

export function parseMarks(v: unknown): Record<string, SyncMark> {
  const out: Record<string, SyncMark> = {}
  for (const [id, raw] of Object.entries(obj(v))) {
    const m = obj(raw)
    out[id] = {
      book: str(m.book), kind: m.kind === 'note' ? 'note' : 'bookmark', name: str(m.name), excerpt: str(m.excerpt), text: str(m.text),
      position: num(m.position), created: num(m.created), removed: m.removed === true, updated: num(m.updated)
    }
  }
  return out
}

export function parseStats(v: unknown): Record<string, SyncStats> {
  const out: Record<string, SyncStats> = {}
  for (const [device, raw] of Object.entries(obj(v))) {
    const s = obj(raw)
    out[device] = { updated: num(s.updated), days: numbers(s.days), books: numbers(s.books) }
  }
  return out
}

export const parseResets = (v: unknown): SyncResets => ({ all: num(obj(v).all), books: numbers(obj(v).books) })

const sorted = <T>(r: Record<string, T>) => Object.fromEntries(Object.keys(r).sort().map((k) => [k, r[k]]))

/** As mesmas chaves e ordem que o app grava (o arquivo é comparado como texto). */
export function marksJson(marks: Record<string, SyncMark>) {
  return sorted(Object.fromEntries(Object.entries(marks).map(([id, m]) => [id, m.kind === 'note'
    ? { book: m.book, kind: m.kind, position: m.position, created: m.created, removed: m.removed, updated: m.updated, excerpt: m.excerpt, text: m.text }
    : { book: m.book, kind: m.kind, position: m.position, created: m.created, removed: m.removed, updated: m.updated, name: m.name }])))
}
export const statsJson = (stats: Record<string, SyncStats>) =>
  sorted(Object.fromEntries(Object.entries(stats).map(([d, s]) => [d, { updated: s.updated, days: sorted(s.days), books: sorted(s.books) }])))
export const resetsJson = (r: SyncResets) => ({ all: r.all, books: sorted(r.books) })

// ---------- junção ----------

function latest<T extends { updated: number }>(a: Record<string, T>, b: Record<string, T>): Record<string, T> {
  const out = { ...a }
  for (const [k, v] of Object.entries(b)) if (!out[k] || v.updated > out[k].updated) out[k] = v
  return out
}
export const mergeMarks = latest<SyncMark>
export const mergeStats = latest<SyncStats>

export function mergeResets(a: SyncResets, b: SyncResets): SyncResets {
  const books = { ...a.books }
  for (const [k, v] of Object.entries(b.books)) books[k] = Math.max(books[k] ?? 0, v)
  return { all: Math.max(a.all, b.all), books }
}

// ---------- marcadores e anotações ----------

const sameContent = (e: SyncMark, m: LocalMark) => !e.removed && e.name === m.name && e.excerpt === m.excerpt && e.text === m.text

/**
 * Mudanças de marcadores e anotações feitas aqui desde o espelho. `hadMarks`: ids que o aparelho
 * tinha na última vez (os que sumiram foram apagados aqui, se o livro ainda está aqui). Na primeira
 * vez (`seed`) nada é apagado e o que já está na nuvem ganha.
 */
export function markChanges(mirror: Record<string, SyncMark>, local: Record<string, LocalMark>, books: Set<string>, hadMarks: string[], now: number, seed: boolean): Record<string, SyncMark> {
  const out = { ...mirror }
  for (const [id, m] of Object.entries(local)) {
    const e = out[id]
    if (e && (e.removed || seed || sameContent(e, m))) continue
    out[id] = { ...m, removed: false, updated: seed ? SEED : now }
  }
  if (!seed) for (const id of hadMarks) {
    const e = out[id]
    if (e && !local[id] && !e.removed && books.has(e.book)) out[id] = { ...e, removed: true, updated: now }
  }
  return out
}

export interface MarkPlan {
  add: SyncMark[]
  remove: string[]
  change: SyncMark[]
}

/** O que mudar aqui para os marcadores e anotações ficarem como no documento (só nos livros daqui). */
export function markPlan(marks: Record<string, SyncMark>, local: Record<string, LocalMark>, books: Set<string>): MarkPlan {
  const plan: MarkPlan = { add: [], remove: [], change: [] }
  for (const [key, e] of Object.entries(marks)) {
    if (!books.has(e.book)) continue
    // O id é sempre o calculado dos dados (um id diferente no arquivo não duplica marcadores).
    const id = markId(e.book, e.kind, e.created, e.position)
    if (id !== key && marks[id]) continue
    const mine = local[id]
    if (e.removed) {
      if (mine) plan.remove.push(id)
    } else if (!mine) plan.add.push(e)
    else if (!sameContent(e, mine)) plan.change.push(e)
  }
  return plan
}

// ---------- tempo de leitura ----------

const sameNumbers = (a: Record<string, number>, b: Record<string, number>) =>
  Object.keys(a).length === Object.keys(b).length && Object.entries(a).every(([k, v]) => b[k] === v)
const positive = (r: Record<string, number>) => Object.fromEntries(Object.entries(r).filter(([, v]) => v > 0))

/**
 * O tempo que este aparelho publica. Livros que não estão mais aqui guardam o que já tinham
 * publicado, menos os zerados depois disso. Null: não publicar agora (nada mudou, ou mudou há menos
 * de STATS_EVERY e não é urgente).
 */
export function ownStats(previous: SyncStats | undefined, days: Record<string, number>, books: Record<string, number>, resets: SyncResets, now: number, urgent: boolean): SyncStats | null {
  const keep: Record<string, number> = {}
  if (previous) for (const [k, v] of Object.entries(previous.books)) if (!(k in books) && v > 0 && resetFor(resets, k) <= previous.updated) keep[k] = v
  const newBooks = { ...keep, ...positive(books) }
  const newDays = positive(days)
  if (previous && sameNumbers(previous.days, newDays) && sameNumbers(previous.books, newBooks)) return null
  const newDay = !previous || Object.keys(newDays).some((d) => !(d in previous.days))
  if (previous && !urgent && !newDay && now - previous.updated < STATS_EVERY) return null
  return { updated: now, days: newDays, books: newBooks }
}

/** Tempo dos outros aparelhos que ainda vale (publicado depois do último "zerar"). */
export function othersDays(stats: Record<string, SyncStats>, me: string, resets: SyncResets): Record<string, number> {
  const out: Record<string, number> = {}
  for (const [device, s] of Object.entries(stats)) {
    if (device === me || s.updated < resets.all) continue
    for (const [day, sec] of Object.entries(s.days)) out[day] = (out[day] ?? 0) + sec
  }
  return out
}

export function othersBook(stats: Record<string, SyncStats>, me: string, resets: SyncResets, key: string): number {
  const since = resetFor(resets, key)
  let total = 0
  for (const [device, s] of Object.entries(stats)) if (device !== me && s.updated >= since) total += s.books[key] ?? 0
  return total
}

/** Dias daqui somados aos dos outros aparelhos. */
export function withOthers(local: Record<string, number>, others: Record<string, number>): Record<string, number> {
  const out = { ...local }
  for (const [day, sec] of Object.entries(others)) out[day] = (out[day] ?? 0) + sec
  return out
}
