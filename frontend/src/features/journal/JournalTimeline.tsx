import { useId, useState } from 'react'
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
        {parts.length === 0 && images.map(a => a.text && (
          <details key={a.url} className="mt-1.5 text-sm">
            <summary className="cursor-pointer font-medium text-stamp">Прочитано од фотографијата</summary>
            <p className="mt-1 whitespace-pre-line break-words text-ink-soft">{a.text}</p>
          </details>
        ))}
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

/** Journal timeline grouped by day, newest first; only the latest day starts expanded. Older entries on request. */
export function JournalTimeline({ limit = 10 }: { limit?: number }) {
  const { entries, loading, error, reload } = useJournal()
  const [all, setAll] = useState(false)
  const [openDay, setOpenDay] = useState<string | null>()
  const id = useId()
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

  const groups: { key: string; day: string; items: JournalEntry[] }[] = []
  for (const e of list) {
    const g = groups[groups.length - 1]
    if (g && sameDay(g.items[0].ts, e.ts)) g.items.push(e)
    else groups.push({ key: new Date(e.ts).toDateString(), day: dayLabel(e.ts), items: [e] })
  }
  const expandedDay = openDay === undefined ? groups[0].key : openDay
  return (
    <div className="space-y-3">
      {groups.map(g => {
        const expanded = expandedDay === g.key
        const panelId = `${id}-${g.key.replaceAll(' ', '-')}`
        return (
          <section key={g.key} aria-label={g.day} className="overflow-hidden rounded-[var(--radius-sheet)] border border-rule bg-sheet">
            <h3>
              <button type="button" aria-expanded={expanded} aria-controls={panelId}
                onClick={() => setOpenDay(expanded ? null : g.key)}
                className="flex min-h-14 w-full items-center gap-3 px-4 py-3 text-left hover:bg-stamp-wash">
                <span className="min-w-0 flex-1 text-sm font-semibold text-ink">{g.day}</span>
                <span className="shrink-0 text-xs tabular text-ink-soft">{g.items.length} {g.items.length === 1 ? 'запис' : 'записи'}</span>
                <svg viewBox="0 0 20 20" className={`size-5 shrink-0 text-stamp ${expanded ? 'rotate-180' : ''}`} aria-hidden="true">
                  <path d="m5 7.5 5 5 5-5" fill="none" stroke="currentColor" strokeWidth="1.6" strokeLinecap="round" strokeLinejoin="round" />
                </svg>
              </button>
            </h3>
            <div id={panelId} hidden={!expanded} className="px-4 pt-1 pb-4">
              <ol className="space-y-4">
                {g.items.map(e => <Entry key={e.id} e={e} />)}
              </ol>
            </div>
          </section>
        )
      })}
      {list.length < entries.length && (
        <button type="button" onClick={() => setAll(true)} className="text-sm font-medium text-stamp underline-offset-4 hover:underline">
          Прикажи постари
        </button>
      )}
    </div>
  )
}
