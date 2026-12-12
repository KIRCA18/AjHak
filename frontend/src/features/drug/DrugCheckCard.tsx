import { Suspense, lazy, useState } from 'react'
import type { DrugCheckResult } from '../../api/types'
import { Spinner } from '../../components/shared/Spinner'
import { DrugPath } from './DrugPath'
import { SourceLine } from './SourceLine'
import { STATUS_GUIDANCE, STATUS_SURFACE, headline } from './drugModel'

const DrugGraph = lazy(() => import('./DrugGraph'))

function StatusIcon({ status }: { status: DrugCheckResult['status'] }) {
  if (status === 'ok') return (
    <svg viewBox="0 0 24 24" className="size-6 shrink-0 text-ok" aria-hidden="true"><circle cx="12" cy="12" r="10" fill="currentColor" /><path d="M7.5 12.5l3 3 6-6.5" fill="none" stroke="var(--color-sheet)" strokeWidth="2.2" strokeLinecap="round" strokeLinejoin="round" /></svg>
  )
  if (status === 'unknown') return (
    <svg viewBox="0 0 24 24" className="size-6 shrink-0 text-ink-soft" aria-hidden="true"><circle cx="12" cy="12" r="10" fill="none" stroke="currentColor" strokeWidth="2" /><path d="M9.5 9.5a2.5 2.5 0 1 1 3.5 2.3c-.6.3-1 .8-1 1.5v.4" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" /><circle cx="12" cy="17" r="1.2" fill="currentColor" /></svg>
  )
  return (
    <svg viewBox="0 0 24 24" className="size-6 shrink-0 text-caution" aria-hidden="true"><path d="M12 2.8l10 17.4H2z" fill="currentColor" strokeLinejoin="round" /><path d="M12 9v5" stroke="var(--color-sheet)" strokeWidth="2.2" strokeLinecap="round" /><circle cx="12" cy="17" r="1.3" fill="var(--color-sheet)" /></svg>
  )
}

/**
 * Keep the verdict visible; supporting evidence and explanations open on demand.
 */
export function DrugCheckCard({ result }: { result: DrugCheckResult }) {
  const [graphOpen, setGraphOpen] = useState(false)
  const { status, product, findings, graph, alternatives } = result
  const ingredients = product?.ingredients.map(ingredient => ingredient.name).join(', ')
  const classes = graph.nodes.filter(node => node.kind === 'class').map(node => node.label).join(', ')
  const leaflets = findings.filter(finding => finding.leafletQuote)
  const sexNotes = result.sexNotes ?? []
  const hasDetails = Boolean(ingredients || findings.length || graph.nodes.length || alternatives.length || sexNotes.length)
  const { border, background } = STATUS_SURFACE[status]

  return (
    <section aria-label="Проверка на лек" className={`min-w-0 rounded-[var(--radius-sheet)] border bg-sheet font-sans ${border}`}>
      <header className={`flex items-start gap-3 rounded-t-[inherit] px-4 py-4 sm:gap-4 sm:px-5 sm:py-5 ${background} ${hasDetails ? '' : 'rounded-b-[inherit]'}`}>
        <span className="grid size-10 shrink-0 place-items-center rounded-[var(--radius-control)] bg-sheet/80">
          <StatusIcon status={status} />
        </span>
        <div className="min-w-0 pt-0.5">
          <h3 className="text-lg font-semibold leading-tight tracking-tight text-ink sm:text-xl">{headline(result)}</h3>
          <p className="mt-1.5 text-sm leading-relaxed text-ink">{STATUS_GUIDANCE[status]}</p>
        </div>
      </header>

      {hasDetails && (
        <details className="du-collapse du-collapse-arrow rounded-t-none rounded-b-[inherit]">
          <summary className="du-collapse-title min-h-12 py-3 pl-4 pr-10 text-sm font-semibold text-stamp hover:bg-stamp-wash/50 focus-visible:outline-offset-[-3px] sm:pl-5">
            {findings.length ? 'Причини и извори' : 'Детали за проверката'}
          </summary>
          <div className="du-collapse-content space-y-5 px-4 sm:px-5">
            {ingredients && (
              <p className="rounded-[var(--radius-control)] bg-paper px-3 py-2 text-sm text-ink-soft">
                <span className="font-medium text-ink">{ingredients}</span>{classes && <> · {classes}</>}
              </p>
            )}
            {findings.length > 0 && <DrugPath findings={findings} />}
            {alternatives.length > 0 && (
              <div className="rounded-[var(--radius-control)] bg-stamp-wash/50 px-3 py-3 sm:px-4">
                <h4 className="font-semibold text-ink">За разговор со лекар или фармацевт</h4>
                <ul className="mt-2 space-y-2 text-sm">
                  {alternatives.map(({ productId, brand, note }) => (
                    <li key={productId}>
                      <p className="font-medium text-ink">{brand}</p>
                      {note && <p className="mt-0.5 max-w-[68ch] text-ink-soft">{note}</p>}
                    </li>
                  ))}
                </ul>
              </div>
            )}
            {sexNotes.length > 0 && (
              <details>
                <summary className="min-h-11 cursor-pointer py-2.5 text-sm font-medium text-stamp">Разлики меѓу жените и мажите</summary>
                <ul className="space-y-3 rounded-[var(--radius-control)] bg-paper p-3 text-sm sm:p-4">
                  {sexNotes.map(note => (
                    <li key={note.text}>
                      <p className="max-w-[68ch] text-ink">{note.text}</p>
                      {note.source && <SourceLine source={note.source} />}
                    </li>
                  ))}
                </ul>
              </details>
            )}
            {leaflets.length > 0 && (
              <details>
                <summary className="min-h-11 cursor-pointer py-2.5 text-sm font-medium text-stamp">Упатство за употреба</summary>
                <ul className="space-y-4 rounded-[var(--radius-control)] bg-paper p-3 text-sm sm:p-4">
                  {leaflets.map(f => (
                    <li key={`${f.ruleId}:${f.patientFact.factId ?? f.patientFact.label}`}>
                      <h4 className="font-medium text-ink">{f.title}</h4>
                      {f.leafletSection && <p className="text-xs text-ink-soft">{f.leafletSection}</p>}
                      <p className="mt-1 max-w-[68ch] text-ink-soft">{f.leafletQuote}</p>
                    </li>
                  ))}
                </ul>
              </details>
            )}
            {graph.nodes.length > 0 && (
              <details onToggle={e => setGraphOpen(e.currentTarget.open)}>
                <summary className="min-h-11 cursor-pointer py-2.5 text-sm font-medium text-stamp">Граф на поврзаност</summary>
                {graphOpen && (
                  <Suspense fallback={<div className="flex h-[300px] items-center justify-center text-sm text-ink-soft"><Spinner label="Се вчитува графот" /></div>}>
                    <DrugGraph graph={graph} />
                  </Suspense>
                )}
              </details>
            )}
          </div>
        </details>
      )}
    </section>
  )
}
