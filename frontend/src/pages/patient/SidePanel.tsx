import { useId, type ReactNode } from 'react'
import { Link, useLocation } from 'react-router-dom'
import { Button } from '../../components/shared/Button'
import { sameDay } from '../../components/shared/format'
import { Skeleton } from '../../components/shared/Spinner'
import { useChat } from '../../features/chat/ChatContext'
import { ConversationList } from '../../features/chat/ConversationList'
import { GlucoseCompact } from '../../features/glucose/GlucosePanel'
import { useJournal } from '../../features/journal/JournalContext'
import { FactItem } from '../../features/memory/FactItem'
import { useDocViewer } from '../../features/records/DocViewerContext'
import { usePatientData } from '../../features/records/PatientDataContext'

type WidgetKind = 'record' | 'therapy' | 'documents' | 'journal'

function WidgetIcon({ kind }: { kind: WidgetKind }) {
  const paths: Record<WidgetKind, ReactNode> = {
    record: <><path d="M6 3h8l4 4v14H6zM14 3v5h4" /><path d="M9 12h6m-6 4h6" /></>,
    therapy: <><rect x="3" y="8" width="18" height="8" rx="4" transform="rotate(-40 12 12)" /><path d="m9.4 8.9 5.2 6.2" /></>,
    documents: <><path d="M8 3h8l4 4v12H8zM16 3v5h4M4 7v15h12" /></>,
    journal: <><path d="M5 4h14v17H5zM9 3v3m6-3v3M8 11h8m-8 4h5" /></>,
  }
  return <svg viewBox="0 0 24 24" className="size-5 shrink-0 text-stamp" fill="none" stroke="currentColor" strokeWidth="1.5" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">{paths[kind]}</svg>
}

function Widget({ kind, title, value, to, hash }: {
  kind: WidgetKind; title: string; value: string; to: string; hash?: string
}) {
  const { search } = useLocation()
  const params = new URLSearchParams(search)
  params.delete('doc')
  return (
    <Link to={{ pathname: to, search: params.toString(), hash }}
      className="group flex min-h-24 min-w-0 flex-col items-start gap-2 rounded-[var(--radius-sheet)] bg-paper p-3 transition-colors hover:bg-stamp-wash">
      <WidgetIcon kind={kind} />
      <span className="text-sm font-medium text-ink group-hover:text-stamp">{title}</span>
      <span className="text-xs tabular text-ink-soft">{value}</span>
    </Link>
  )
}

/** Small live widgets; full records and lists stay in their own pages. */
export function SidePanel({ withHistory = false }: { withHistory?: boolean }) {
  const { profile, documents, loading, error, reload, docById } = usePatientData()
  const journal = useJournal()
  const { activeFactIds, activeKey } = useChat()
  const { open } = useDocViewer()
  const { search } = useLocation()
  const id = useId()
  const therapyCount = profile?.facts.filter(f => f.kind === 'therapy').length ?? 0
  const diagnosisCount = profile?.facts.filter(f => f.kind === 'diagnosis').length ?? 0
  const usedFacts = profile?.facts.filter(f => activeFactIds.includes(f.id)) ?? []
  const today = new Date().toISOString()
  const todayEntries = journal.entries.filter(e => sameDay(e.ts, today)).length
  const recordValue = profile ? `${diagnosisCount} дијагнози` : 'Нема податок'
  const therapyValue = profile ? `${therapyCount} лекови` : 'Нема податок'

  return (
    <div className="space-y-4 p-4">
      {withHistory && (
        <details className="group rounded-[var(--radius-control)] bg-paper px-3">
          <summary className="flex min-h-11 cursor-pointer list-none items-center justify-between gap-2 text-sm font-medium text-ink [&::-webkit-details-marker]:hidden">
            Разговори <span className="text-stamp group-open:rotate-180" aria-hidden="true">⌄</span>
          </summary>
          <div className="pb-3"><ConversationList /></div>
        </details>
      )}

      <section aria-labelledby={`${id}-glucose`} className="rounded-[var(--radius-sheet)] bg-paper py-3">
        <div className="mb-3 flex items-center justify-between gap-2 px-3">
          <h2 id={`${id}-glucose`} className="text-sm font-semibold text-ink">Глукоза</h2>
          <Link to={{ pathname: '/uredi', search }} className="flex min-h-8 items-center text-xs font-medium text-stamp hover:underline">Уреди</Link>
        </div>
        <GlucoseCompact />
      </section>

      {loading && !profile ? (
        <div className="grid grid-cols-2 gap-3" aria-label="Се вчитуваат виџетите">
          {[0, 1, 2, 3].map(n => <Skeleton key={n} className="h-28 rounded-[var(--radius-sheet)]" />)}
        </div>
      ) : (
        <nav aria-label="Здравствени виџети" className="grid grid-cols-2 gap-3">
          <Widget kind="record" title="Картон" value={recordValue} to="/karton" />
          <Widget kind="therapy" title="Терапија" value={therapyValue} to="/terapija" />
          <Widget kind="documents" title="Документи" value={`${documents.length} документи`} to="/karton" hash="#rv-docs" />
          <Widget kind="journal" title="Дневник" value={journal.loading ? 'Се вчитува…' : journal.error && !journal.entries.length ? 'Нема податок' : `${todayEntries} записи денес`} to="/dnevnik" />
        </nav>
      )}

      {error && !profile && (
        <div role="alert" className="space-y-2 text-sm text-ink-soft">
          <p>{error}</p>
          <Button size="sm" onClick={reload}>Обидете се повторно</Button>
        </div>
      )}

      {usedFacts.length > 0 && (
        <details key={activeKey} className="rounded-[var(--radius-control)] border-l-2 border-dashed border-thread bg-paper">
          <summary className="flex min-h-11 cursor-pointer items-center gap-2 px-3 py-2 text-sm font-medium text-ink">
            <span className="min-w-0 flex-1">Користено во одговорот</span>
            <span className="text-xs tabular text-thread">{usedFacts.length}</span>
          </summary>
          <ul className="pb-2">
            {usedFacts.map(f => <FactItem key={f.id} dense fact={f} doc={docById(f.sourceDocId)} used
              stitchKey={activeKey} onOpenDoc={open} />)}
          </ul>
        </details>
      )}
    </div>
  )
}
