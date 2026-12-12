import { useState } from 'react'
import { url } from '../../api/client'
import type { JournalEntry } from '../../api/types'
import { dayLabel, fmtTime, sameDay } from '../../components/shared/format'
import { Skeleton } from '../../components/shared/Spinner'
import { useJournal } from './JournalContext'
import { KIND_LABEL, KindIcon, measurementParts } from './journalUi'

const src = (u: string) => (/^(https?:|blob:|data:)/.test(u) ? u : url(u))

function Entry({ e }: { e: JournalEntry }) {
  const parts = measurementParts(e.measurements)
  const images = e.attachments.filter(a => a.kind === 'image')
  return (
    <li className="flex gap-3">
      <span className="flex size-9 shrink-0 items-center justify-center rounded-full bg-stamp-wash text-stamp" title={KIND_LABEL[e.kind]}>
        <KindIcon kind={e.kind} />
        <span className="sr-only">{KIND_LABEL[e.kind]}</span>
      </span>
      <div className="min-w-0 flex-1 pt-1.5">
        {e.text && <p className="text-base text-ink">{e.text}</p>}
        {parts.length > 0 && (
          <ul className="mt-1.5 flex flex-wrap gap-1.5">
            {parts.map(p => <li key={p} className="rounded-[var(--radius-stamp)] bg-sheet px-2 py-0.5 text-sm tabular text-ink">{p}</li>)}
          </ul>
        )}
        {images.length > 0 && (
          <div className="mt-2 flex gap-2">
            {images.map(a => (
              <a key={a.url} href={src(a.url)} target="_blank" rel="noreferrer" className="block">
                <img src={src(a.url)} alt={e.text ? `Фотографија: ${e.text}` : 'Фотографија од дневникот'} loading="lazy"
                  className="h-24 w-32 rounded-[var(--radius-control)] border border-rule object-cover" />
              </a>
            ))}
          </div>
        )}
      </div>
      <span className="shrink-0 pt-1.5 text-sm tabular text-ink-soft">{fmtTime(e.ts)}</span>
    </li>
  )
}

/** Journal timeline grouped by day, newest first. Shows the latest entries; older ones on request. */
export function JournalTimeline({ limit = 10 }: { limit?: number }) {
  const { entries, loading, error, reload } = useJournal()
  const [all, setAll] = useState(false)
  const list = all ? entries : entries.slice(0, limit)

  if (loading && !entries.length) return (
    <div className="space-y-4" aria-label="Се вчитува дневникот">
      {[0, 1, 2].map(i => <div key={i} className="flex gap-3"><Skeleton className="size-9 rounded-full" /><div className="flex-1 space-y-2"><Skeleton className="h-3 w-24" /><Skeleton className="h-4 w-3/4" /></div></div>)}
    </div>
  )
  if (error && !entries.length) return (
    <p className="text-sm text-ink">{error} <button type="button" onClick={reload} className="font-medium text-stamp underline">Обидете се повторно</button></p>
  )
  if (!list.length) return <p className="text-sm text-ink-soft">Дневникот е празен. Запишете го првиот оброк или како се чувствувате денес.</p>

  const groups: { day: string; items: JournalEntry[] }[] = []
  for (const e of list) {
    const g = groups[groups.length - 1]
    if (g && sameDay(g.items[0].ts, e.ts)) g.items.push(e)
    else groups.push({ day: dayLabel(e.ts), items: [e] })
  }
  return (
    <div className="space-y-6">
      {groups.map(g => (
        <section key={g.day} aria-label={g.day}>
          <h3 className="mb-3 text-sm font-semibold text-ink">{g.day}</h3>
          <ol className="space-y-4">
            {g.items.map(e => <Entry key={e.id} e={e} />)}
          </ol>
        </section>
      ))}
      {list.length < entries.length && (
        <button type="button" onClick={() => setAll(true)} className="text-sm font-medium text-stamp underline-offset-4 hover:underline">
          Прикажи постари
        </button>
      )}
    </div>
  )
}
