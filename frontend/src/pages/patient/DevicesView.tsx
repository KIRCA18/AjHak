import { useEffect } from 'react'
import { Link, useLocation } from 'react-router-dom'
import { dayLabel, fmt1, fmtAgo, fmtLongDate, fmtTime } from '../../components/shared/format'
import { Button, buttonClass } from '../../components/shared/Button'
import { useGlucose } from '../../features/glucose/GlucoseContext'
import { usePatientData } from '../../features/records/PatientDataContext'
import { useDeviceVitals, usePressureReadings } from './DeviceVitalsContext'

/** "Уреди": the CGM sensor, the pulse wearable and the blood-pressure cuff (measured on demand, entered in the journal). */
export function DevicesView() {
  const { pulse, toggle, reset } = useDeviceVitals()
  const beat = pulse.readings.at(-1)
  const cuff = usePressureReadings().at(-1)
  const { hash, search } = useLocation()
  useEffect(() => {
    if (hash === '#pulse-device' || hash === '#pressure-device') document.getElementById(hash.slice(1))?.scrollIntoView({ block: 'nearest' })
  }, [hash])
  const { latest, connected, lastReceivedAt } = useGlucose()
  const { profile } = usePatientData()
  const cgm = profile?.devices.find(d => d.kind.toLowerCase() === 'cgm')
  const streaming = connected && lastReceivedAt != null

  return (
    <div className="mx-auto w-full max-w-3xl space-y-6 px-4 py-5 md:px-6">
      <h1 className="text-xl font-semibold text-ink">Уреди</h1>

      <section aria-labelledby="cgm-h" className="du-card rounded-[var(--radius-sheet)] border border-rule bg-sheet p-4 shadow-none">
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

      <section id="pulse-device" aria-labelledby="pulse-device-title"
        className="du-card rounded-[var(--radius-sheet)] border border-rule bg-sheet p-4 shadow-none">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <h2 id="pulse-device-title" className="text-base font-semibold text-ink">Уред за пулс</h2>
          <span role="status" className="du-badge du-badge-soft border-0 bg-stamp-wash px-3 py-1 text-xs text-stamp">{pulse.running ? 'Во тек' : 'Пауза'}</span>
        </div>
        <p className="mt-3 text-xl font-semibold tabular text-ink" title={beat ? `Симулирано мерење во ${fmtTime(beat.ts)}` : undefined}>
          {beat?.kind === 'pulse' ? `${beat.pulse} уд./мин` : '—'}
        </p>
        <p className="mt-1 text-sm text-ink-soft">Синтетички податоци. Ново мерење на секои 5 секунди.</p>
        <div className="mt-4 flex flex-wrap gap-2">
          <Button variant="primary" onClick={toggle}>{pulse.running ? 'Паузирај' : 'Продолжи'}</Button>
          <Button onClick={reset}>Ресетирај</Button>
        </div>
      </section>

      {/* A cuff measures on demand: no wearable reads blood pressure continuously, so there is no live feed here. */}
      <section id="pressure-device" aria-labelledby="pressure-device-title"
        className="du-card rounded-[var(--radius-sheet)] border border-rule bg-sheet p-4 shadow-none">
        <h2 id="pressure-device-title" className="text-base font-semibold text-ink">Апарат за крвен притисок</h2>
        {cuff?.kind === 'pressure' ? (
          <p className="mt-3 text-ink" title={`Внесено во дневникот: ${fmtLongDate(cuff.ts)}, ${fmtTime(cuff.ts)}`}>
            <span className="text-xl font-semibold tabular">{cuff.systolic}/{cuff.diastolic}</span>{' '}
            <span className="text-sm">mmHg</span>{' '}
            <span className="text-sm text-ink-soft">{dayLabel(cuff.ts).toLowerCase()}, {fmtTime(cuff.ts)}</span>
          </p>
        ) : (
          <p className="mt-3 text-xl font-semibold tabular text-ink-soft">—</p>
        )}
        <p className="mt-1 text-sm text-ink-soft">Измерете го притисокот, па внесете ги вредностите или сликајте го екранот на апаратот.</p>
        <div className="mt-4">
          <Link to={{ pathname: '/dnevnik', search, hash: '#merenje' }} className={buttonClass('primary')}>Внесете мерење</Link>
        </div>
      </section>

      <p className="text-sm text-ink-soft">Наскоро: глукометар и вага.</p>
    </div>
  )
}
