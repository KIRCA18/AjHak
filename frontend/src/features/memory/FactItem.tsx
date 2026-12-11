import type { DocumentSummary, Fact } from '../../api/types'
import { SourceStamp } from '../../components/shared/Stamp'
import { Stitch } from './Stitch'

/** Short stamp labels so a stamp fits one line in the narrow rail. */
const SHORT: Record<string, string> = {
  'Специјалистички извештај': 'Специјалист', 'Извештај од матичен лекар': 'Матичен лекар', 'Лабораториски наод': 'Лаб. наод',
  'Ехокардиографски наод': 'Ехо наод', 'Отпусна листа': 'Отпусна листа',
}
const shortType = (t?: string) => (t ? SHORT[t] ?? t : undefined)

function detailLine(f: Fact): string {
  if (f.kind === 'therapy') return [f.dose, f.schedule].filter(Boolean).join(', ') || f.detail
  return f.detail
}

/** One pinned fact: label, plain detail, the source stamp; stitched when used by the current answer. */
export function FactItem({ fact, doc, used, stitchKey, onOpenDoc }: {
  fact: Fact; doc?: DocumentSummary; used: boolean; stitchKey: string | null; onOpenDoc: (id: string) => void
}) {
  return (
    <li
      data-used={used || undefined}
      className={`relative rounded-[var(--radius-control)] py-2.5 pl-5 pr-3 transition-colors ${used ? 'bg-sheet shadow-[0_0_0_1px_var(--color-rule)]' : ''}`}
    >
      {used && <Stitch key={stitchKey ?? 'x'} />}
      <p className="text-sm font-medium leading-snug text-ink">{fact.label}</p>
      <p className="mt-0.5 text-xs leading-relaxed text-ink-soft">{detailLine(fact)}</p>
      {fact.kind === 'surgery' && fact.excludes.length > 0 && (
        <p className="mt-1 text-xs text-ink">Исклучено: {fact.excludes.join(', ')}</p>
      )}
      <div className="mt-1.5 flex flex-wrap items-center gap-x-3 gap-y-1">
        {fact.sourceDocId && (
          <SourceStamp docId={fact.sourceDocId} typeLabel={shortType(doc?.typeLabel)} date={doc?.date} onOpen={onOpenDoc} />
        )}
        {used && <span key={stitchKey ?? 'n'} className="vz-stitch-note text-xs font-medium text-thread">користено во одговорот</span>}
      </div>
    </li>
  )
}
