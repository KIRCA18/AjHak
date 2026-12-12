import { fmt1, fmtAgo, fmtLongDate, fmtTime } from '../../components/shared/format'
import { useGlucose } from '../../features/glucose/GlucoseContext'
import { usePatientData } from '../../features/records/PatientDataContext'


/** "Уреди": the CGM sensor and devices that can be connected later. */
export function DevicesView() {
  const { latest, connected, lastReceivedAt } = useGlucose()
  const { profile } = usePatientData()
  const cgm = profile?.devices.find(d => d.kind.toLowerCase() === 'cgm')
  const streaming = connected && lastReceivedAt != null

  return (
    <div className="mx-auto w-full max-w-3xl space-y-6 px-4 py-5 md:px-6">
      <h1 className="text-xl font-semibold text-ink">Уреди</h1>

      <section aria-labelledby="cgm-h" className="rounded-[var(--radius-sheet)] border border-rule bg-sheet p-4">
        <div className="flex flex-wrap items-start justify-between gap-3">
          <h2 id="cgm-h" className="text-base font-semibold text-ink" title={cgm?.since ? `Поставен на ${fmtLongDate(cgm.since)}` : undefined}>{cgm?.label ?? 'Сензор за глукоза (CGM)'}</h2>
          <p className={`flex items-center gap-2 rounded-full px-3 py-1 text-sm ${streaming ? 'bg-ok-wash text-ink' : 'bg-paper text-ink-soft'}`}>
            <span className={`size-2 rounded-full ${streaming ? 'bg-ok' : connected ? 'bg-caution' : 'border border-ink-soft'}`} aria-hidden="true" />
            {streaming ? 'Поврзан' : connected ? 'Чека мерење' : 'Нема врска'}
          </p>
        </div>
        {latest && (
          <p className="mt-3 text-sm text-ink" title={`Примено ${lastReceivedAt ? fmtAgo(lastReceivedAt) : 'сè уште не во живо'}`}>
            Последно мерење <span className="font-semibold tabular">{fmt1(latest.mmol)}</span> mmol/L во <span className="tabular">{fmtTime(latest.ts)}</span>
          </p>
        )}
        {!connected && <p className="mt-3 text-sm text-ink">Проверете ја интернет врската. Мерењата ќе продолжат кога врската ќе се врати.</p>}
      </section>

      <p className="text-sm text-ink-soft">Наскоро: глукометар, апарат за притисок и вага.</p>
    </div>
  )
}
