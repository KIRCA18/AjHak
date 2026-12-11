import { SourceStamp } from '../../components/shared/Stamp'
import { usePatientData } from '../records/PatientDataContext'
import { cleanFactLabel, type Chain } from './drugModel'

function Node({ children, tone = 'plain' }: { children: string; tone?: 'plain' | 'strong' | 'fact' }) {
  const cls = tone === 'strong' ? 'border-ink/60 font-semibold text-ink'
    : tone === 'fact' ? 'border-stamp/60 bg-stamp-wash text-ink font-medium'
    : 'border-rule text-ink'
  return <span className={`inline-flex min-h-8 items-center rounded-[var(--radius-control)] border bg-sheet px-2.5 py-1 text-sm leading-tight ${cls}`}>{children}</span>
}

const Arrow = () => (
  <svg viewBox="0 0 28 12" className="h-3 w-6 shrink-0 text-ink-soft" aria-hidden="true">
    <path d="M1 6h22" stroke="currentColor" strokeWidth="1.5" />
    <path d="M19 2l5 4-5 4" fill="none" stroke="currentColor" strokeWidth="1.5" strokeLinecap="round" strokeLinejoin="round" />
  </svg>
)
const Conflict = () => (
  <svg viewBox="0 0 40 16" className="h-4 w-9 shrink-0 text-caution" aria-hidden="true">
    <path d="M1 8h38" stroke="currentColor" strokeWidth="1.8" strokeDasharray="3 3" />
    <circle cx="20" cy="8" r="7" fill="var(--color-sheet)" stroke="currentColor" strokeWidth="1.8" />
    <path d="M17 5l6 6M23 5l-6 6" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" />
  </svg>
)

/** Compact left-to-right path: product → ingredient → class, drawn once, then ✕ each patient fact it conflicts with. */
export function DrugPath({ chains }: { chains: Chain[] }) {
  const { docById } = usePatientData()
  if (!chains.length) return null
  const groups = new Map<string, Chain[]>()
  for (const c of chains) {
    const k = `${c.product}|${c.ingredient}|${c.cls}`
    groups.set(k, [...(groups.get(k) ?? []), c])
  }
  return (
    <ul className="space-y-3" aria-label="Зошто: патека од лекот до вашиот картон">
      {[...groups.entries()].map(([k, list]) => {
        const head = list[0]
        const spoken = [head.product, head.ingredient, head.cls].filter(Boolean).join(', содржи ')
        return (
          <li key={k} aria-label={`${spoken}; во судир со: ${list.map(c => cleanFactLabel(c.fact.label)).join('; ')}`}>
            <div className="flex flex-wrap items-center gap-x-1.5 gap-y-1.5" aria-hidden="true">
              {head.product && <Node tone="strong">{head.product}</Node>}
              {head.ingredient && <><Arrow /><Node>{head.ingredient}</Node></>}
              {head.cls && <><Arrow /><Node>{head.cls}</Node></>}
            </div>
            <ul className="mt-1.5 ml-3 space-y-1.5">
              {list.map(c => {
                const doc = docById(c.fact.sourceDocId)
                return (
                  <li key={c.key} className="flex flex-wrap items-center gap-1.5">
                    <Conflict />
                    <Node tone="fact">{cleanFactLabel(c.fact.label)}</Node>
                    {c.fact.sourceDocId && <SourceStamp docId={c.fact.sourceDocId} typeLabel={doc?.typeLabel} date={doc?.date} />}
                  </li>
                )
              })}
            </ul>
          </li>
        )
      })}
    </ul>
  )
}
