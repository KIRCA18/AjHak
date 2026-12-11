import type { DoctorAlert } from '../../api/types'
import { AlertItem } from './AlertItem'
import type { AlertsState } from './lib/useAlerts'
import { useNow } from './lib/useResource'
import { Btn } from './ui'

export function AlertInbox({ state, patientName, onOpenDoc }: {
  state: AlertsState; patientName: string; onOpenDoc: (id: string) => void
}) {
  const now = useNow()
  const { pinned, rest, selectedId, select, freshId, ack, ackError } = state
  const total = pinned.length + rest.length

  const item = (a: DoctorAlert) => (
    <AlertItem
      key={a.id}
      alert={a}
      patientName={patientName}
      selected={selectedId === a.id}
      fresh={freshId === a.id}
      now={now}
      onSelect={() => select(selectedId === a.id ? null : a.id)}
      onAck={() => ack(a.id)}
      onOpenDoc={onOpenDoc}
      ackError={selectedId === a.id ? ackError : null}
    />
  )

  return (
    <section aria-labelledby="inbox-title" className="flex min-h-0 flex-col">
      <header className="flex items-baseline gap-2 px-4 pt-4 pb-2">
        <h2 id="inbox-title" className="text-base font-semibold">Аларми</h2>
        <span className="text-xs text-ink-soft tabular">
          {pinned.length > 0 ? `${pinned.length} чека потврда, ${total} вкупно` : `${total} вкупно`}
        </span>
      </header>

      {/* Screen readers hear new critical alerts immediately. */}
      <div aria-live="assertive" aria-atomic="true" className="sr-only">{state.announcement}</div>

      <div className="relative min-h-0 flex-1 overflow-y-auto px-2 pb-4">
        {state.error && !total && (
          <div role="alert" className="mx-2 rounded-[var(--radius-control)] border border-rule bg-sheet p-3 text-sm">
            <p className="text-alarm">{state.error}</p>
            <Btn className="mt-2" onClick={state.reload}>Обиди се повторно</Btn>
          </div>
        )}
        {state.loading && !total && !state.error && <p className="px-2 py-3 text-sm text-ink-soft">Се вчитуваат алармите…</p>}
        {!state.loading && !state.error && total === 0 && (
          <p className="px-2 py-3 text-sm text-ink-soft">
            Нема аларми. Итните известувања од пациентот ќе се појават тука веднаш, со звучен сигнал.
          </p>
        )}

        {pinned.length > 0 && (
          <ul aria-label="Итни аларми што чекаат потврда" className="mb-3 space-y-1.5">{pinned.map(item)}</ul>
        )}
        {rest.length > 0 && (
          <>
            {pinned.length > 0 && <h3 className="px-2 pb-1 text-xs font-medium text-ink-soft">Претходни</h3>}
            <ul aria-label="Аларми" className="space-y-1">{rest.map(item)}</ul>
          </>
        )}
      </div>
    </section>
  )
}
