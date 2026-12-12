import { useEffect, useLayoutEffect, useRef, useState, type FormEvent, type KeyboardEvent } from 'react'
import { ApiError, api } from '../../api/client'
import { Button } from '../../components/shared/Button'
import { Spinner } from '../../components/shared/Spinner'
import { useLayout } from '../../components/shared/useMediaQuery'
import { useChat } from './ChatContext'
import { ASK_EVENT, takePendingAsk } from './speech'
import { recordingSupported, useRecorder } from './useRecorder'

export function MicIcon({ active }: { active: boolean }) {
  return active
    ? <svg viewBox="0 0 20 20" className="size-5" aria-hidden="true"><rect x="5" y="5" width="10" height="10" rx="2" fill="currentColor" /></svg>
    : <svg viewBox="0 0 20 20" className="size-5" aria-hidden="true"><rect x="7" y="2.5" width="6" height="10" rx="3" fill="none" stroke="currentColor" strokeWidth="1.6" /><path d="M4.5 9.5a5.5 5.5 0 0 0 11 0M10 15v2.5" fill="none" stroke="currentColor" strokeWidth="1.6" strokeLinecap="round" /></svg>
}

export const sttErrorText = (e: unknown) =>
  e instanceof ApiError && e.status === 503
    ? 'Препознавањето говор моментално не е достапно. Напишете ја пораката.'
    : 'Не успеав да го препознаам говорот. Обидете се повторно или напишете ја пораката.'

/** Message input: Enter sends, Shift+Enter adds a line; optional voice dictation. */
export function Composer() {
  const { send, busy } = useChat()
  const [text, setText] = useState('')
  const [transcribing, setTranscribing] = useState(false)
  const [note, setNote] = useState<string | null>(null)
  const ta = useRef<HTMLTextAreaElement>(null)
  const rec = useRecorder()
  const canRecord = recordingSupported()
  const layout = useLayout()

  // Demo simulator prompts: fill the input and focus it, never auto-send.
  useEffect(() => {
    const fill = (prompt: string) => { setText(prompt); setNote(null); requestAnimationFrame(() => ta.current?.focus()) }
    const pending = takePendingAsk()
    if (pending) fill(pending)
    const onAsk = (e: Event) => {
      const prompt = (e as CustomEvent<{ prompt?: string }>).detail?.prompt
      if (prompt) { takePendingAsk(); fill(prompt) }
    }
    window.addEventListener(ASK_EVENT, onAsk)
    return () => window.removeEventListener(ASK_EVENT, onAsk)
  }, [])

  useLayoutEffect(() => {
    const el = ta.current
    if (!el) return
    el.style.height = 'auto'
    el.style.height = `${Math.min(el.scrollHeight, 168)}px`
  }, [text])

  const submit = (e?: FormEvent) => {
    e?.preventDefault()
    if (!text.trim() || busy) return
    send(text)
    setText('')
    setNote(null)
  }
  const onKey = (e: KeyboardEvent<HTMLTextAreaElement>) => {
    if (e.key === 'Enter' && !e.shiftKey && !e.nativeEvent.isComposing) { e.preventDefault(); submit() }
  }

  const toggleMic = async () => {
    setNote(null)
    if (!rec.recording) { await rec.start(); return }
    const blob = await rec.stop()
    if (!blob) return
    setTranscribing(true)
    try {
      const r = await api.stt(blob)
      setText(t => (t ? `${t.trimEnd()} ${r.text}` : r.text))
      ta.current?.focus()
    } catch (err) { setNote(sttErrorText(err)) }
    finally { setTranscribing(false) }
  }

  const status = rec.recording ? 'Снимам. Притиснете го копчето повторно за да завршите.'
    : transcribing ? null : (rec.error ?? note)

  return (
    <form onSubmit={submit}>
      <div className="du-card flex flex-row items-end gap-2 rounded-[var(--radius-sheet)] border border-rule bg-sheet p-2.5 focus-within:border-stamp focus-within:ring-2 focus-within:ring-stamp/20 max-[360px]:flex-wrap">
        <label htmlFor="chat-input" className="sr-only">Вашето прашање</label>
        <textarea
          id="chat-input"
          ref={ta}
          rows={1}
          value={text}
          onChange={e => setText(e.target.value)}
          onKeyDown={onKey}
          placeholder={layout === 'mobile' ? 'Вашето прашање' : 'Напишете го вашето прашање…'}
          className="du-textarea du-textarea-ghost vz-bare max-h-42 min-h-11 min-w-0 flex-1 resize-none rounded-[var(--radius-control)] border-0 bg-transparent px-2 py-2.5 text-base leading-snug text-ink shadow-none placeholder:text-ink-soft/80 focus:outline-none max-[360px]:basis-full"
        />
        {canRecord && (
          <button
            type="button"
            onClick={toggleMic}
            disabled={transcribing}
            aria-pressed={rec.recording}
            aria-label={rec.recording ? 'Заврши со снимање' : 'Зборувајте наместо да пишувате'}
            className={`du-btn du-btn-ghost du-btn-square size-11 min-h-11 shrink-0 rounded-[var(--radius-control)] border-0 shadow-none max-[360px]:ml-auto ${rec.recording ? 'bg-stamp text-sheet' : 'text-ink-soft hover:bg-stamp-wash hover:text-stamp'}`}
          >
            {transcribing ? <Spinner /> : <MicIcon active={rec.recording} />}
          </button>
        )}
        <Button type="submit" variant="primary" disabled={busy || !text.trim()}>
          <span>Прати</span>
          <svg viewBox="0 0 20 20" className="hidden size-4 sm:block" fill="none" stroke="currentColor" strokeWidth="1.6" strokeLinejoin="round" aria-hidden="true"><path d="m3 3 14 7-14 7 3-7zM6 10h11" /></svg>
        </Button>
      </div>
      <p className="min-h-5 px-2 pt-1 text-xs text-ink-soft" aria-live="polite">
        {transcribing ? 'Го препознавам говорот…' : status ?? ''}
      </p>
    </form>
  )
}
