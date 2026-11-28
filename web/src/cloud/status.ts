/**
 * Estado da nuvem para o ícone discreto do cabeçalho: enviando, tudo enviado (com a hora) ou erro.
 * Conta os envios em andamento (posição de leitura, organização, livros) para o "enviado" só
 * aparecer quando todos terminarem.
 */
export type CloudState = 'off' | 'sending' | 'ok' | 'error'

export interface CloudStatus {
  state: CloudState
  /** Hora do último envio terminado (ou do erro). */
  at: number
  message?: string
}

let status: CloudStatus = { state: 'off', at: 0 }
let pending = 0
const listeners = new Set<(s: CloudStatus) => void>()

function set(next: CloudStatus) {
  status = next
  listeners.forEach((l) => l(status))
}

export function onCloudStatus(listener: (s: CloudStatus) => void): () => void {
  listeners.add(listener)
  listener(status)
  return () => listeners.delete(listener)
}

export const cloudStatus = () => status

/** Um envio começou. */
export function sendingStarted() {
  pending++
  set({ ...status, state: 'sending' })
}

/** Um envio terminou ([error] se falhou). */
export function sendingFinished(error?: unknown) {
  pending = Math.max(0, pending - 1)
  if (error) set({ state: 'error', at: Date.now(), message: error instanceof Error ? error.message : String(error) })
  else if (pending === 0) set({ state: 'ok', at: Date.now() })
}

/** Acompanha um envio: marca o começo e o fim (com erro, se houver) e devolve o resultado. */
export async function tracked<T>(work: () => Promise<T>): Promise<T> {
  sendingStarted()
  try {
    const result = await work()
    sendingFinished()
    return result
  } catch (e) {
    sendingFinished(e)
    throw e
  }
}

/** Sem nuvem ligada: o ícone some. */
export function cloudOff() {
  pending = 0
  set({ state: 'off', at: 0 })
}
