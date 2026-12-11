import { formatDate } from '../../components/shared/Stamp'
import { docLabel } from '../../components/shared/Stamp'
import { Skeleton } from '../../components/shared/Spinner'
import { useDocViewer } from './DocViewerContext'
import { usePatientData } from './PatientDataContext'

/** All documents in the record, newest first. Each row opens the document sheet. */
export function DocumentList() {
  const { documents, loading } = usePatientData()
  const { open } = useDocViewer()
  if (loading && !documents.length) return (
    <div className="space-y-2">{[0, 1, 2, 3].map(i => <Skeleton key={i} className="h-16 w-full" />)}</div>
  )
  if (!documents.length) return <p className="text-sm text-ink-soft">Нема документи во картонот. Скенирајте наод за да го додадете.</p>
  return (
    <ul className="divide-y divide-rule overflow-hidden rounded-[var(--radius-sheet)] border border-rule bg-sheet">
      {documents.map(d => (
        <li key={d.id}>
          <button type="button" onClick={() => open(d.id)} className="flex w-full items-start gap-3 px-4 py-3 text-left hover:bg-stamp-wash/40">
            <span className="mt-0.5 w-9 shrink-0 rounded-[var(--radius-stamp)] border border-stamp/60 py-0.5 text-center text-xs font-semibold text-stamp tabular">{docLabel(d.id)}</span>
            <span className="min-w-0 flex-1">
              <span className="block text-xs text-ink-soft">{d.typeLabel}{d.origin === 'ocr' ? ', скениран' : ''}</span>
              <span className="block text-base font-medium leading-snug text-ink">{d.title}</span>
              <span className="block truncate text-xs text-ink-soft">{d.institution}</span>
            </span>
            <span className="shrink-0 pt-0.5 text-sm tabular text-ink-soft">{formatDate(d.date)}</span>
          </button>
        </li>
      ))}
    </ul>
  )
}
