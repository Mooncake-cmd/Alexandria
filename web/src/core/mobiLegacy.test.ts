// @vitest-environment jsdom
import { describe, expect, it } from 'vitest'
import { legacyStyle, MOBI_BASE_CSS, setLanguage, upgradeMobiDoc, withUnit } from './mobiLegacy'
import { parseOpf } from './epub'

const html = (body: string, head = '') => new DOMParser().parseFromString(`<html><head>${head}</head><body>${body}</body></html>`, 'text/html')

describe('MOBI antigo', () => {
  it('largura vira recuo e altura vira espaço antes (como o app)', () => {
    expect(legacyStyle('2em', '1em')).toBe('text-indent: 2em; margin-top: 1em')
    expect(legacyStyle('-20pt', null)).toBe('text-indent: -20pt; margin-left: 20pt')
    expect(legacyStyle(null, '3')).toBe('margin-top: 3px')
    expect(withUnit('auto')).toBeNull()
  })

  it('converte os atributos e põe o estilo padrão quando o livro não tem CSS', () => {
    const doc = html('<p width="2em" height="1em">Um</p><p width="-20pt" style="color: red;">Dois</p><img width="100" src="a.jpg">')
    upgradeMobiDoc(doc, false)
    const [one, two] = Array.from(doc.querySelectorAll('p'))
    expect(one.getAttribute('style')).toBe('text-indent: 2em; margin-top: 1em')
    expect(one.hasAttribute('width')).toBe(false)
    expect(two.getAttribute('style')).toBe('text-indent: -20pt; margin-left: 20pt; color: red')
    expect(doc.querySelector('img')!.getAttribute('width')).toBe('100')
    expect(doc.head.querySelector('style')!.textContent).toBe(MOBI_BASE_CSS)
  })

  it('livro com CSS próprio (AZW3) não ganha o estilo padrão', () => {
    const doc = html('<p>x</p>', '<link rel="stylesheet" href="a.css">')
    upgradeMobiDoc(doc, true)
    expect(doc.querySelector('style')).toBeNull()
  })

  it('idioma do livro no <html> para hifenizar, sem trocar o do capítulo', () => {
    const doc = html('<p>x</p>')
    setLanguage(doc, 'pt_BR')
    expect(doc.documentElement.getAttribute('lang')).toBe('pt-BR')
    const own = html('<p>x</p>')
    own.documentElement.setAttribute('lang', 'en')
    setLanguage(own, 'pt')
    expect(own.documentElement.getAttribute('lang')).toBe('en')
    expect(parseOpf('<package xmlns="http://www.idpf.org/2007/opf"><metadata xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:language>pt-BR</dc:language></metadata></package>').language).toBe('pt-BR')
  })
})
