import { describe, expect, it } from 'vitest'
import { cloudOff, cloudStatus, onCloudStatus, sendingFinished, sendingStarted, tracked } from './status'

describe('estado da nuvem (ícone do cabeçalho)', () => {
  it('enviando enquanto houver envio; "enviado" só quando todos terminam; erro aparece', async () => {
    cloudOff()
    const seen: string[] = []
    const stop = onCloudStatus((s) => seen.push(s.state))
    sendingStarted()
    sendingStarted()
    sendingFinished()
    expect(cloudStatus().state).toBe('sending')
    sendingFinished()
    expect(cloudStatus().state).toBe('ok')
    await expect(tracked(async () => { throw new Error('sem internet') })).rejects.toThrow()
    expect(cloudStatus()).toMatchObject({ state: 'error', message: 'sem internet' })
    expect(await tracked(async () => 42)).toBe(42)
    expect(cloudStatus().state).toBe('ok')
    cloudOff()
    expect(cloudStatus().state).toBe('off')
    stop()
    expect(seen.slice(0, 4)).toEqual(['off', 'sending', 'sending', 'ok'])
  })
})
