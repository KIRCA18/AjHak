import type { Lab } from '../../api/types'
import { decimalComma, fmtNum } from '../../components/shared/format'
import { InlineStamp, formatDate } from '../../components/shared/Stamp'
import { useDocViewer } from '../records/DocViewerContext'
import { FLAG_WORD, groupLabs } from '../records/labs'

/** Latest out-of-range lab values with the previous result for context. */
export function LabHighlights({ labs }: { labs: Lab[] }) {
  const { open } = useDocViewer()
  const flagged = groupLabs(labs).filter(s => s.latest.flag !== 'normal')
  if (!flagged.length) return null
  const date = flagged[0].latest.date
  return (
    <section aria-labelledby="mg-labs">
      <h3 id="mg-labs" className="mb-1 text-xs font-semibold text-ink-soft">
        Наоди надвор од граници, <span className="tabular">{formatDate(date)}</span>
      </h3>
      <ul className="divide-y divide-rule/70">
        {flagged.map(s => (
          <li key={s.code} className="flex items-baseline gap-2 py-1.5 text-sm">
            <span className="min-w-0 flex-1 truncate text-ink" title={s.name}>{s.name}</span>
            <span className="font-semibold tabular text-ink">{fmtNum(s.latest.value)}</span>
            <span className="w-14 shrink-0 text-xs text-ink-soft">{decimalComma(s.latest.unit)}</span>
            <span className="flex w-16 shrink-0 items-center gap-1 text-xs text-ink">
              <span aria-hidden="true" className={`size-1.5 rounded-full ${s.latest.flag === 'high' ? 'bg-caution' : 'bg-stamp'}`} />
              {FLAG_WORD[s.latest.flag]}
            </span>
            <InlineStamp docId={s.latest.sourceDocId} onOpen={open} />
          </li>
        ))}
      </ul>
    </section>
  )
}
