import { describe, expect, it } from 'vitest'

describe('polyfills', () => {
  it('transferToFixedLength copia e corta ou completa com zeros (Chrome 109)', async () => {
    const proto = ArrayBuffer.prototype as unknown as Record<string, unknown>
    const saved = { transfer: proto.transfer, fixed: proto.transferToFixedLength }
    delete proto.transfer
    delete proto.transferToFixedLength
    try {
      await import('./polyfills?again')
      const buf = new Uint8Array([1, 2, 3, 4]).buffer as ArrayBuffer & { transferToFixedLength(n?: number): ArrayBuffer; transfer(n?: number): ArrayBuffer }
      expect([...new Uint8Array(buf.transferToFixedLength(2))]).toEqual([1, 2])
      expect([...new Uint8Array(buf.transferToFixedLength(6))]).toEqual([1, 2, 3, 4, 0, 0])
      expect([...new Uint8Array(buf.transfer())]).toEqual([1, 2, 3, 4])
    } finally {
      Object.defineProperty(proto, 'transfer', { value: saved.transfer, writable: true, configurable: true })
      Object.defineProperty(proto, 'transferToFixedLength', { value: saved.fixed, writable: true, configurable: true })
    }
  })
})
