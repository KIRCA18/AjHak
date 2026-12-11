import { api } from '../../api/client'
import { docLabel, formatDate } from '../../components/shared/Stamp'
import { useLive } from '../../lib/useLive'
import { useResource } from './lib/useResource'
import { Note, Panel } from './ui'

export function DocumentsPanel({ onOpenDoc }: { onOpenDoc: (id: string) => void }) {
  const res = useResource(api.documents)
  const { setData } = res
  useLive('document', d => setData(list => [d, ...(list ?? []).filter(x => x.id !== d.id)]))
  useLive('reset', res.reload)
  const docs = res.data ?? []

  return (
    <Panel title="Документи" id="docs-title" meta={docs.length ? `${docs.length} во картонот` : undefined}>
      {res.error && !docs.length && <Note tone="error" onRetry={res.reload}>{res.error}</Note>}
      {res.loading && !docs.length && !res.error && <Note>Се вчитуваат документите…</Note>}
      {docs.length > 0 && (
        <ul className="px-2 pb-3">
          {docs.map(d => (
            <li key={d.id}>
              <button
                type="button"
                onClick={() => onOpenDoc(d.id)}
                className="grid w-full grid-cols-[2.5rem_1fr_auto] items-baseline gap-x-2 rounded-[var(--radius-control)] px-3 py-1.5 text-left hover:bg-stamp-wash"
              >
                <span className="justify-self-start rounded-[var(--radius-stamp)] border border-stamp/60 px-1 text-xs font-semibold text-stamp tabular">{docLabel(d.id)}</span>
                <span className="min-w-0">
                  <span className="block truncate text-sm font-medium">{d.title}</span>
                  <span className="block truncate text-xs text-ink-soft">
                    {d.typeLabel}, {d.institution}{d.origin === 'ocr' ? ', скениран' : ''}
                  </span>
                </span>
                <span className="tabular text-xs text-ink-soft">{formatDate(d.date)}</span>
              </button>
            </li>
          ))}
        </ul>
      )}
    </Panel>
  )
}
