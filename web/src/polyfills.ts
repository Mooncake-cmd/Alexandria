/**
 * O pouco que falta em navegadores mais antigos e que as bibliotecas de leitura usam no site
 * (libarchive.js, dos quadrinhos CBR, usa Promise.withResolvers: Chrome 119+, Safari 17.4+).
 * e o pdf.js (mesmo na versão "legacy", o 6.x usa ArrayBuffer.transferToFixedLength: Chrome 114+;
 * sem ela, as páginas do PDF ficam em branco no Chrome 109 do Windows 7).
 */
type WithResolvers = <T>() => { promise: Promise<T>; resolve: (value: T | PromiseLike<T>) => void; reject: (reason?: unknown) => void }
const P = Promise as unknown as { withResolvers?: WithResolvers }
if (typeof P.withResolvers !== 'function') {
  P.withResolvers = <T,>() => {
    let resolve!: (value: T | PromiseLike<T>) => void
    let reject!: (reason?: unknown) => void
    const promise = new Promise<T>((ok, fail) => {
      resolve = ok
      reject = fail
    })
    return { promise, resolve, reject }
  }
}


/** transfer/transferToFixedLength: aqui uma cópia com o novo tamanho (o original não é desligado). */
type Transfer = (length?: number) => ArrayBuffer
const AB = ArrayBuffer.prototype as unknown as { transfer?: Transfer; transferToFixedLength?: Transfer }
const copyTo: Transfer = function (this: ArrayBuffer, length?: number) {
  const size = length === undefined ? this.byteLength : Math.max(0, Math.floor(Number(length)) || 0)
  const out = new ArrayBuffer(size)
  new Uint8Array(out).set(new Uint8Array(this, 0, Math.min(size, this.byteLength)))
  return out
}
for (const name of ['transfer', 'transferToFixedLength'] as const) {
  if (typeof AB[name] !== 'function') Object.defineProperty(ArrayBuffer.prototype, name, { value: copyTo, writable: true, configurable: true })
}

export {}
