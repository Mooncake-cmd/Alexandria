import { FONTS } from '../core/comfort'

/** @font-face das fontes que vêm com o site (Atkinson, Alice, Merriweather…; SIL OFL 1.1). Baixam só quando usadas. */
export function readerFontFaces(): string {
  const base = `${location.origin}${import.meta.env.BASE_URL}fonts/`
  return Object.values(FONTS)
    .flatMap((f) =>
      f.file && f.faces
        ? f.faces.map((face) => {
            const [weight, style] = face.split('-')
            return `@font-face { font-family: '${f.family}'; src: url('${base}${f.file}-${face}.woff2') format('woff2'); font-weight: ${weight}; font-style: ${style}; font-display: swap; }`
          })
        : []
    )
    .join('\n')
}

/** As mesmas fontes na página do site (leitor de TXT/DOCX e prévias do painel). */
export function installReaderFonts() {
  if (document.getElementById('alx-reader-fonts')) return
  const style = document.createElement('style')
  style.id = 'alx-reader-fonts'
  style.textContent = readerFontFaces()
  document.head.append(style)
}
