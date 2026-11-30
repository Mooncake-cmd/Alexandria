/**
 * Gestos do player de vídeo (as mesmas regras do app, VideoGestures): toque duplo à esquerda volta
 * 10 s, à direita avança 10 s, no meio pausa; arrastar para os lados anda no vídeo (a largura da tela
 * vale 2 minutos).
 */
export const SKIP_SECONDS = 10
export const SCRUB_WIDTH_SECONDS = 120

/** Terço da tela: −1 esquerda, 0 meio, 1 direita. */
export function zone(x: number, width: number): -1 | 0 | 1 {
  if (width <= 0) return 0
  return x < width / 3 ? -1 : x > (width * 2) / 3 ? 1 : 0
}

export function skipTarget(current: number, direction: -1 | 1, duration: number): number {
  const end = Number.isFinite(duration) && duration > 0 ? duration : Infinity
  return Math.min(end, Math.max(0, current + direction * SKIP_SECONDS))
}

/** Para onde o arrasto leva: o ponto de partida mais a fração da largura × 2 minutos. */
export function scrubTarget(start: number, dx: number, width: number, duration: number): number {
  if (width <= 0) return start
  const end = Number.isFinite(duration) && duration > 0 ? duration : Infinity
  return Math.min(end, Math.max(0, start + (dx / width) * SCRUB_WIDTH_SECONDS))
}

/** "+0:35" / "−1:05". */
export function signedClock(seconds: number): string {
  const s = Math.round(Math.abs(seconds))
  return `${seconds < 0 ? '−' : '+'}${Math.floor(s / 60)}:${String(s % 60).padStart(2, '0')}`
}
