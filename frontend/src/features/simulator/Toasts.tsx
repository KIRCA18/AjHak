import { useCallback, useRef, useState } from 'react'

export type ToastTone = 'ok' | 'error' | 'info'
export interface Toast { id: number; text: string; tone: ToastTone }
export type Notify = (text: string, tone?: ToastTone) => void

export function useToasts(): [Toast[], Notify] {
  const [toasts, setToasts] = useState<Toast[]>([])
  const seq = useRef(0)
  const notify = useCallback<Notify>((text, tone = 'ok') => {
    const id = ++seq.current
    setToasts(t => [...t.slice(-2), { id, text, tone }])
    setTimeout(() => setToasts(t => t.filter(x => x.id !== id)), tone === 'error' ? 6000 : 3500)
  }, [])
  return [toasts, notify]
}

const toneCls: Record<ToastTone, string> = {
  ok: 'border-ok/40 bg-ok-wash text-ink',
  error: 'border-alarm/40 bg-alarm-wash text-ink',
  info: 'border-stamp/30 bg-stamp-wash text-ink',
}

export function ToastStack({ toasts }: { toasts: Toast[] }) {
  return (
    <div aria-live="polite" className={`pointer-events-none grid gap-2 px-4 ${toasts.length ? 'pb-4' : ''}`}>
      {toasts.map(t => (
        <div key={t.id} role={t.tone === 'error' ? 'alert' : 'status'} className={`vz-toast rounded-[var(--radius-control)] border px-3 py-2 text-sm ${toneCls[t.tone]}`}>
          {t.text}
        </div>
      ))}
    </div>
  )
}
