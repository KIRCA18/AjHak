import { useState } from 'react'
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
  const [more, setMore] = useState(false)
  const all = res.data ?? []
  const docs = more ? all : all.slice(0, 5)

  return (
    <Panel title="Документи" id="docs-title">
      {res.error && !all.length && <Note tone="error" onRetry={res.reload}>{res.error}</Note>}
      {res.loading && !all.length && !res.error && <Note>Се вчитуваат документите…</Note>}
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
                  <span className="block truncate text-xs text-ink-soft" title={d.institution}>
                    {d.typeLabel}{d.origin === 'ocr' ? ', скениран' : ''}
                  </span>
                </span>
                <span className="tabular text-xs text-ink-soft">{formatDate(d.date)}</span>
              </button>
            </li>
          ))}
        </ul>
      )}
      {all.length > docs.length && (
        <button type="button" onClick={() => setMore(true)} className="mx-5 mb-4 text-sm font-medium text-stamp underline-offset-4 hover:underline">
          Сите документи ({all.length})
        </button>
      )}
    </Panel>
  )
}
