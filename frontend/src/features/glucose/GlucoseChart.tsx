import { useId, useMemo } from 'react'
import { Area, AreaChart, CartesianGrid, ReferenceArea, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts'
import type { GlucoseReading } from '../../api/types'
import { fmt1, fmtTime } from '../../components/shared/format'
import { STATUS_WORD, TARGET_HIGH, TARGET_LOW, statusOf } from './glucoseFormat'

interface Point { t: number; v: number }

function ChartTooltip({ active, payload }: { active?: boolean; payload?: { payload: Point }[] }) {
  if (!active || !payload?.length) return null
  const p = payload[0].payload
  return (
    <div className="rounded-[var(--radius-control)] border border-rule bg-sheet px-2.5 py-1.5 text-xs shadow-sm">
      <span className="tabular text-ink-soft">{fmtTime(p.t)}</span>{' '}
      <span className="font-semibold tabular text-ink">{fmt1(p.v)} mmol/L</span>{' '}
      <span className="text-ink-soft">{STATUS_WORD[statusOf(p.v)]}</span>
    </div>
  )
}

/** 6-hour CGM line. In-range in ink-indigo, above target tinted caution, below target alarm. */
export function GlucoseChart({ readings, height = 150 }: { readings: GlucoseReading[]; height?: number }) {
  const gid = useId().replace(/:/g, '')
  const data = useMemo<Point[]>(() => readings.map(r => ({ t: new Date(r.ts).getTime(), v: r.mmol })), [readings])
  if (data.length < 2) return <div style={{ height }} />

  const vals = data.map(d => d.v)
  const max = Math.max(...vals), min = Math.min(...vals)
  const yMax = Math.max(14, Math.ceil(max + 1))
  const yMin = Math.min(2, Math.floor(min - 0.5))
  // Gradient offsets are relative to the data's own bounding box.
  const span = max - min || 1
  const clamp = (x: number) => Math.min(1, Math.max(0, x))
  const offHigh = clamp((max - TARGET_HIGH) / span)
  const offLow = clamp((max - TARGET_LOW) / span)

  const t0 = data[0].t, t1 = data[data.length - 1].t
  const hour = 3600_000
  const ticks: number[] = []
  for (let t = Math.ceil(t0 / (2 * hour)) * 2 * hour; t <= t1; t += 2 * hour) ticks.push(t)

  return (
    <div style={{ height }} className="w-full">
      <ResponsiveContainer width="100%" height="100%">
        <AreaChart data={data} margin={{ top: 6, right: 6, bottom: 0, left: 0 }}>
          <defs>
            <linearGradient id={`s${gid}`} x1="0" y1="0" x2="0" y2="1">
              <stop offset={0} stopColor="var(--color-caution)" />
              <stop offset={offHigh} stopColor="var(--color-caution)" />
              <stop offset={offHigh} stopColor="var(--color-stamp)" />
              <stop offset={offLow} stopColor="var(--color-stamp)" />
              <stop offset={offLow} stopColor="var(--color-alarm)" />
              <stop offset={1} stopColor="var(--color-alarm)" />
            </linearGradient>
            <linearGradient id={`f${gid}`} x1="0" y1="0" x2="0" y2="1">
              <stop offset={0} stopColor="var(--color-stamp)" stopOpacity={0.12} />
              <stop offset={1} stopColor="var(--color-stamp)" stopOpacity={0} />
            </linearGradient>
          </defs>
          <CartesianGrid vertical={false} stroke="var(--color-rule)" strokeOpacity={0.6} />
          <ReferenceArea y1={TARGET_LOW} y2={TARGET_HIGH} fill="var(--color-ok-wash)" fillOpacity={0.8} stroke="none" ifOverflow="visible" />
          <XAxis dataKey="t" type="number" domain={[t0, t1]} ticks={ticks} tickFormatter={fmtTime}
            tick={{ fontSize: 11, fill: 'var(--color-ink-soft)' }} axisLine={false} tickLine={false} />
          <YAxis domain={[yMin, yMax]} ticks={[TARGET_LOW, TARGET_HIGH]} tickFormatter={(v: number) => fmt1(v)}
            tick={{ fontSize: 11, fill: 'var(--color-ink-soft)' }} axisLine={false} tickLine={false} width={34} />
          <Tooltip content={<ChartTooltip />} cursor={{ stroke: 'var(--color-ink-soft)', strokeDasharray: '3 3' }} isAnimationActive={false} />
          <Area type="monotone" dataKey="v" stroke={`url(#s${gid})`} strokeWidth={2} fill={`url(#f${gid})`}
            isAnimationActive={false} dot={false}
            activeDot={{ r: 4, fill: 'var(--color-sheet)', stroke: 'var(--color-ink)', strokeWidth: 2 }} />
        </AreaChart>
      </ResponsiveContainer>
    </div>
  )
}
