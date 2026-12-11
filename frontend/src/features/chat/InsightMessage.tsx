import type { Insight } from '../../api/types'
import { AnswerMarkdown } from '../../components/shared/AnswerMarkdown'
import { fmt1, fmtTime } from '../../components/shared/format'
import { useLayout } from '../../components/shared/useMediaQuery'
import { STATUS_DOT, statusOf } from '../glucose/glucoseFormat'
import { TrendArrow } from '../glucose/TrendArrow'
import { UsedFactsStrip } from '../memory/UsedFactsStrip'
import { useDocViewer } from '../records/DocViewerContext'
import { ReadAloud } from './ReadAloud'

/** A proactive note from live telemetry, shaped like an answer. */
export function InsightMessage({ insight }: { insight: Insight }) {
  const { open } = useDocViewer()
  const layout = useLayout()
  const st = statusOf(insight.reading.mmol)
  return (
    <article aria-label="Забелешка од Везилка" className="rounded-[var(--radius-sheet)] border border-rule bg-sheet px-4 py-4 sm:px-6 sm:py-5">
      <div className="mb-2 flex flex-wrap items-center gap-x-3 gap-y-1 font-sans text-sm">
        <span className="font-semibold text-ink">Везилка забележа…</span>
        <span className="inline-flex items-center gap-1.5 rounded-[var(--radius-stamp)] bg-paper px-2 py-0.5 text-ink">
          <span className={`size-2 rounded-full ${STATUS_DOT[st]}`} aria-hidden="true" />
          <span className="font-semibold tabular">{fmt1(insight.reading.mmol)}</span> mmol/L
          <TrendArrow trend={insight.reading.trend} className="size-4" />
        </span>
        <span className="text-xs text-ink-soft tabular">{fmtTime(insight.createdAt)}</span>
      </div>
      <AnswerMarkdown text={insight.text} onOpenDoc={open} className="text-ink" />
      {layout === 'mobile' && <UsedFactsStrip factIds={insight.usedFactIds ?? []} />}
      <div className="mt-2 font-sans"><ReadAloud text={insight.text} /></div>
    </article>
  )
}
