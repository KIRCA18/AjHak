import { useState, type FormEvent } from 'react'
import { Link } from 'react-router-dom'
import type { JournalKind } from '../../api/types'
import { Button } from '../../components/shared/Button'
import { Spinner } from '../../components/shared/Spinner'
import { useJournal } from './JournalContext'
import { KindPicker } from './journalUi'

/** Right-rail quick entry: kind + one line of text. */
export function QuickJournal() {
  const { add } = useJournal()
  const [kind, setKind] = useState<JournalKind>('meal')
  const [text, setText] = useState('')
  const [busy, setBusy] = useState(false)
  const [msg, setMsg] = useState<{ ok: boolean; text: string } | null>(null)

  const submit = async (e: FormEvent) => {
    e.preventDefault()
    if (!text.trim()) return
    setBusy(true); setMsg(null)
    try { await add(kind, text.trim()); setText(''); setMsg({ ok: true, text: 'Зачувано во дневникот.' }) }
    catch { setMsg({ ok: false, text: 'Не е зачувано. Обидете се повторно.' }) }
    finally { setBusy(false) }
  }

  return (
    <section aria-labelledby="qj-h" className="rounded-[var(--radius-sheet)] border border-rule bg-sheet p-4">
      <div className="flex items-baseline justify-between">
        <h2 id="qj-h" className="text-sm font-semibold text-ink">Брз запис во дневник</h2>
        <Link to="/dnevnik" className="text-xs font-medium text-stamp underline-offset-4 hover:underline">Целиот дневник</Link>
      </div>
      <form onSubmit={submit} className="mt-3 space-y-2">
        <KindPicker value={kind} onChange={setKind} compact />
        <label htmlFor="qj-text" className="sr-only">Текст на записот</label>
        <div className="flex gap-2">
          <input id="qj-text" value={text} onChange={e => setText(e.target.value)} placeholder="На пример: тава со компир за ручек"
            className="h-11 min-w-0 flex-1 rounded-[var(--radius-control)] border border-rule bg-sheet px-3 text-sm text-ink placeholder:text-ink-soft/80 focus:border-stamp focus:outline-none" />
          <Button type="submit" variant="primary" disabled={busy || !text.trim()}>{busy ? <Spinner /> : 'Запиши'}</Button>
        </div>
        <p className="min-h-4 text-xs" aria-live="polite">{msg && <span className={msg.ok ? 'text-ok' : 'text-ink'}>{msg.text}</span>}</p>
      </form>
    </section>
  )
}
