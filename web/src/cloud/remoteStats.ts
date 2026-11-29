/**
 * Tempo de leitura dos outros aparelhos (vem da sincronização, ver core/dataSync): guardado em
 * memória para as telas somarem ao tempo deste navegador sem esperar a nuvem.
 */
import { withOthers } from '../core/dataSync'
import { readingDays, type LibraryItem } from '../storage/library'

let days: Record<string, number> = {}
let byItem = new Map<number, number>()

export function setOthers(nextDays: Record<string, number>, nextByItem: Map<number, number>) {
  days = nextDays
  byItem = nextByItem
}

/** Esquece o tempo dos outros (todo, ou só o de um livro) logo ao zerar, antes de a nuvem saber. */
export function forgetOthers(itemId: number | null) {
  if (itemId === null) {
    days = {}
    byItem = new Map()
  } else byItem.delete(itemId)
}

/** Segundos lidos deste livro: os daqui mais os dos outros aparelhos. */
export const secondsOf = (item: LibraryItem) => item.readingSeconds + (byItem.get(item.id) ?? 0)

/** Segundos por dia: os daqui mais os dos outros aparelhos. */
export const allReadingDays = async () => withOthers(await readingDays(), days)
