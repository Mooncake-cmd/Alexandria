import { describe, expect, it } from 'vitest'
import { captionDescription, captionTitle, cleanFileName, lessonCode } from './videoTitles'
import { lessonOrder, videoTitle } from './playlists'
import { listVideos, type TgApi } from '../cloud/telegramCloud'

const filme = '🟢 Vingança Entre Assassinos\n🎬 (Diretor: #ScottMann)\n\nUm grupo formado pelos homens mais ricos…\n\nLançamento: 2009'

describe('título e descrição pela legenda', () => {
  it('primeira linha como está (emojis e #F001); o resto vira descrição', () => {
    expect(captionTitle(filme)).toBe('🟢 Vingança Entre Assassinos')
    expect(captionDescription(filme)).toBe('🎬 (Diretor: #ScottMann)\n\nUm grupo formado pelos homens mais ricos…\n\nLançamento: 2009')
    expect(captionTitle('\n\n#F001 AULA INAUGURAL - DIREITO DO TRABALHO\n\n- Aula inaugural')).toBe('#F001 AULA INAUGURAL - DIREITO DO TRABALHO')
    expect(captionDescription('#F001 AULA INAUGURAL\n\n- Aula inaugural')).toBe('- Aula inaugural')
    expect(captionTitle('')).toBe('')
    expect(captionDescription('Só título')).toBe('')
  })

  it('sem legenda, o nome do arquivo limpo', () => {
    expect(cleanFileName('Tau.2018.1080p.WEB-DL.x264.DUAL.5.1.mkv')).toBe('Tau (2018)')
    expect(cleanFileName('Vingança.Entre.Assassinos.2009.1080p.mp4')).toBe('Vingança Entre Assassinos (2009)')
    expect(cleanFileName('1_SAIBA_COMO_FUNCIONA_A_OAB_1ª_E_2ª_FASE_+_REPESCAGEM!.mp4')).toBe('1 SAIBA COMO FUNCIONA A OAB 1ª E 2ª FASE + REPESCAGEM!')
    expect(cleanFileName('2001.Uma.Odisseia.no.Espaco.1968.mkv')).toBe('2001 Uma Odisseia no Espaco (1968)')
    expect(cleanFileName('Aula 03 - Recursos.mp4')).toBe('Aula 03 - Recursos')
    expect(cleanFileName('Filme.HDRip.Dublado.avi')).toBe('Filme')
    expect(cleanFileName(undefined)).toBe('')
  })

  it('aulas com código seguem o código; títulos vêm da legenda na lista', async () => {
    expect(lessonCode('#F012 Aula')).toEqual({ prefix: 'F', number: 12 })
    expect(lessonCode('Aula 12')).toBeNull()
    const api: TgApi = {
      search: async () => [], upload: async () => { throw new Error('não') }, download: async () => new Uint8Array(), remove: async () => {},
      videos: async () => [
        { id: 3, caption: '#F010 Encerramento', fileName: 'z.mp4', size: 1, date: 1, mime: 'video/mp4' },
        { id: 1, caption: '#F002 1. SAIBA COMO FUNCIONA\n\n- MENTORIAS', fileName: '1_SAIBA.mp4', size: 1, date: 3, mime: 'video/mp4' },
        { id: 2, caption: '#F001 AULA INAUGURAL\n\n- Aula inaugural', fileName: 'AULA_INAUGURAL.mp4', size: 1, date: 2, mime: 'video/mp4' },
        { id: 4, caption: '', fileName: 'Tau.2018.1080p.WEB-DL.mkv', size: 1, date: 4, mime: 'video/x-matroska' }
      ]
    }
    const videos = await listVideos(api)
    const tau = videos.find((v) => v.messageId === 4)!
    expect(videoTitle(tau)).toBe('Tau (2018)')
    // O arquivo continua identificando o vídeo (a posição salva não muda se a legenda for editada).
    expect(tau.keyName).toBe('Tau.2018.1080p.WEB-DL.mkv')
    const course = lessonOrder(videos.filter((v) => v.messageId !== 4))
    expect(course.map((v) => videoTitle(v))).toEqual(['#F001 AULA INAUGURAL', '#F002 1. SAIBA COMO FUNCIONA', '#F010 Encerramento'])
    expect(course[1].description).toBe('- MENTORIAS')
  })
})
