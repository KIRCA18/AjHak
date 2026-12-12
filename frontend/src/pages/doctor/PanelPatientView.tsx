import { Link } from 'react-router-dom'
import type { PanelPatient } from '../../api/types'
import { statusStyle } from './PatientList'
import { WeeklyActivityPanel } from './WeeklyActivityPanel'
import { Group, Panel } from './ui'

export function BackToList() {
  return (
    <Link to="/doctor" className="inline-flex min-h-11 items-center gap-1 text-sm font-medium text-stamp underline-offset-4 hover:underline">
      <span aria-hidden="true">←</span> Сите пациенти
    </Link>
  )
}

/** A patient without a live record in this demo: diagnoses, key values and the week from the list data. */
export function PanelPatientView({ p }: { p: PanelPatient }) {
  const s = statusStyle[p.status] ?? statusStyle.stable
  return (
    <main id="doctor-main" className="mx-auto w-full max-w-6xl flex-1 px-5 py-5 lg:px-7">
      <BackToList />
      <header className="mt-2 flex flex-wrap items-center gap-x-6 gap-y-3 rounded-[var(--radius-sheet)] border border-rule bg-sheet px-5 py-4">
        <div className="min-w-0">
          <h1 className="text-2xl leading-tight font-semibold">{p.fullName}</h1>
          <p className="tabular text-sm text-ink-soft">{p.age} год., {p.city} · {p.therapyCount} {p.therapyCount === 1 ? 'лек' : 'лекови'} во терапија</p>
        </div>
        <div className="flex flex-wrap items-center gap-2 sm:ml-auto">
          <span className={`inline-flex items-center gap-1.5 rounded-[var(--radius-stamp)] px-2 py-1 text-sm font-semibold ${s.chip}`}>
            <span aria-hidden="true" className={`size-2 rounded-full ${s.dot}`} />{s.label}: {p.statusReason}
          </span>
          {p.allergies.length > 0 && (
            <span className="rounded-[var(--radius-stamp)] bg-caution-wash px-2 py-1 text-sm font-semibold">Алергија на {p.allergies.join(', ')}</span>
          )}
        </div>
      </header>

      <div className="mt-5 grid min-w-0 grid-cols-1 items-start gap-5 min-[1100px]:grid-cols-[minmax(0,20rem)_minmax(0,1fr)]">
        <Panel title="Картон" id="dx-title">
          <div className="space-y-4 px-5 pb-4">
            <Group title="Дијагнози">
              <ul className="divide-y divide-rule">
                {p.diagnoses.map(d => (
                  <li key={d.label} className="grid grid-cols-[3.5rem_1fr] gap-x-2 py-1.5">
                    <span className="tabular pt-0.5 text-xs font-semibold text-ink-soft">{d.code ?? ''}</span>
                    <span className="min-w-0">
                      <span className="block leading-snug font-medium">{d.label}</span>
                      {d.since && <span className="block text-xs text-ink-soft">од {d.since.slice(0, 4)}</span>}
                    </span>
                  </li>
                ))}
              </ul>
            </Group>
            {p.keyValues.length > 0 && (
              <Group title="Последни вредности">
                <ul className="grid grid-cols-2 gap-2">
                  {p.keyValues.map(k => (
                    <li key={k.label} className={`rounded-[var(--radius-control)] border px-3 py-2 ${k.flag ? 'border-caution/40 bg-caution-wash' : 'border-rule'}`}>
                      <div className="tabular font-semibold">{k.value}{k.flag === 'high' ? ' ↑' : k.flag === 'low' ? ' ↓' : ''}</div>
                      <div className="text-xs text-ink-soft">{k.label}</div>
                    </li>
                  ))}
                </ul>
              </Group>
            )}
            <p className="text-xs text-ink-soft">Примерни податоци (синтетички пациент).</p>
          </div>
        </Panel>
        <WeeklyActivityPanel key={p.id} patientId={p.id} />
      </div>
    </main>
  )
}
