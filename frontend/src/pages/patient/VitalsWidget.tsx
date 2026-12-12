import { useId, useMemo } from 'react'
import { Link, useLocation } from 'react-router-dom'
import { Area, ComposedChart, Line, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts'
import { fmtLongDate, fmtNum, fmtTime } from '../../components/shared/format'
import { useDeviceVitals, type DeviceVitalReading, type VitalKind } from './DeviceVitalsContext'

interface Point { t: number; value: number; lower?: number; simulated: boolean }
const dateTick = (t: number) => {
  const d = new Date(t)
  return `${String(d.getDate()).padStart(2, '0')}.${String(d.getMonth() + 1).padStart(2, '0')}`
}

const timeTick = (t: number) => `${fmtTime(t)}:${String(new Date(t).getSeconds()).padStart(2, '0')}`

function ReadingTooltip({ active, payload, kind }: { active?: boolean; payload?: { payload: Point }[]; kind: VitalKind }) {
  if (!active || !payload?.length) return null
  const p = payload[0].payload
  return (
    <div className="rounded-[var(--radius-control)] border border-rule bg-sheet px-2.5 py-2 text-xs shadow-sm">
      <p className="text-ink-soft">{fmtLongDate(new Date(p.t))}, {timeTick(p.t)}</p>
      <p className="font-semibold tabular text-ink">{fmtNum(p.value)}{kind === 'pressure' ? `/${fmtNum(p.lower!)}` : ''} {kind === 'pulse' ? 'уд./мин' : 'mmHg'}</p>
    </div>
  )
}

/** Device graph; source metadata stays with each reading without adding a badge to the widget. */
export function VitalsWidget({ kind, readings }: { kind: VitalKind; readings?: readonly DeviceVitalReading[] }) {
  const { streams } = useDeviceVitals()
  const stream = streams[kind]
  const deviceReadings = readings ?? stream.readings
  const { search } = useLocation()
  const id = useId()
  const title = kind === 'pulse' ? 'Пулс' : 'Крвен притисок'
  const unit = kind === 'pulse' ? 'уд./мин' : 'mmHg'
  const points = useMemo<Point[]>(() => deviceReadings.flatMap(r => {
    const t = new Date(r.ts).getTime()
    const simulated = r.source === 'simulation'
    if (!Number.isFinite(t) || !r.deviceId.trim()) return []
    if (kind === 'pulse' && r.kind === 'pulse' && Number.isFinite(r.pulse)) return [{ t, value: r.pulse, simulated }]
    if (kind === 'pressure' && r.kind === 'pressure' && Number.isFinite(r.systolic) && Number.isFinite(r.diastolic)) {
      return [{ t, value: r.systolic, lower: r.diastolic, simulated }]
    }
    return []
  }).sort((a, b) => a.t - b.t).slice(-14), [deviceReadings, kind])
  const latest = points.at(-1)
  const value = latest ? `${fmtNum(latest.value)}${kind === 'pressure' ? `/${fmtNum(latest.lower!)}` : ''}` : ''
  const xDomain = latest && points.length === 1 ? [latest.t - 3600_000, latest.t + 3600_000] : ['dataMin', 'dataMax']
  const shortWindow = latest && latest.t - points[0].t < 86400_000

  return (
    <section aria-labelledby={`${id}-title`} className="min-w-0 rounded-[var(--radius-sheet)] bg-paper p-3">
      <div className="flex items-center justify-between gap-2">
        <h2 id={`${id}-title`} className="text-sm font-semibold text-ink">{title}</h2>
        <Link to={{ pathname: '/uredi', search, hash: `#${kind}-device` }} className="flex min-h-8 items-center text-xs font-medium text-stamp hover:underline">Уреди</Link>
      </div>
      {latest?.simulated && !stream.running && <p className="mt-1 text-xs font-medium text-ink-soft">Пауза</p>}
      {latest ? (
        <>
          <div className="mt-1 flex flex-wrap items-baseline gap-x-1.5 gap-y-1">
            <span className="text-xl font-semibold tabular text-ink">{value}</span>
            <span className="text-xs text-ink-soft">{unit}</span>
            <time dateTime={new Date(latest.t).toISOString()} className="ml-auto text-xs tabular text-ink-soft"
              title={`Последно мерење: ${fmtLongDate(new Date(latest.t))}, ${timeTick(latest.t)}`}>{shortWindow ? timeTick(latest.t) : dateTick(latest.t)}</time>
          </div>
          <div className="mt-2 h-24 w-full" role="img" aria-label={`${title}: ${value} ${unit}. ${latest.simulated ? 'Синтетички податоци.' : 'Надворешен уред.'} Последни ${points.length} мерења.`}>
            <ResponsiveContainer width="100%" height="100%">
              <ComposedChart data={points} margin={{ top: 6, right: 4, bottom: 0, left: 0 }}>
                <XAxis dataKey="t" type="number" domain={xDomain} tickFormatter={shortWindow ? timeTick : dateTick} minTickGap={40}
                  ticks={points.length > 1 ? [points[0].t, latest.t] : [latest.t]}
                  tick={{ fontSize: 10, fill: 'var(--color-ink-soft)' }} axisLine={false} tickLine={false} height={20} />
                <YAxis domain={['dataMin - 5', 'dataMax + 5']} width={30} tickCount={3} allowDecimals={false}
                  tick={{ fontSize: 10, fill: 'var(--color-ink-soft)' }} axisLine={false} tickLine={false} />
                <Tooltip content={<ReadingTooltip kind={kind} />} isAnimationActive={false} cursor={{ stroke: 'var(--color-rule)' }} />
                {kind === 'pulse' ? (
                  <Area dataKey="value" type="linear" stroke="var(--color-stamp)" strokeWidth={2} fill="var(--color-stamp-wash)"
                    dot={points.length === 1 ? { r: 3 } : false} activeDot={{ r: 4 }} isAnimationActive={false} />
                ) : (
                  <>
                    <Line dataKey="value" name="Горен" type="linear" stroke="var(--color-stamp)" strokeWidth={2}
                      dot={points.length === 1 ? { r: 3 } : false} activeDot={{ r: 4 }} isAnimationActive={false} />
                    <Line dataKey="lower" name="Долен" type="linear" stroke="var(--color-ink-soft)" strokeWidth={2} strokeDasharray="4 3"
                      dot={points.length === 1 ? { r: 3 } : false} activeDot={{ r: 4 }} isAnimationActive={false} />
                  </>
                )}
              </ComposedChart>
            </ResponsiveContainer>
          </div>
          {kind === 'pressure' && <p className="mt-1 flex gap-3 text-xs"><span className="text-stamp">━ Горен</span><span className="text-ink-soft">┄ Долен</span></p>}
        </>
      ) : (
        <div className="mt-1">
          <p className="flex items-baseline gap-1.5"><span className="text-xl tabular text-ink-soft">—</span><span className="text-xs text-ink-soft">{unit}</span></p>
          <div className="mt-2 flex h-24 items-center justify-center rounded-[var(--radius-control)] border border-dashed border-rule px-3 text-center text-xs text-ink-soft" role="status">
            Чека мерења од уред
          </div>
        </div>
      )}
    </section>
  )
}
