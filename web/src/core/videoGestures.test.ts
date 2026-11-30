import { describe, expect, it } from 'vitest'
import { scrubTarget, signedClock, skipTarget, zone } from './videoGestures'

describe('gestos do player (como no app)', () => {
  it('terços da tela', () => {
    expect(zone(10, 900)).toBe(-1)
    expect(zone(450, 900)).toBe(0)
    expect(zone(880, 900)).toBe(1)
  })
  it('pula 10 s sem passar das pontas', () => {
    expect(skipTarget(30, 1, 600)).toBe(40)
    expect(skipTarget(5, -1, 600)).toBe(0)
    expect(skipTarget(595, 1, 600)).toBe(600)
  })
  it('arrastar: a largura vale 2 minutos', () => {
    expect(scrubTarget(100, 450, 900, 1000)).toBe(160)
    expect(scrubTarget(100, -900, 900, 1000)).toBe(0)
    expect(signedClock(35)).toBe('+0:35')
    expect(signedClock(-65)).toBe('−1:05')
  })
})
