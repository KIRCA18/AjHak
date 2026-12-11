import { useCallback, useEffect, useRef, useState } from 'react'
import { streamChat } from '../../api/client'
import type { ChatAnswer, ChatMeta, ChatMode, Citation, DrugCheckResult, EmergencyPayload, ValidationReport } from '../../api/types'

export interface StreamState {
  status: 'idle' | 'streaming' | 'done' | 'error'
  text: string
  meta: ChatMeta | null
  citations: Citation[]
  drugCheck: DrugCheckResult | null
  validation: ValidationReport | null
  emergency: EmergencyPayload | null
  final: ChatAnswer | null
  error: string | null
  latencyMs: number | null
}
const initial: StreamState = {
  status: 'idle', text: '', meta: null, citations: [], drugCheck: null, validation: null, emergency: null, final: null, error: null, latencyMs: null,
}

/** One streaming chat column. `ask` aborts any request still running. */
export function useChatStream(mode: ChatMode) {
  const [s, setS] = useState<StreamState>(initial)
  const ctrl = useRef<AbortController | null>(null)

  useEffect(() => () => ctrl.current?.abort(), [])

  const ask = useCallback(async (message: string) => {
    ctrl.current?.abort()
    const c = new AbortController()
    ctrl.current = c
    const started = performance.now()
    setS({ ...initial, status: 'streaming' })
    const patch = (p: Partial<StreamState>) => { if (!c.signal.aborted) setS(prev => ({ ...prev, ...p })) }
    try {
      const final = await streamChat({ message, mode }, {
        onMeta: meta => patch({ meta }),
        onCitations: citations => patch({ citations }),
        onDrugCheck: drugCheck => patch({ drugCheck }),
        onValidation: validation => patch({ validation }),
        onEmergency: emergency => patch({ emergency }),
        onToken: t => { if (!c.signal.aborted) setS(prev => ({ ...prev, text: prev.text + t })) },
        onError: error => patch({ error }),
      }, c.signal)
      const latencyMs = final?.latencyMs ?? Math.round(performance.now() - started)
      if (final) setS(prev => c.signal.aborted ? prev : {
        ...prev, status: 'done', final, text: final.text, latencyMs,
        citations: final.citations.length ? final.citations : prev.citations,
        drugCheck: final.drugCheck ?? prev.drugCheck,
        validation: final.validation ?? prev.validation,
        emergency: final.emergency ?? prev.emergency,
      })
      else patch({ status: 'error', latencyMs, error: 'Асистентот не врати одговор. Обидете се повторно.' })
    } catch (e) {
      if (c.signal.aborted) return
      patch({ status: 'error', error: e instanceof TypeError ? 'Не можам да се поврзам со серверот. Проверете дали е стартуван.' : 'Одговорот прекина. Обидете се повторно.' })
    }
  }, [mode])

  const stop = useCallback(() => { ctrl.current?.abort(); setS(initial) }, [])
  return { state: s, ask, stop }
}
