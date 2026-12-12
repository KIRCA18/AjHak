import { useEffect } from 'react'
import { useLocation } from 'react-router-dom'
import { fmt1, fmtAgo, fmtLongDate, fmtTime } from '../../components/shared/format'
import { Button } from '../../components/shared/Button'
import { useGlucose } from '../../features/glucose/GlucoseContext'
import { usePatientData } from '../../features/records/PatientDataContext'
import { useDeviceVitals } from './DeviceVitalsContext'


/** "Уреди": the CGM sensor and devices that can be connected later. */
export function DevicesView() {
  const { streams, toggle, reset } = useDeviceVitals()
  const { hash } = useLocation()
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

      {[
        { id: 'pulse' as const, title: 'Уред за пулс' },
        { id: 'pressure' as const, title: 'Апарат за крвен притисок' },
      ].map(device => {
        const stream = streams[device.id]
        const reading = stream.readings.at(-1)
        const value = reading?.kind === 'pulse' ? `${reading.pulse} уд./мин`
          : reading?.kind === 'pressure' ? `${reading.systolic}/${reading.diastolic} mmHg` : '—'
        return (
        <section key={device.id} id={`${device.id}-device`} aria-labelledby={`${device.id}-device-title`}
          className="du-card rounded-[var(--radius-sheet)] border border-rule bg-sheet p-4 shadow-none">
          <div className="flex flex-wrap items-center justify-between gap-3">
            <h2 id={`${device.id}-device-title`} className="text-base font-semibold text-ink">{device.title}</h2>
            <span role="status" className="du-badge du-badge-soft border-0 bg-stamp-wash px-3 py-1 text-xs text-stamp">{stream.running ? 'Во тек' : 'Пауза'}</span>
          </div>
          <p className="mt-3 text-xl font-semibold tabular text-ink" title={reading ? `Симулирано мерење во ${fmtTime(reading.ts)}` : undefined}>{value}</p>
          <p className="mt-1 text-sm text-ink-soft">Синтетички податоци. Ново мерење на секои 5 секунди.</p>
          <div className="mt-4 flex flex-wrap gap-2">
            <Button variant="primary" onClick={() => toggle(device.id)}>{stream.running ? 'Паузирај' : 'Продолжи'}</Button>
            <Button onClick={() => reset(device.id)}>Ресетирај</Button>
          </div>
        </section>
        )
      })}

      <p className="text-sm text-ink-soft">Наскоро: глукометар и вага.</p>
    </div>
  )
}
