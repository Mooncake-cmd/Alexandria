import { describe, expect, it, vi } from 'vitest'

vi.mock('telegram', () => ({ Api: {}, TelegramClient: class {} }))
vi.mock('telegram/events', () => ({ NewMessage: class {} }))
vi.mock('telegram/sessions', () => ({ StringSession: class {} }))
vi.mock('telegram/client/uploads', () => ({ CustomFile: class {} }))

describe('como o site aparece em Telegram → Dispositivos', () => {
  it('computador com o navegador e o sistema', async () => {
    const { siteDevice } = await import('./gramApi')
    const win7 = siteDevice('Mozilla/5.0 (Windows NT 6.1; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/109.0.0.0 Safari/537.36')
    expect(win7.model).toBe('Alexandria · computador (Chrome no Windows 7)')
    expect(win7.system).toBe('Windows 7')
    expect(win7.version).toMatch(/^site/)
    expect(siteDevice('Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:128.0) Gecko/20100101 Firefox/128.0').model).toBe('Alexandria · computador (Firefox no Windows 10)')
    expect(siteDevice('Mozilla/5.0 (Linux; Android 13; SM-A225M) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36').model).toBe('Alexandria · site no celular (Chrome no Android)')
  })
})
