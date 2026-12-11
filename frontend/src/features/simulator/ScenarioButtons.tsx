import { useState } from 'react'
import { api } from '../../api/client'
import { errorText } from '../../pages/doctor/lib/format'
import type { Notify } from './Toasts'

interface Action { key: string; label: string; hint: string; run: () => Promise<unknown>; done: string; tone?: 'alarm' }

const actions: Action[] = [
  { key: 'spike', label: 'Скок на шеќер (15,8)', hint: 'Сензорот расте во 4 мерења; пациентот добива совет за оброк.',
    run: () => api.demoGlucoseSpike(15.8), done: 'Шеќерот расте кон 15,8 mmol/L во следните мерења.' },
  { key: 'hypo', label: 'Хипогликемија (3,6)', hint: 'Пад под 3,9; лекарот добива аларм со висок приоритет.',
    run: () => api.demoHypo(3.6), done: 'Шеќерот паѓа кон 3,6 mmol/L.' },
  { key: 'chest', label: 'Болка во градите', hint: 'Итен екран кај пациентот, итен аларм кај лекарот.',
    run: () => api.demoChestPain(), done: 'Пратен е сигнал за болка во градите. Лекарот е известен.', tone: 'alarm' },
]

export function ScenarioButtons({ notify }: { notify: Notify }) {
  const [busy, setBusy] = useState<string | null>(null)
  const [confirmReset, setConfirmReset] = useState(false)

  const run = async (key: string, fn: () => Promise<unknown>, done: string) => {
    setBusy(key)
    try { await fn(); notify(done) } catch (e) { notify(errorText(e), 'error') } finally { setBusy(null) }
  }

  return (
    <div className="grid gap-2">
      {actions.map(a => (
        <button
          key={a.key}
          type="button"
          disabled={busy !== null}
          onClick={() => run(a.key, a.run, a.done)}
          className={`grid rounded-[var(--radius-control)] border bg-sheet px-3 py-2 text-left transition-colors disabled:opacity-60 ${
            a.tone === 'alarm' ? 'border-alarm/40 hover:bg-alarm-wash' : 'border-rule hover:border-stamp/40 hover:bg-stamp-wash'
          }`}
        >
          <span className={`font-medium ${a.tone === 'alarm' ? 'text-alarm' : ''}`}>{busy === a.key ? 'Се праќа…' : a.label}</span>
          <span className="text-xs text-ink-soft">{a.hint}</span>
        </button>
      ))}

      <div className="mt-1 flex flex-wrap items-center gap-2 border-t border-rule pt-3">
        {confirmReset ? (
          <>
            <span className="text-sm">Ќе се избришат новите записи, алармите и скенираните документи.</span>
            <button type="button" disabled={busy !== null}
              onClick={() => { setConfirmReset(false); run('reset', api.demoReset, 'Демото е ресетирано.') }}
              className="rounded-[var(--radius-control)] border border-alarm/50 bg-sheet px-3 py-1.5 text-sm font-medium text-alarm hover:bg-alarm-wash">
              Да, ресетирај
            </button>
            <button type="button" onClick={() => setConfirmReset(false)} className="rounded-[var(--radius-control)] px-3 py-1.5 text-sm text-ink-soft hover:text-ink">
              Откажи
            </button>
          </>
        ) : (
          <button type="button" disabled={busy !== null} onClick={() => setConfirmReset(true)}
            className="rounded-[var(--radius-control)] border border-rule bg-sheet px-3 py-1.5 text-sm hover:bg-stamp-wash">
            {busy === 'reset' ? 'Се ресетира…' : 'Ресетирај демо'}
          </button>
        )}
      </div>
    </div>
  )
}
