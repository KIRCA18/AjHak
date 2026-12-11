import { useMemo } from 'react'
import { CartesianGrid, ComposedChart, Line, ReferenceArea, ReferenceLine, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts'
import { api } from '../../api/client'
import type { GlucoseReading } from '../../api/types'
import { useLive } from '../../lib/useLive'
import { ddmm, hhmm, num, num1, trendGlyph, trendLabel } from './lib/format'
import { useResource } from './lib/useResource'
import { Note, Panel } from './ui'

const LOW = 3.9, HIGH = 10
const WINDOW_MS = 168 * 3600 * 1000
const fetch7d = () => api.glucose(168)

interface Point { t: number; mmol: number; out: number | null }

function stats(rs: GlucoseReading[]) {
  const n = rs.length
  if (!n) return null
  let below = 0, above = 0, sum = 0
  for (const r of rs) { sum += r.mmol; if (r.mmol < LOW) below++; else if (r.mmol > HIGH) above++ }
  const pct = (k: number) => Math.round((k / n) * 100)
  return { n, avg: sum / n, below: pct(below), above: pct(above), inRange: 100 - pct(below) - pct(above) }
}

function TirBar({ below, inRange, above }: { below: number; inRange: number; above: number }) {
  const seg = [
    { v: below, cls: 'bg-caution', label: 'под 3,9' },
    { v: inRange, cls: 'bg-ok', label: 'во опсег' },
    { v: above, cls: 'bg-caution/60', label: 'над 10' },
  ].filter(s => s.v > 0)
  return (
    <div className="flex h-2 w-full gap-[2px] overflow-hidden rounded-full" aria-hidden="true">
      {seg.map(s => <div key={s.label} className={s.cls} style={{ width: `${s.v}%` }} />)}
    </div>
  )
}

function ChartTip({ active, payload }: { active?: boolean; payload?: { payload: Point }[] }) {
  if (!active || !payload?.length) return null
  const p = payload[0].payload
  const iso = new Date(p.t).toISOString()
  return (
    <div className="rounded-[var(--radius-control)] border border-rule bg-sheet px-2.5 py-1.5 text-xs shadow-sm">
      <div className="text-ink-soft tabular">{ddmm(iso)} {hhmm(iso)}</div>
      <div><span className="tabular text-sm font-semibold">{num1(p.mmol)}</span> mmol/L</div>
    </div>
  )
}

export function GlucosePanel() {
  const res = useResource(fetch7d)
  const { setData } = res
  useLive('glucose', r => setData(list => {
    const next = [...(list ?? []).filter(x => x.ts !== r.ts), r]
    const cutoff = new Date(r.ts).getTime() - WINDOW_MS
    return next.filter(x => new Date(x.ts).getTime() >= cutoff)
  }))
  useLive('reset', res.reload)

  const readings = useMemo(() => res.data ?? [], [res.data])
  const s = useMemo(() => stats(readings), [readings])
  const points = useMemo<Point[]>(() => readings.map(r => {
    const out = r.mmol > HIGH || r.mmol < LOW ? r.mmol : null
    return { t: new Date(r.ts).getTime(), mmol: r.mmol, out }
  }), [readings])
  const midnights = useMemo(() => {
    if (!points.length) return []
    const d = new Date(points[0].t); d.setHours(24, 0, 0, 0)
    const ticks: number[] = []
    for (let t = d.getTime(); t <= points[points.length - 1].t; t += 86400000) ticks.push(t)
    return ticks
  }, [points])
  const last = readings[readings.length - 1]
  const yMax = Math.max(16, Math.ceil(Math.max(0, ...readings.map(r => r.mmol)) + 1))

  return (
    <Panel
      title="Глукоза, последни 7 дена"
      id="glucose-title"
      meta="Сензор (CGM), целен опсег 3,9–10 mmol/L"
      actions={last && (
        <p className="text-sm">
          <span className="text-ink-soft">Сега </span>
          <span className={`tabular text-xl font-semibold ${last.mmol > HIGH || last.mmol < LOW ? 'text-caution' : ''}`}>{num1(last.mmol)}</span>
          <span className="text-ink-soft"> mmol/L </span>
          <span title={trendLabel[last.trend]} aria-label={trendLabel[last.trend]}>{trendGlyph[last.trend]}</span>
          <span className="tabular text-xs text-ink-soft"> {hhmm(last.ts)}</span>
        </p>
      )}
    >
      {res.error && !readings.length && <Note tone="error" onRetry={res.reload}>{res.error}</Note>}
      {res.loading && !readings.length && !res.error && <Note>Се вчитуваат мерењата…</Note>}
      {!res.loading && !res.error && !readings.length && <Note>Сè уште нема мерења од сензорот.</Note>}

      {readings.length > 0 && s && (
        <>
          <div className="h-56 px-2" role="img" aria-label={`Глукоза за 7 дена: просек ${num1(s.avg)} mmol/L, ${s.inRange}% во целниот опсег`}>
            <ResponsiveContainer width="100%" height="100%">
              <ComposedChart data={points} margin={{ top: 8, right: 16, bottom: 0, left: -8 }}>
                <CartesianGrid vertical={false} stroke="var(--color-rule)" strokeOpacity={0.6} />
                <ReferenceArea y1={LOW} y2={HIGH} fill="var(--color-ok-wash)" fillOpacity={0.8} ifOverflow="hidden" />
                <ReferenceLine y={HIGH} stroke="var(--color-ok)" strokeDasharray="3 3" strokeOpacity={0.5} />
                <ReferenceLine y={LOW} stroke="var(--color-ok)" strokeDasharray="3 3" strokeOpacity={0.5} />
                <XAxis dataKey="t" type="number" scale="time" domain={['dataMin', 'dataMax']} ticks={midnights}
                  tickFormatter={t => ddmm(new Date(t).toISOString())} tick={{ fontSize: 12, fill: 'var(--color-ink-soft)' }}
                  axisLine={{ stroke: 'var(--color-rule)' }} tickLine={false} />
                <YAxis domain={[2, yMax]} ticks={[LOW, HIGH, 15]} tickFormatter={v => num(v)} width={40}
                  tick={{ fontSize: 12, fill: 'var(--color-ink-soft)' }} axisLine={false} tickLine={false} />
                <Tooltip content={<ChartTip />} cursor={{ stroke: 'var(--color-ink-soft)', strokeWidth: 1 }} isAnimationActive={false} />
                <Line dataKey="mmol" stroke="var(--color-stamp)" strokeWidth={1.5} dot={false} isAnimationActive={false} activeDot={{ r: 4, stroke: 'var(--color-sheet)', strokeWidth: 2 }} />
                <Line dataKey="out" stroke="var(--color-caution)" strokeWidth={2.5} dot={false} connectNulls={false} isAnimationActive={false} activeDot={false} />
              </ComposedChart>
            </ResponsiveContainer>
          </div>

          <div className="grid gap-2 px-5 pt-2 pb-4">
            <TirBar below={s.below} inRange={s.inRange} above={s.above} />
            <p className="text-sm text-ink-soft">
              <span className="font-semibold text-ink tabular">{s.inRange}%</span> од времето во целниот опсег,{' '}
              <span className="tabular text-ink">{s.above}%</span> над 10,{' '}
              <span className="tabular text-ink">{s.below}%</span> под 3,9. Просек{' '}
              <span className="tabular text-ink">{num1(s.avg)}</span> mmol/L од <span className="tabular">{s.n}</span> мерења.
            </p>
          </div>
        </>
      )}
    </Panel>
  )
}
