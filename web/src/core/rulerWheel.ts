/**
 * Roda do mouse movendo a régua no modo páginas (como o deslizar no app): a régua anda o mesmo que a
 * roda rolou. Na borda, o que a roda continuar rolando se acumula; passando de `overshoot` pixels, a
 * página vira e a régua vai para o outro lado (topo ao avançar, embaixo ao voltar).
 */
export interface WheelState {
  /** Centro da faixa, como fração da altura. */
  fraction: number
  /** Pixels rolados além da borda, ainda sem virar a página (+ embaixo, − em cima). */
  over: number
}

export function wheelStep(state: WheelState, delta: number, total: number, band: number, overshoot: number): WheelState & { turn: 0 | 1 | -1 } {
  if (total <= 0) return { ...state, turn: 0 }
  const min = Math.min(0.5, band / 2 / total)
  const max = 1 - min
  const next = state.fraction + delta / total
  if (next > max && delta > 0) {
    const over = Math.max(0, state.over) + (next - Math.max(state.fraction, max)) * total
    return over >= overshoot ? { fraction: min, over: 0, turn: 1 } : { fraction: max, over, turn: 0 }
  }
  if (next < min && delta < 0) {
    const over = Math.min(0, state.over) - (Math.min(state.fraction, min) - next) * total
    return -over >= overshoot ? { fraction: max, over: 0, turn: -1 } : { fraction: min, over, turn: 0 }
  }
  return { fraction: Math.min(max, Math.max(min, next)), over: 0, turn: 0 }
}

/** Pixels de uma rolagem da roda (o Firefox pode mandar em linhas ou páginas). */
export const wheelPixels = (e: WheelEvent, pageHeight: number) => e.deltaY * (e.deltaMode === 1 ? 16 : e.deltaMode === 2 ? pageHeight : 1)
