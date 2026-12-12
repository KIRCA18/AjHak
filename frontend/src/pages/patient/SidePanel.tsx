import { Button } from '../../components/shared/Button'
import { InlineStamp } from '../../components/shared/Stamp'
import { useChat } from '../../features/chat/ChatContext'
import { ConversationList } from '../../features/chat/ConversationList'
import { useDocViewer } from '../../features/records/DocViewerContext'
import { usePatientData } from '../../features/records/PatientDataContext'
import { HEALTH_WIDGETS } from './HealthWidgets'

/** Health graphs rendered from the shared, ordered widget configuration. */
export function SidePanel({ withHistory = false }: { withHistory?: boolean }) {
  const { profile, error, reload } = usePatientData()
  const { activeFactIds, activeKey } = useChat()
  const { open } = useDocViewer()
  const usedFacts = profile?.facts.filter(f => activeFactIds.includes(f.id)) ?? []

  return (
    <div className="space-y-3 p-3">
      {withHistory && (
        <details className="group rounded-[var(--radius-control)] bg-paper px-3">
          <summary className="flex min-h-11 cursor-pointer list-none items-center justify-between gap-2 text-sm font-medium text-ink [&::-webkit-details-marker]:hidden">
            Разговори <span className="text-stamp group-open:rotate-180" aria-hidden="true">⌄</span>
          </summary>
          <div className="pb-3"><ConversationList /></div>
        </details>
      )}

      {HEALTH_WIDGETS.map(({ id, Component }) => <Component key={id} />)}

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
          <ul className="space-y-2 px-3 pb-3">
            {usedFacts.map(f => (
              <li key={f.id} data-used className="text-sm text-ink">
                {f.label}{f.sourceDocId && <> <InlineStamp docId={f.sourceDocId} onOpen={open} /></>}
              </li>
            ))}
          </ul>
        </details>
      )}
    </div>
  )
}
