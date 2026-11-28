import { describe, expect, it } from 'vitest'
import { emptyDoc, localChanges, mergeDocs, parseDoc, planFor, serializeDoc, SEED, type LocalBook } from './librarySync'
import type { AppTab } from './tabs'

const main: AppTab = { id: 'livros', name: 'Livros', type: 'livros', chat: null }
const filmes: AppTab = { id: 'filmes', name: 'Filmes', type: 'filmes', chat: { id: '8', accessHash: '1', title: 'F' } }
const book = (tab = 'livros', shelf = '', finished = false): LocalBook => ({ name: 'Moby.epub', size: 10, tab, shelf, finished })

describe('sincronização da biblioteca', () => {
  it('primeira vez: entradas valem pouco; a organização que já está na nuvem ganha', () => {
    const phone = localChanges(emptyDoc(), { k: book('livros', 'Clássicos') }, [main, filmes], [], [], 5000).doc
    expect(phone.books.k.updated).toBe(5000)
    const pc = localChanges(phone, { k: book() }, [main], [], [], 9000, true)
    // O computador, chegando agora, não desfaz a prateleira nem apaga a aba de filmes.
    expect(pc.doc.books.k).toMatchObject({ shelf: 'Clássicos', updated: 5000 })
    expect(pc.doc.tabs.filmes.deleted).toBe(false)
    const plan = planFor(pc.doc, { k: book() }, [main])
    expect(plan.update).toEqual([{ key: 'k', tab: 'livros', shelf: 'Clássicos', finished: false }])
    expect(plan.tabs?.map((t) => t.id)).toEqual(['livros', 'filmes'])
  })

  it('mudanças daqui ganham hora nova; remover e apagar aba viram marcas', () => {
    const mirror = localChanges(emptyDoc(), { k: book(), j: { ...book(), name: 'Outro.pdf' } }, [main, filmes], [], [], 100, true).doc
    expect(mirror.books.k.updated).toBe(SEED)
    const after = localChanges(mirror, { k: book('livros', 'Estudo', true) }, [main], ['k', 'j'], ['livros', 'filmes'], 200)
    expect(after.changed).toBe(true)
    expect(after.doc.books.k).toMatchObject({ shelf: 'Estudo', finished: true, updated: 200 })
    expect(after.doc.books.j).toMatchObject({ removed: true, updated: 200 })
    expect(after.doc.tabs.filmes).toMatchObject({ deleted: true, updated: 200 })
    // Nada mudou: nada a enviar.
    expect(localChanges(after.doc, { k: book('livros', 'Estudo', true) }, [main], ['k'], ['livros'], 300).changed).toBe(false)
  })

  it('combina pelo mais recente e aplica: remoção, aba, prateleira, Estante e abas', () => {
    const a = parseDoc(serializeDoc({ tabs: { filmes: { name: 'Filmes', type: 'filmes', chat: null, order: 1, deleted: false, updated: 10 } }, books: { k: { ...book(), removed: false, updated: 10 }, j: { ...book(), removed: false, updated: 10 } } }))
    const b = { tabs: { filmes: { name: 'Cinema', type: 'filmes' as const, chat: null, order: 1, deleted: false, updated: 20 }, hqs: { name: 'HQs', type: 'livros' as const, chat: null, order: 2, deleted: false, updated: 20 } }, books: { k: { ...book('hqs', 'Marvel', true), removed: false, updated: 20 }, j: { ...book(), removed: true, updated: 5 } } }
    const merged = mergeDocs(a, b)
    expect(merged.tabs.filmes.name).toBe('Cinema')
    expect(merged.books.j.removed).toBe(false)
    const plan = planFor(merged, { k: book(), j: book() }, [main])
    expect(plan.update).toEqual([{ key: 'k', tab: 'hqs', shelf: 'Marvel', finished: true }])
    expect(plan.remove).toEqual([])
    expect(plan.tabs?.map((t) => `${t.id}:${t.name}`)).toEqual(['livros:Livros', 'filmes:Cinema', 'hqs:HQs'])
    const removal = planFor(mergeDocs(merged, { tabs: {}, books: { j: { ...book(), removed: true, updated: 99 } } }), { j: book() }, [main])
    expect(removal.remove).toEqual(['j'])
  })

  it('livro baixado da nuvem assume a aba e a prateleira de lá; removido e importado de novo volta a valer', () => {
    const doc = { tabs: {}, books: { k: { ...book('hqs', 'Marvel'), removed: false, updated: 50 }, j: { ...book(), removed: true, updated: 50 } } }
    const r = localChanges(doc, { k: book(), j: book('livros', 'Nova') }, [main], [], [], 900)
    expect(r.doc.books.k).toMatchObject({ tab: 'hqs', shelf: 'Marvel', updated: 50 })
    expect(r.doc.books.j).toMatchObject({ removed: false, shelf: 'Nova', updated: 900 })
  })

  it('livro numa aba apagada vai para a principal; documento estragado vira vazio', () => {
    const doc = { tabs: { hqs: { name: 'HQs', type: 'livros' as const, chat: null, order: 1, deleted: true, updated: 9 } }, books: { k: { ...book('hqs'), removed: false, updated: 9 } } }
    expect(planFor(doc, { k: book('hqs') }, [main, { id: 'hqs', name: 'HQs', type: 'livros', chat: null }])).toEqual({ remove: [], update: [{ key: 'k', tab: 'livros', shelf: '', finished: false }], tabs: [main] })
    expect(parseDoc('{lixo')).toEqual(emptyDoc())
  })
})
