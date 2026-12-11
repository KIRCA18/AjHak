import { useEffect, useState } from 'react'
import { fmt1, fmtAgo, fmtTime } from '../../components/shared/format'
import { Skeleton } from '../../components/shared/Spinner'
import { useGlucose } from './GlucoseContext'
import { GlucoseChart } from './GlucoseChart'
import { STATUS_DOT, STATUS_TEXT, STATUS_WORD, TREND_WORD, statusOf } from './glucoseFormat'
import { TrendArrow } from './TrendArrow'

function useNow(ms = 15000) {
  const [now, setNow] = useState(Date.now())
  useEffect(() => { const t = setInterval(() => setNow(Date.now()), ms); return () => clearInterval(t) }, [ms])
  return now
}

/** "Глукоза сега": big current value, trend, status word and the 6 h chart. */
export function GlucosePanel({ chartHeight = 150 }: { chartHeight?: number }) {
  const { readings, latest, loading, error, lastReceivedAt } = useGlucose()
  const now = useNow()

  return (
    <section aria-labelledby="glu-h" className="rounded-[var(--radius-sheet)] border border-rule bg-sheet p-4">
      <div className="flex flex-wrap items-baseline justify-between gap-x-2">
        <h2 id="glu-h" className="text-sm font-semibold text-ink">Глукоза сега</h2>
        {latest && (
          <span className="text-xs text-ink-soft">
            {lastReceivedAt ? `Сензор, ${fmtAgo(lastReceivedAt, now)}` : `Сензор, ${fmtTime(latest.ts)}`}
          </span>
        )}
      </div>

      {loading && !latest && (
        <div className="mt-3 space-y-3"><Skeleton className="h-12 w-40" /><Skeleton className="h-[150px] w-full" /></div>
      )}
      {!loading && !latest && (
        <p className="mt-2 text-sm text-ink-soft">{error ?? 'Сè уште нема мерење од сензорот.'} Проверете дали сензорот е поврзан во делот Уреди.</p>
      )}

      {latest && (() => {
        const st = statusOf(latest.mmol)
        return (
          <>
            <div className="mt-1 flex items-center gap-3" aria-live="polite">
              <p className="flex items-baseline gap-1.5">
                <span className={`text-3xl font-semibold leading-none tabular ${STATUS_TEXT[st]}`}>{fmt1(latest.mmol)}</span>
                <span className="text-sm text-ink-soft">mmol/L</span>
              </p>
              <TrendArrow trend={latest.trend} className={`size-7 ${STATUS_TEXT[st]}`} />
            </div>
            <p className="mt-2 flex items-center gap-2 text-sm text-ink">
              <span className={`size-2.5 rounded-full ${STATUS_DOT[st]}`} aria-hidden="true" />
              <span className="font-medium">{STATUS_WORD[st]}</span>
              <span className="text-ink-soft">{TREND_WORD[latest.trend]}</span>
            </p>
            <div className="mt-3" aria-label="График на глукозата во последните 6 часа" role="img">
              <GlucoseChart readings={readings} height={chartHeight} />
            </div>
            <p className="mt-1 text-xs text-ink-soft">Последни 6 часа. Целен опсег 3,9–10,0 mmol/L.</p>
          </>
        )
      })()}
    </section>
  )
}

/** One-line glucose strip for phones, above the chat. Tapping expands the chart. */
export function GlucoseStrip() {
  const { readings, latest } = useGlucose()
  const [open, setOpen] = useState(false)
  if (!latest) return null
  const st = statusOf(latest.mmol)
  return (
    <div className="border-b border-rule bg-sheet px-4">
      <button type="button" onClick={() => setOpen(o => !o)} aria-expanded={open}
        className="flex h-11 w-full items-center gap-2 text-left text-sm">
        <span className={`size-2.5 rounded-full ${STATUS_DOT[st]}`} aria-hidden="true" />
        <span className="text-ink-soft">Глукоза</span>
        <span className={`font-semibold tabular ${STATUS_TEXT[st]}`}>{fmt1(latest.mmol)}</span>
        <span className="text-xs text-ink-soft">mmol/L</span>
        <TrendArrow trend={latest.trend} className={`size-4 ${STATUS_TEXT[st]}`} />
        <span className="text-ink">{STATUS_WORD[st]}</span>
        <span className="ml-auto text-xs text-stamp">{open ? 'Скриј' : 'График'}</span>
      </button>
      {open && <div className="pb-3"><GlucoseChart readings={readings} height={130} /></div>}
    </div>
  )
}
