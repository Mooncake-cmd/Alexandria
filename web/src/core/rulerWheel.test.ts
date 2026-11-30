import { describe, expect, it } from 'vitest'
import { wheelStep } from './rulerWheel'

describe('roda do mouse na régua (modo páginas)', () => {
  const total = 1000
  const band = 50 // min 0.025, max 0.975
  it('anda o mesmo que a roda rolou', () => {
    expect(wheelStep({ fraction: 0.5, over: 0 }, 100, total, band, 150)).toEqual({ fraction: 0.6, over: 0, turn: 0 })
    expect(wheelStep({ fraction: 0.5, over: 0 }, -100, total, band, 150).fraction).toBeCloseTo(0.4)
  })
  it('no fim, continuar rolando vira a página e leva a régua ao topo', () => {
    let s = wheelStep({ fraction: 0.95, over: 0 }, 100, total, band, 150)
    expect(s).toMatchObject({ fraction: 0.975, turn: 0 })
    expect(s.over).toBeCloseTo(75)
    s = wheelStep(s, 100, total, band, 150)
    expect(s).toEqual({ fraction: 0.025, over: 0, turn: 1 })
  })
  it('no topo, rolar para cima volta uma página com a régua embaixo', () => {
    let s = wheelStep({ fraction: 0.025, over: 0 }, -100, total, band, 150)
    expect(s).toMatchObject({ fraction: 0.025, over: -100, turn: 0 })
    s = wheelStep(s, -100, total, band, 150)
    expect(s).toEqual({ fraction: 0.975, over: 0, turn: -1 })
  })
  it('mudar de direção zera o acumulado', () => {
    const s = wheelStep({ fraction: 0.975, over: 120 }, -100, total, band, 150)
    expect(s).toMatchObject({ over: 0, turn: 0 })
    expect(s.fraction).toBeCloseTo(0.875)
  })
})
