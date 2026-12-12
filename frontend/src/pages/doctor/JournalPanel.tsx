import { api } from '../../api/client'
import type { JournalEntry, JournalKind, Measurements } from '../../api/types'
import { useLive } from '../../lib/useLive'
import { ddmm, hhmm, num, num1 } from './lib/format'
import { useResource } from './lib/useResource'
import { Note, Panel } from './ui'

const kindLabel: Record<JournalKind, string> = { meal: 'Оброк', symptom: 'Симптом', measurement: 'Мерење', note: 'Белешка' }
const sourceLabel: Record<JournalEntry['source'], string> = { text: '', voice: 'гласовно', photo: 'со фотографија' }

function measurementsText(m: Measurements): string {
  const parts: string[] = []
  if (m.systolic !== null && m.diastolic !== null) parts.push(`ТА ${m.systolic}/${m.diastolic}`)
  if (m.pulse !== null) parts.push(`пулс ${m.pulse}`)
  if (m.weightKg !== null) parts.push(`${num(m.weightKg)} kg`)
  if (m.glucoseMmol !== null) parts.push(`глукоза ${num1(m.glucoseMmol)}`)
  return parts.join(', ')
}

export function JournalPanel() {
  const res = useResource(api.journal)
  const { setData } = res
  useLive('journal', e => setData(list => [e, ...(list ?? []).filter(x => x.id !== e.id)]))
  useLive('reset', res.reload)
  const entries = (res.data ?? []).slice(0, 12)

  return (
    <Panel title="Дневник на пациентот" id="journal-title" meta="Последни записи">
      {res.error && !entries.length && <Note tone="error" onRetry={res.reload}>{res.error}</Note>}
      {res.loading && !entries.length && !res.error && <Note>Се вчитува дневникот…</Note>}
      {!res.loading && !res.error && !entries.length && <Note>Пациентот сè уште нема записи во дневникот.</Note>}
      {entries.length > 0 && (
        <ol className="px-5 pb-4">
          {entries.map(e => {
            const m = measurementsText(e.measurements)
            return (
              <li key={e.id} className="grid grid-cols-[auto_minmax(0,1fr)] gap-x-3 border-t border-rule/60 py-1.5 text-sm first:border-t-0">
                <span className="tabular text-xs leading-5 text-ink-soft">{ddmm(e.ts)} {hhmm(e.ts)}</span>
                <span className={`text-xs leading-5 ${e.kind === 'symptom' ? 'font-semibold text-ink' : 'text-ink-soft'}`}>{kindLabel[e.kind]}</span>
                <span className="col-span-2 min-w-0 pt-1">
                  {e.text}
                  {m && <span className="tabular text-ink-soft"> {e.text ? `(${m})` : m}</span>}
                  {sourceLabel[e.source] && <span className="text-xs text-ink-soft">, {sourceLabel[e.source]}</span>}
                </span>
              </li>
            )
          })}
        </ol>
      )}
    </Panel>
  )
}
