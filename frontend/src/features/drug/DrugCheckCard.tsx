import { Suspense, lazy, useMemo, useState } from 'react'
import type { DrugCheckResult } from '../../api/types'
import { Spinner } from '../../components/shared/Spinner'
import { DrugPath } from './DrugPath'
import { SEVERITY_WORD, STATUS_SURFACE, buildChains, headline } from './drugModel'

const DrugGraph = lazy(() => import('./DrugGraph'))

function StatusIcon({ status }: { status: DrugCheckResult['status'] }) {
  if (status === 'ok') return (
    <svg viewBox="0 0 24 24" className="size-6 shrink-0 text-ok" aria-hidden="true"><circle cx="12" cy="12" r="10" fill="currentColor" /><path d="M7.5 12.5l3 3 6-6.5" fill="none" stroke="white" strokeWidth="2.2" strokeLinecap="round" strokeLinejoin="round" /></svg>
  )
  if (status === 'unknown') return (
    <svg viewBox="0 0 24 24" className="size-6 shrink-0 text-ink-soft" aria-hidden="true"><circle cx="12" cy="12" r="10" fill="none" stroke="currentColor" strokeWidth="2" /><path d="M9.5 9.5a2.5 2.5 0 1 1 3.5 2.3c-.6.3-1 .8-1 1.5v.4" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" /><circle cx="12" cy="17" r="1.2" fill="currentColor" /></svg>
  )
  return (
    <svg viewBox="0 0 24 24" className="size-6 shrink-0 text-caution" aria-hidden="true"><path d="M12 2.8l10 17.4H2z" fill="currentColor" strokeLinejoin="round" /><path d="M12 9v5" stroke="white" strokeWidth="2.2" strokeLinecap="round" /><circle cx="12" cy="17" r="1.3" fill="white" /></svg>
  )
}

/** Deterministic drug check result: plain headline, the path to your record, leaflet quotes, alternatives. */
export function DrugCheckCard({ result }: { result: DrugCheckResult }) {
  const [showGraph, setShowGraph] = useState(false)
  const chains = useMemo(() => buildChains(result), [result])
  const p = result.product

  return (
    <section aria-label="Проверка на лек" className={`rounded-[var(--radius-control)] border-l-4 p-4 font-sans ${STATUS_SURFACE[result.status]}`}>
      <div className="flex items-start gap-3">
        <StatusIcon status={result.status} />
        <div className="min-w-0">
          <h3 className="text-lg font-semibold leading-snug text-ink text-pretty">{headline(result)}</h3>
          {p && (
            <p className="mt-0.5 text-sm text-ink-soft">
              {p.brand}, {p.form}. Активна супстанција: {p.ingredients.map(i => i.name).join(', ')}.
            </p>
          )}
          {!p && <p className="mt-0.5 text-sm text-ink-soft">Проверете го името на пакувањето или прашајте го фармацевтот.</p>}
        </div>
      </div>

      {chains.length > 0 && <div className="mt-4"><DrugPath chains={chains} /></div>}

      {result.findings.length > 0 && (
        <ul className="mt-4 space-y-3">
          {result.findings.map(f => (
            <li key={f.ruleId + f.patientFact.label} className="rounded-[var(--radius-control)] bg-sheet/80 p-3">
              <p className="flex flex-wrap items-baseline gap-x-2 text-sm font-semibold text-ink">
                {f.title}
                <span className="text-xs font-normal text-ink-soft">{SEVERITY_WORD[f.severity]}</span>
              </p>
              <p className="mt-1 text-sm text-ink">{f.explanation}</p>
              {f.leafletQuote && (
                <p className="mt-2 border-l-2 border-rule pl-3 font-serif text-sm leading-relaxed text-ink-soft">
                  Од упатството за употреба: {f.leafletSection}: „{f.leafletQuote}“
                </p>
              )}
            </li>
          ))}
        </ul>
      )}

      {result.alternatives.length > 0 && (
        <ul className="mt-4 space-y-1 text-sm text-ink">
          {result.alternatives.map(a => (
            <li key={a.productId}>
              <span className="font-semibold">Можна алтернатива: {a.brand}</span>, прашајте го фармацевтот.
              {a.note && <span className="text-ink-soft"> {a.note}</span>}
            </li>
          ))}
        </ul>
      )}

      {result.status !== 'ok' && <p className="mt-3 text-sm text-ink-soft">Прашајте го вашиот фармацевт или матичен лекар пред да го земете.</p>}

      {result.graph.nodes.length > 0 && (
        <div className="mt-3">
          <button type="button" onClick={() => setShowGraph(s => !s)} aria-expanded={showGraph}
            className="text-sm font-medium text-stamp underline-offset-4 hover:underline">
            {showGraph ? 'Скриј го графот' : 'Прикажи го графот'}
          </button>
          {showGraph && (
            <div className="mt-2">
              <Suspense fallback={<div className="flex h-[300px] items-center justify-center text-sm text-ink-soft"><Spinner label="Се вчитува графот" /></div>}>
                <DrugGraph graph={result.graph} />
              </Suspense>
            </div>
          )}
        </div>
      )}
    </section>
  )
}
