import { useId, type ReactNode } from 'react'
import { Link, useLocation } from 'react-router-dom'

type Metric = 'glucose' | 'pulse' | 'pressure'

const ICON_PATH: Record<Metric, string> = {
  glucose: 'M12 3C9 7 6 10 6 14a6 6 0 0 0 12 0c0-4-3-7-6-11Z M9 15a3 3 0 0 0 3 3',
  pulse: 'M2 12h5l3-7 4 14 3-7h5',
  pressure: 'M5 18a9 9 0 1 1 14 0 M12 7v2 M5 12h2 M17 12h2 M12 15l4-5 M9 18h6',
}

/** A shared frame keeps additional metric widgets consistent with the device graphs. */
export function HealthWidgetFrame({ metric, title, children }: { metric: Metric; title: string; children: ReactNode }) {
  const id = useId()
  const { search } = useLocation()
  return (
    <section aria-labelledby={id} className="du-card du-card-sm min-w-0 rounded-[var(--radius-sheet)] border border-rule/60 bg-sheet p-3 shadow-none">
      <div className="mb-2 flex items-center gap-2">
        <span className="flex size-7 shrink-0 items-center justify-center rounded-[var(--radius-control)] bg-paper text-stamp" aria-hidden="true">
          <svg viewBox="0 0 24 24" className="size-4" fill="none" stroke="currentColor" strokeWidth="1.6" strokeLinecap="round" strokeLinejoin="round"><path d={ICON_PATH[metric]} /></svg>
        </span>
        <h2 id={id} className="min-w-0 flex-1 text-sm font-semibold text-ink">{title}</h2>
        <Link to={{ pathname: '/uredi', search, hash: metric === 'glucose' ? '' : `#${metric}-device` }} className="flex min-h-8 shrink-0 items-center text-xs font-medium text-stamp hover:underline">Уреди</Link>
      </div>
      {children}
    </section>
  )
}
