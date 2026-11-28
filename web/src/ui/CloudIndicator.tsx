import { useEffect, useState } from 'preact/hooks'
import { onCloudStatus, type CloudStatus } from '../cloud/status'
import { toast } from './dialogs'

const time = (ms: number) => new Date(ms).toLocaleTimeString('pt-BR', { hour: '2-digit', minute: '2-digit' })

/** Ícone discreto no cabeçalho: ☁✓ enviado, ☁↑ enviando, ☁! erro (some sem nuvem ligada). */
export function CloudIndicator() {
  const [s, setS] = useState<CloudStatus>({ state: 'off', at: 0 })
  useEffect(() => onCloudStatus(setS), [])
  if (s.state === 'off') return null
  const text =
    s.state === 'sending' ? 'Enviando as mudanças para a nuvem…'
      : s.state === 'ok' ? `Tudo enviado para a nuvem (${time(s.at)}).`
        : `Não foi possível enviar para a nuvem (${time(s.at)})${s.message ? `: ${s.message}` : '.'} Tenta de novo sozinho na próxima mudança.`
  const mark = s.state === 'sending' ? '↑' : s.state === 'ok' ? '✓' : '!'
  return (
    <button type="button" class={`cloud-indicator ${s.state}`} title={text} aria-label={text} onClick={() => toast(text)}>
      <span aria-hidden="true">☁</span><span class="mark" aria-hidden="true">{mark}</span>
    </button>
  )
}
