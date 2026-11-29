import { describe, expect, it } from 'vitest'
import { localMarkId, markChanges, markId, markPlan, othersBook, othersDays, ownStats, withOthers, type LocalMark, type SyncStats } from './dataSync'
import { mergeDocs, parseDoc, serializeDoc, emptyDoc } from './librarySync'

const book = 'livro-a'
const mark = (name: string, created = 100, position = 50): LocalMark => ({ book, kind: 'bookmark', name, excerpt: '', text: '', position, created })
const note = (text: string): LocalMark => ({ book, kind: 'note', name: '', excerpt: 'trecho', text, position: 70, created: 200 })

describe('marcadores e anotações entre aparelhos (as mesmas regras do app)', () => {
  it('criados, renomeados e apagados aqui', () => {
    const m = mark('Marcador 1')
    const n = note('minha nota')
    const doc = markChanges({}, { [localMarkId(m)]: m, [localMarkId(n)]: n }, new Set([book]), [], 1000, false)
    expect(Object.keys(doc).sort()).toEqual([localMarkId(m), localMarkId(n)].sort())
    const renamed = mark('Capítulo 3')
    const doc2 = markChanges(doc, { [localMarkId(renamed)]: renamed, [localMarkId(n)]: n }, new Set([book]), Object.keys(doc), 2000, false)
    expect(doc2[localMarkId(m)]).toMatchObject({ name: 'Capítulo 3', updated: 2000 })
    const doc3 = markChanges(doc2, { [localMarkId(n)]: n }, new Set([book]), Object.keys(doc), 3000, false)
    expect(doc3[localMarkId(m)].removed).toBe(true)
    // O livro saiu deste aparelho (os marcadores foram junto): não apaga na nuvem.
    expect(Object.values(markChanges(doc2, {}, new Set(), Object.keys(doc), 3000, false)).some((x) => x.removed)).toBe(false)
    // Primeira vez: nada é apagado.
    expect(Object.values(markChanges(doc2, {}, new Set([book]), Object.keys(doc), 3000, true)).some((x) => x.removed)).toBe(false)
  })

  it('o plano traz só os dos livros daqui e segue renomear e apagar', () => {
    const m = mark('Marcador 1')
    const other: LocalMark = { book: 'livro-b', kind: 'bookmark', name: 'X', excerpt: '', text: '', position: 1, created: 5 }
    const doc = markChanges({}, { [localMarkId(m)]: m, [localMarkId(other)]: other }, new Set([book, 'livro-b']), [], 1000, false)
    expect(markPlan(doc, {}, new Set([book])).add.map((x) => markId(x.book, x.kind, x.created, x.position))).toEqual([localMarkId(m)])
    const id = localMarkId(m)
    expect(markPlan({ ...doc, [id]: { ...doc[id], name: 'Novo', updated: 2000 } }, { [id]: m }, new Set([book])).change[0].name).toBe('Novo')
    expect(markPlan({ ...doc, [id]: { ...doc[id], removed: true, updated: 2000 } }, { [id]: m }, new Set([book])).remove).toEqual([id])
  })
})

describe('tempo de leitura por aparelho', () => {
  it('publica no máximo a cada 5 minutos, menos se urgente ou num dia novo', () => {
    const none = { all: 0, books: {} }
    const first = ownStats(undefined, { '2026-11-28': 600 }, { [book]: 600 }, none, 1_000_000, false)!
    expect(first.books[book]).toBe(600)
    expect(ownStats(first, { '2026-11-28': 660 }, { [book]: 660 }, none, 1_060_000, false)).toBeNull()
    expect(ownStats(first, { '2026-11-28': 660 }, { [book]: 660 }, none, 1_060_000, true)!.books[book]).toBe(660)
    expect(ownStats(first, { '2026-11-28': 600, '2026-11-29': 60 }, { [book]: 660 }, none, 1_060_000, false)).not.toBeNull()
    expect(ownStats(first, { '2026-11-28': 600 }, { [book]: 600 }, none, 9_000_000, true)).toBeNull()
    expect(ownStats(first, { '2026-11-28': 600, '2026-11-29': 1 }, {}, none, 2_000_000, true)!.books[book]).toBe(600)
    expect(ownStats(first, { '2026-11-28': 600, '2026-11-29': 1 }, {}, { all: 0, books: { [book]: 1_500_000 } }, 2_000_000, true)!.books[book]).toBeUndefined()
  })

  it('os outros aparelhos somam, menos o publicado antes de zerar', () => {
    const stats: Record<string, SyncStats> = {
      eu: { updated: 5000, days: { '2026-11-28': 300 }, books: { [book]: 300 } },
      pc: { updated: 5000, days: { '2026-11-28': 600, '2026-11-27': 900 }, books: { [book]: 1500 } },
      velho: { updated: 1000, days: { '2026-11-01': 900 }, books: { [book]: 900 } }
    }
    const resets = { all: 2000, books: {} }
    expect(othersDays(stats, 'eu', resets)).toEqual({ '2026-11-28': 600, '2026-11-27': 900 })
    expect(othersBook(stats, 'eu', resets, book)).toBe(1500)
    expect(othersBook(stats, 'eu', { all: 2000, books: { [book]: 6000 } }, book)).toBe(0)
    expect(withOthers({ '2026-11-28': 300 }, othersDays(stats, 'eu', resets))).toEqual({ '2026-11-28': 900, '2026-11-27': 900 })
  })

  it('o arquivo guarda e junta marcadores, tempo e "zerar"; arquivo antigo continua lendo', () => {
    const m = mark('Marcador 1')
    const doc = {
      ...emptyDoc(),
      marks: markChanges({}, { [localMarkId(m)]: m }, new Set([book]), [], 1000, false),
      stats: { 'app-1': { updated: 1000, days: { '2026-11-28': 60 }, books: { [book]: 60 } } },
      resets: { all: 10, books: { [book]: 20 } }
    }
    const back = parseDoc(serializeDoc(doc))
    expect(back.marks).toEqual(doc.marks)
    expect(back.stats).toEqual(doc.stats)
    expect(back.resets).toEqual(doc.resets)
    const id = localMarkId(m)
    const merged = mergeDocs(doc, {
      ...back,
      marks: { [id]: { ...back.marks![id], name: 'Novo', updated: 5000 } },
      stats: { 'app-1': { updated: 900, days: {}, books: {} }, pc: { updated: 2000, days: { '2026-11-28': 30 }, books: {} } },
      resets: { all: 5, books: { [book]: 40 } }
    })
    expect(merged.marks![id].name).toBe('Novo')
    expect(merged.stats!['app-1'].days['2026-11-28']).toBe(60)
    expect(Object.keys(merged.stats!).sort()).toEqual(['app-1', 'pc'])
    expect(merged.resets).toEqual({ all: 10, books: { [book]: 40 } })
    expect(parseDoc('{"tabs":{},"books":{}}').marks).toEqual({})
  })
})
