/**
 * Título e descrição dos vídeos das abas de filmes e cursos, pela legenda do Telegram: a primeira
 * linha é o título (como está, com emojis e marcações como #F001) e o resto, a descrição. Sem
 * legenda, o título sai do nome do arquivo, limpo.
 */

export function captionTitle(caption: string | undefined): string {
  return (caption ?? '').split('\n').map((l) => l.trim()).find((l) => l.length > 0) ?? ''
}

export function captionDescription(caption: string | undefined): string {
  const lines = (caption ?? '').split('\n')
  const first = lines.findIndex((l) => l.trim().length > 0)
  if (first < 0) return ''
  return lines.slice(first + 1).join('\n').replace(/^\s*\n/, '').trim()
}

/** Etiquetas técnicas dos nomes de arquivo de filmes (a partir delas, o resto é descartado). */
const TECH = /^(480p|576p|720p|1080p|2160p|4k|uhd|hd|fullhd|web-?dl|web-?rip|webrip|bluray|blu-ray|brrip|bdrip|hdrip|dvdrip|hdtv|x264|x265|h\.?264|h\.?265|hevc|avc|10bit|aac|ac3|eac3|dts|ddp?\d?|dual|dublado|legendado|nacional|multi|remux|proper|repack|extended)$/i

/**
 * Nome de arquivo legível: sem extensão, "_" e "." viram espaços, e o que vem depois do ano ou das
 * etiquetas técnicas sai ("Tau.2018.1080p.WEB-DL.x264" → "Tau (2018)").
 */
export function cleanFileName(fileName: string | undefined): string {
  if (!fileName) return ''
  const base = fileName.replace(/\.[A-Za-z0-9]{2,4}$/, '')
  const words = base.replace(/[._]+/g, ' ').split(/\s+/).filter(Boolean)
  const year = words.findIndex((w, i) => i > 0 && /^\(?(19\d{2}|20\d{2})\)?$/.test(w))
  const tech = words.findIndex((w, i) => i > 0 && TECH.test(w))
  const cut = [year, tech].filter((i) => i > 0).sort((a, b) => a - b)[0]
  const kept = cut ? words.slice(0, cut) : words
  const title = kept.join(' ').trim()
  return year > 0 && (!cut || year <= cut) ? `${title} (${words[year].replace(/[()]/g, '')})` : title
}

/** Código de aula no começo do título ("#F001 AULA…" → F, 1), para ordenar o curso. */
export function lessonCode(title: string): { prefix: string; number: number } | null {
  const m = /^#([A-Za-z]*)(\d+)/.exec(title.trim())
  return m ? { prefix: m[1].toUpperCase(), number: Number(m[2]) } : null
}
