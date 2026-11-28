import 'fake-indexeddb/auto'
import { beforeEach, describe, expect, it } from 'vitest'
import { Blob as NodeBlob } from 'node:buffer'
import { closeDb, DB_NAME } from '../storage/db'
import { addBook, allItems, removeItem, setPref, setShelf } from '../storage/library'
import { getTabs, saveTabs } from '../storage/tabs'
import { bookKey } from '../storage/sync'
import { saveTelegram, setTelegramApiFactory } from './cloud'
import { readConfig, writeConfig, type TgApi, type TgMessage } from './telegramCloud'
import { syncNow } from './siteSync'
import { serializeDoc } from '../core/librarySync'

const blob = (text: string) => new NodeBlob([text]) as unknown as Blob

/** Mensagens salvas de mentira (o "outro aparelho" escreve direto nelas). */
function saved() {
  const messages: (TgMessage & { bytes: Uint8Array })[] = []
  let id = 0
  const api: TgApi = {
    files: async () => messages.map(({ bytes: _b, ...m }) => m),
    search: async (tag) => messages.filter((m) => m.caption.includes(tag)).map(({ bytes: _b, ...m }) => m),
    upload: async (name, bytes, caption) => {
      const m = { id: ++id, caption, fileName: name, size: bytes.byteLength, date: 1000 + id, bytes: bytes.slice() }
      messages.push(m)
      const { bytes: _b, ...meta } = m
      return meta
    },
    download: async (mid) => messages.find((m) => m.id === mid)!.bytes,
    remove: async (ids) => ids.forEach((i) => messages.splice(messages.findIndex((m) => m.id === i), 1))
  }
  return { api, messages }
}

beforeEach(async () => {
  await closeDb()
  await new Promise<void>((resolve) => {
    const r = indexedDB.deleteDatabase(DB_NAME)
    r.onsuccess = r.onerror = r.onblocked = () => resolve()
  })
})

describe('sincronização da biblioteca no site', () => {
  it('recebe as abas e a organização do celular e envia as mudanças daqui', async () => {
    const cloud = saved()
    setTelegramApiFactory(async () => cloud.api)
    await saveTelegram({ apiId: 1, apiHash: 'x', session: 's', name: 'Eu' })
    const { item } = await addBook('Moby.epub', 'epub', blob('1234567890'))
    const key = await bookKey('Moby.epub', 10)
    // O celular já tinha gravado: aba de filmes e o livro na prateleira "Clássicos", concluído.
    await writeConfig(cloud.api, {
      tabs: { livros: { name: 'Livros', type: 'livros', chat: null, order: 0, deleted: false, updated: 50 }, filmes: { name: 'Filmes', type: 'filmes', chat: { id: '8', accessHash: '1', title: 'F' }, order: 1, deleted: false, updated: 50 } },
      books: { [key]: { name: 'Moby.epub', size: 10, tab: 'livros', shelf: 'Clássicos', finished: true, removed: false, updated: 50 } }
    })
    await syncNow()
    expect((await getTabs()).map((t) => t.id)).toEqual(['livros', 'filmes'])
    const [after] = await allItems()
    expect(after).toMatchObject({ id: item.id, shelf: 'Clássicos' })
    expect(after.finishedAt).toBeGreaterThan(0)

    // Mudança aqui: outra prateleira; vai para a nuvem com hora nova.
    await setShelf(item.id, 'Releituras')
    await syncNow()
    expect((await readConfig(cloud.api)).books[key]).toMatchObject({ shelf: 'Releituras' })
    expect(cloud.messages.filter((m) => m.fileName === 'alexandria-config.json')).toHaveLength(1)

    // O celular removeu o livro: sai daqui também.
    const doc = await readConfig(cloud.api)
    await writeConfig(cloud.api, { ...doc, books: { [key]: { ...doc.books[key], removed: true, updated: Date.now() + 1000 } } })
    await syncNow()
    expect(await allItems()).toHaveLength(0)
    setTelegramApiFactory(null)
  })

  it('remover aqui marca o livro como removido para os outros aparelhos; apagar aba também', async () => {
    const cloud = saved()
    setTelegramApiFactory(async () => cloud.api)
    await saveTelegram({ apiId: 1, apiHash: 'x', session: 's', name: 'Eu' })
    await saveTabs([...(await getTabs()), { id: 'hqs', name: 'HQs', type: 'livros', chat: null }])
    const { item } = await addBook('Watchmen.cbz', 'cbz', blob('abc'), Date.now(), 'hqs')
    await syncNow()
    const key = await bookKey('Watchmen.cbz', 3)
    expect((await readConfig(cloud.api)).books[key]).toMatchObject({ tab: 'hqs', removed: false })
    await removeItem(item.id)
    await saveTabs((await getTabs()).filter((t) => t.id !== 'hqs'))
    await syncNow()
    const doc = await readConfig(cloud.api)
    expect(doc.books[key].removed).toBe(true)
    expect(doc.tabs.hqs.deleted).toBe(true)
    expect(serializeDoc(doc)).toContain('"format": "alexandria-config"')
    await setPref('syncMirror', null)
    setTelegramApiFactory(null)
  })
})
