import type { DoctorAlert } from '../../api/types'
import { AnswerMarkdown } from '../../components/shared/AnswerMarkdown'
import { hhmm, isTrend, num1, relative, trendGlyph, trendLabel } from './lib/format'
import { Btn } from './ui'

const priorityLabel: Record<DoctorAlert['priority'], string> = { critical: 'Итно', high: 'Високо', info: 'Информација' }
const priorityMark: Record<DoctorAlert['priority'], string> = {
  critical: 'border-alarm text-alarm',
  high: 'border-caution text-caution',
  info: 'border-rule text-ink-soft',
}
const edge: Record<DoctorAlert['priority'], string> = {
  critical: 'before:bg-alarm', high: 'before:bg-caution', info: 'before:bg-rule',
}
const triggerLabel: Record<string, string> = {
  chat: 'разговор со асистентот', journal: 'запис во дневник', telemetry: 'сензор за глукоза', simulator: 'демо симулатор',
  patient: 'апликацијата на пациентот', doctor: 'лекар', system: 'системот',
}

export function AlertItem({ alert, patientName, selected, fresh, now, onSelect, onAck, onOpenDoc, ackError }: {
  alert: DoctorAlert; patientName: string; selected: boolean; fresh: boolean; now: number
  onSelect: () => void; onAck: () => void; onOpenDoc: (id: string) => void; ackError: string | null
}) {
  const a = alert
  const urgent = a.priority === 'critical' && !a.acknowledged
  const g = a.vitals.glucoseMmol
  const trend = isTrend(a.vitals.glucoseTrend) ? a.vitals.glucoseTrend : null
  const panelId = `alert-${a.id}`

  return (
    <li
      className={`relative rounded-[var(--radius-control)] border before:absolute before:inset-y-2 before:left-0 before:w-[3px] before:rounded-r ${edge[a.priority]} ${
        urgent ? 'border-alarm/40 bg-alarm-wash' : selected ? 'border-stamp/40 bg-sheet' : 'border-transparent bg-transparent hover:border-rule hover:bg-sheet'
      } ${fresh && urgent ? 'vz-attention' : ''} ${a.acknowledged ? 'opacity-90' : ''}`}
    >
      <button
        type="button"
        onClick={onSelect}
        aria-expanded={selected}
        aria-controls={panelId}
        className="block w-full rounded-[var(--radius-control)] py-2.5 pr-3 pl-4 text-left"
      >
        <span className="flex items-center gap-2 text-xs">
          <span className={`rounded-[var(--radius-stamp)] border px-1.5 font-semibold ${priorityMark[a.priority]}`}>{priorityLabel[a.priority]}</span>
          <span className="tabular font-medium text-ink">{hhmm(a.createdAt)}</span>
          <span className="text-ink-soft">{relative(a.createdAt, now)}</span>
          {a.acknowledged && <span className="ml-auto text-ok">Потврдено</span>}
        </span>
        <span className={`mt-1 block leading-snug ${urgent ? 'font-semibold' : 'font-medium'}`}>{a.title}</span>
        <span className="mt-0.5 block text-xs text-ink-soft">
          {patientName}, преку {triggerLabel[a.triggeredBy] ?? 'системот'}
          {g !== null && (
            <>
              , глукоза <span className="tabular font-medium text-ink">{num1(g)}</span> mmol/L
              {trend && <span title={trendLabel[trend]} aria-label={trendLabel[trend]}> {trendGlyph[trend]}</span>}
            </>
          )}
        </span>
        {a.matchedText && (
          <span className="mt-1.5 block border-l-2 border-rule pl-2 font-serif text-sm text-ink-soft italic">„{a.matchedText}“</span>
        )}
      </button>

      {selected && (
        <div id={panelId} className="border-t border-rule/80 px-4 pt-3 pb-4">
          {a.summary
            ? <AnswerMarkdown text={a.summary} onOpenDoc={onOpenDoc} className="text-sm" />
            : <p className="text-sm text-ink-soft">Нема клиничко резиме за овој аларм.</p>}
          <div className="mt-3 flex flex-wrap items-center gap-3">
            {a.acknowledged ? (
              <span className="vz-stamp-in inline-flex -rotate-2 items-center gap-1.5 rounded-[var(--radius-stamp)] border-2 border-ok px-2 py-0.5 text-sm font-semibold text-ok">
                Потврдено во <span className="tabular">{a.acknowledgedAt ? hhmm(a.acknowledgedAt) : hhmm(new Date().toISOString())}</span>
              </span>
            ) : (
              <Btn tone="primary" onClick={onAck}>Потврди прием</Btn>
            )}
            {ackError && <span role="alert" className="text-sm text-alarm">{ackError}</span>}
          </div>
        </div>
      )}
    </li>
  )
}
