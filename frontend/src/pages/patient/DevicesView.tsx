import { fmt1, fmtAgo, fmtLongDate, fmtTime } from '../../components/shared/format'
import { useGlucose } from '../../features/glucose/GlucoseContext'
import { usePatientData } from '../../features/records/PatientDataContext'

const SOON = [
  { label: 'Глукометар', note: 'Мерења од прст, со автоматски запис во дневникот.' },
  { label: 'Апарат за притисок', note: 'Притисок и пулс, за лекарот да ги види пред прегледот.' },
  { label: 'Вага', note: 'Нагло зголемување на тежината може да значи задржување течности.' },
]

/** "Уреди": the CGM sensor and devices that can be connected later. */
export function DevicesView() {
  const { latest, connected, lastReceivedAt } = useGlucose()
  const { profile } = usePatientData()
  const cgm = profile?.devices.find(d => d.kind.toLowerCase() === 'cgm')
  const streaming = connected && lastReceivedAt != null

  return (
    <div className="mx-auto w-full max-w-3xl space-y-6 px-4 py-5 md:px-6">
      <header>
        <h1 className="text-xl font-semibold text-ink">Уреди</h1>
        <p className="mt-1 text-sm text-ink-soft">Мерењата од поврзаните уреди стигнуваат автоматски и Везилка ги користи во одговорите.</p>
      </header>

      <section aria-labelledby="cgm-h" className="rounded-[var(--radius-sheet)] border border-rule bg-sheet p-4">
        <div className="flex flex-wrap items-start justify-between gap-3">
          <div>
            <h2 id="cgm-h" className="text-base font-semibold text-ink">{cgm?.label ?? 'Сензор за глукоза (CGM)'}</h2>
            {cgm?.since && <p className="text-sm text-ink-soft">Поставен на {fmtLongDate(cgm.since)}</p>}
          </div>
          <p className={`flex items-center gap-2 rounded-full px-3 py-1 text-sm ${streaming ? 'bg-ok-wash text-ink' : 'bg-paper text-ink-soft ring-1 ring-rule'}`}>
            <span className={`size-2 rounded-full ${streaming ? 'bg-ok' : connected ? 'bg-caution' : 'border border-ink-soft'}`} aria-hidden="true" />
            {streaming ? 'Поврзан, праќа мерења' : connected ? 'Поврзан, чека мерење' : 'Нема врска'}
          </p>
        </div>
        <dl className="mt-4 grid grid-cols-2 gap-3 text-sm">
          <div>
            <dt className="text-xs text-ink-soft">Последно мерење</dt>
            <dd className="mt-0.5 text-ink">{latest ? <><span className="font-semibold tabular">{fmt1(latest.mmol)}</span> mmol/L, во <span className="tabular">{fmtTime(latest.ts)}</span></> : 'Нема'}</dd>
          </div>
          <div>
            <dt className="text-xs text-ink-soft">Примено</dt>
            <dd className="mt-0.5 text-ink">{lastReceivedAt ? fmtAgo(lastReceivedAt) : 'Сè уште нема во живо'}</dd>
          </div>
        </dl>
        {!connected && <p className="mt-3 text-sm text-ink">Проверете ја интернет врската. Мерењата ќе продолжат кога врската ќе се врати.</p>}
      </section>

      <section aria-labelledby="soon-h">
        <h2 id="soon-h" className="mb-2 text-base font-semibold text-ink">Наскоро</h2>
        <ul className="divide-y divide-rule overflow-hidden rounded-[var(--radius-sheet)] border border-rule bg-sheet">
          {SOON.map(d => (
            <li key={d.label} className="flex items-start gap-3 px-4 py-3">
              <div className="min-w-0 flex-1">
                <p className="text-base text-ink">{d.label}</p>
                <p className="text-sm text-ink-soft">{d.note}</p>
              </div>
              <span className="shrink-0 rounded-[var(--radius-stamp)] bg-paper px-2 py-0.5 text-xs text-ink-soft ring-1 ring-rule">наскоро</span>
            </li>
          ))}
        </ul>
      </section>
    </div>
  )
}
