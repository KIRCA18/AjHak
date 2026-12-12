import { Suspense, lazy, useMemo, useState } from 'react'
import type { DrugCheckResult } from '../../api/types'
import { Spinner } from '../../components/shared/Spinner'
import { DrugPath } from './DrugPath'
import { STATUS_SURFACE, buildChains, headline } from './drugModel'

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

/**
 * Deterministic drug check result: plain headline, the path to your record, what to do.
 * The per-finding explanations (the answer below repeats them), leaflet quotes and the graph stay behind "Детали".
 */
export function DrugCheckCard({ result }: { result: DrugCheckResult }) {
  const [details, setDetails] = useState(false)
  const chains = useMemo(() => buildChains(result), [result])
  const hasDetails = result.findings.length > 0 || result.graph.nodes.length > 0

  return (
    <section aria-label="Проверка на лек" className={`rounded-[var(--radius-control)] border-l-4 p-4 font-sans ${STATUS_SURFACE[result.status]}`}>
      <div className="flex items-start gap-3">
        <StatusIcon status={result.status} />
        <div className="min-w-0">
          <h3 className="text-lg font-semibold leading-snug text-ink text-pretty">{headline(result)}</h3>
          {!result.product && <p className="mt-0.5 text-sm text-ink-soft">Проверете го името на пакувањето или прашајте го фармацевтот.</p>}
        </div>
      </div>

      {chains.length > 0 && <div className="mt-4"><DrugPath chains={chains} /></div>}

      {result.alternatives.length > 0 && (
        <p className="mt-3 text-sm text-ink">
          <span className="font-semibold">Можна алтернатива: {result.alternatives.map(a => a.brand).join(', ')}</span>, прашајте го фармацевтот.
        </p>
      )}

      {result.status !== 'ok' && <p className="mt-3 text-sm text-ink-soft">Прашајте го вашиот фармацевт или матичен лекар пред да го земете.</p>}

      {hasDetails && (
        <div className="mt-3">
          <button type="button" onClick={() => setDetails(s => !s)} aria-expanded={details}
            className="text-sm font-medium text-stamp underline-offset-4 hover:underline">
            {details ? 'Скриј ги деталите' : 'Детали'}
          </button>
          {details && (
            <div className="mt-3 space-y-3">
              {result.findings.map(f => (
                <div key={f.ruleId + f.patientFact.label} className="text-sm">
                  <p className="text-ink"><span className="font-semibold">{f.title}.</span> {f.explanation}</p>
                  {f.leafletQuote && (
                    <p className="mt-1 font-serif leading-relaxed text-ink-soft">Од упатството за употреба, {f.leafletSection}: „{f.leafletQuote}“</p>
                  )}
                </div>
              ))}
              {result.alternatives.filter(a => a.note).map(a => (
                <p key={a.productId} className="text-sm text-ink-soft"><span className="text-ink">{a.brand}:</span> {a.note}</p>
              ))}
              {result.graph.nodes.length > 0 && (
                <Suspense fallback={<div className="flex h-[300px] items-center justify-center text-sm text-ink-soft"><Spinner label="Се вчитува графот" /></div>}>
                  <DrugGraph graph={result.graph} />
                </Suspense>
              )}
            </div>
          )}
        </div>
      )}
    </section>
  )
}
