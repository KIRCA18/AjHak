import { useState } from 'react'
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

/**
 * One pinned fact. Only the label shows; the detail and source stamp open on tap,
 * and open by themselves (with the stitch) when the current answer used the fact.
 */
export function FactItem({ fact, doc, used, stitchKey, onOpenDoc, dense = false }: {
  fact: Fact; doc?: DocumentSummary; used: boolean; stitchKey: string | null; onOpenDoc: (id: string) => void
  /** Side-panel rows: shorter and regular weight. */
  dense?: boolean
}) {
  const [open, setOpen] = useState(false)
  const expanded = open || used
  const panelId = `fact-${fact.id}`

  return (
    <li
      data-used={used || undefined}
      className={`relative rounded-[var(--radius-control)] transition-colors ${used ? 'bg-sheet shadow-[0_0_0_1px_var(--color-rule)]' : ''}`}
    >
      {used && <Stitch key={stitchKey ?? 'x'} />}
      <button type="button" onClick={() => setOpen(o => !o)} aria-expanded={expanded} aria-controls={panelId}
        className={`group flex w-full items-start gap-2 rounded-[var(--radius-control)] pl-5 pr-3 text-left hover:text-stamp ${dense ? 'py-1 hover:bg-paper' : 'py-2'}`}>
        <span className={`min-w-0 flex-1 text-sm leading-snug text-ink ${dense ? '' : 'font-medium'}`}>{fact.label}</span>
        <svg viewBox="0 0 12 12" aria-hidden="true"
          className={`mt-1 size-3 shrink-0 text-ink-soft transition-transform ${expanded ? 'rotate-180' : ''} ${dense && !expanded ? 'opacity-0 group-hover:opacity-100 group-focus-visible:opacity-100' : ''}`}>
          <path d="M2.5 4.5L6 8l3.5-3.5" fill="none" stroke="currentColor" strokeWidth="1.4" strokeLinecap="round" strokeLinejoin="round" />
        </svg>
      </button>
      {expanded && (
        <div id={panelId} className="pb-2.5 pl-5 pr-3">
          <p className="text-xs leading-relaxed text-ink-soft">{detailLine(fact)}</p>
          {fact.kind === 'surgery' && fact.excludes.length > 0 && (
            <p className="mt-1 text-xs text-ink">Исклучено: {fact.excludes.join(', ')}</p>
          )}
          <div className="mt-1.5 flex flex-wrap items-center gap-x-3 gap-y-1">
            {fact.sourceDocId && (
              <SourceStamp docId={fact.sourceDocId} typeLabel={shortType(doc?.typeLabel)} date={doc?.date} onOpen={onOpenDoc} />
            )}
            {used && <span key={stitchKey ?? 'n'} className="vz-stitch-note text-xs font-medium text-thread">користено во одговорот</span>}
          </div>
        </div>
      )}
    </li>
  )
}
