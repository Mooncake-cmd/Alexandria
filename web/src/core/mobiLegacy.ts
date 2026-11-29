/**
 * MOBI antigo (Mobipocket, sem CSS): o recuo da primeira linha e o espaço antes do parágrafo vêm em
 * atributos (`<p width="2em" height="1em">`) que os navegadores ignoram, e os leitores Kindle dão a
 * todo parágrafo recuo e nenhuma margem. Aqui isso vira CSS, como fazem o ReadEra e o Calibre
 * (as mesmas regras de MobiLegacy no app).
 */

/** Estilo padrão dos leitores de MOBI, para livros sem CSS próprio. */
export const MOBI_BASE_CSS = 'body { font-family: serif; } p { margin: 0; text-indent: 1.5em; } blockquote { margin: 0 0 0 2em; }'

const NUMBER = /^-?\d*\.?\d+(em|ex|pt|px|%|in|cm|mm|pc)?$/

/** Valor com unidade (sem unidade, pixels, como no Calibre); null se não for um número. */
export function withUnit(raw: string): string | null {
  const v = raw.trim().toLowerCase()
  const m = NUMBER.exec(v)
  if (!m) return null
  return m[1] ? v : `${v}px`
}

/** Estilo que os atributos width/height de um bloco do MOBI antigo pedem ('' se nenhum). */
export function legacyStyle(width: string | null, height: string | null): string {
  const styles: string[] = []
  const w = width === null ? null : withUnit(width)
  const h = height === null ? null : withUnit(height)
  if (w) {
    styles.push(`text-indent: ${w}`)
    // Recuo negativo (parágrafo pendurado): a margem compensa.
    if (w.startsWith('-')) styles.push(`margin-left: ${w.slice(1)}`)
  }
  if (h) styles.push(`margin-top: ${h}`)
  return styles.join('; ')
}

/** Converte os atributos em estilo e, se o capítulo não tiver CSS próprio, põe o padrão dos leitores de MOBI. */
export function upgradeMobiDoc(doc: Document, hasOwnCss: boolean) {
  for (const el of Array.from(doc.querySelectorAll('p, div, blockquote, h1, h2, h3, h4, h5, h6, li'))) {
    const style = legacyStyle(el.getAttribute('width'), el.getAttribute('height'))
    if (!style) continue
    el.removeAttribute('width')
    el.removeAttribute('height')
    const old = (el.getAttribute('style') ?? '').trim().replace(/;$/, '')
    el.setAttribute('style', old ? `${style}; ${old}` : style)
  }
  if (hasOwnCss) return
  const head = doc.head ?? doc.querySelector('head')
  if (!head) return
  const style = doc.createElementNS(doc.documentElement.namespaceURI ?? 'http://www.w3.org/1999/xhtml', 'style')
  style.textContent = MOBI_BASE_CSS
  head.prepend(style)
}

/** Idioma no <html>, se o capítulo não tiver (o navegador só hifeniza o texto justificado sabendo o idioma). */
export function setLanguage(doc: Document, language: string | null | undefined) {
  const lang = language?.trim().replace(/_/g, '-')
  if (!lang || !/^[A-Za-z]{2,3}(-[A-Za-z0-9]{1,8})*$/.test(lang)) return
  const root = doc.documentElement
  if (!root || root.getAttribute('lang') || root.getAttributeNS('http://www.w3.org/XML/1998/namespace', 'lang') || root.getAttribute('xml:lang')) return
  root.setAttribute('lang', lang)
}
