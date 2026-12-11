import type { Fact, FactKind, PatientProfile } from '../../api/types'
import { SourceStamp } from '../../components/shared/Stamp'
import { Panel } from './ui'

const groups: { kind: FactKind; title: string }[] = [
  { kind: 'diagnosis', title: 'Дијагнози' },
  { kind: 'allergy', title: 'Алергии' },
  { kind: 'therapy', title: 'Терапија' },
  { kind: 'surgery', title: 'Операции' },
  { kind: 'limit', title: 'Ограничувања' },
  { kind: 'device', title: 'Уреди' },
]
const year = (iso?: string | null) => (iso ? iso.slice(0, 4) : null)

function FactRow({ f, onOpenDoc }: { f: Fact; onOpenDoc: (id: string) => void }) {
  const secondary =
    f.kind === 'therapy' ? [f.dose, f.schedule].filter(Boolean).join(', ') || f.detail
    : f.kind === 'diagnosis' ? (year(f.since) ? `од ${year(f.since)}` : '')
    : f.kind === 'surgery' ? (f.excludes.length ? `Исклучено: ${f.excludes.join(', ')}` : f.detail)
    : f.detail
  return (
    <li className={`grid grid-cols-[3.5rem_1fr_auto] items-start gap-x-2 py-1.5 ${f.kind === 'allergy' ? '-mx-2 rounded-[var(--radius-stamp)] bg-caution-wash px-2' : ''}`}>
      <span className="tabular pt-0.5 text-xs font-semibold text-ink-soft">{f.code ?? ''}</span>
      <span className="min-w-0">
        <span className={`block leading-snug ${f.kind === 'allergy' ? 'font-semibold' : 'font-medium'}`}>{f.label}</span>
        {secondary && <span className="block text-xs leading-snug text-ink-soft">{secondary}</span>}
      </span>
      {f.sourceDocId && <SourceStamp docId={f.sourceDocId} onOpen={onOpenDoc} />}
    </li>
  )
}

export function FactsPanel({ patient, onOpenDoc }: { patient: PatientProfile; onOpenDoc: (id: string) => void }) {
  return (
    <Panel title="Картон" id="facts-title" meta="Клиничка меморија на асистентот">
      <div className="px-5 pb-4">
        {groups.map(g => {
          const items = patient.facts.filter(f => f.kind === g.kind)
          if (!items.length) return null
          return (
            <div key={g.kind} className="border-t border-rule/70 pt-2 first:border-t-0 first:pt-0">
              <h3 className="pt-1 text-xs font-medium text-ink-soft">{g.title}</h3>
              <ul className="divide-y divide-rule/50">{items.map(f => <FactRow key={f.id} f={f} onOpenDoc={onOpenDoc} />)}</ul>
            </div>
          )
        })}
      </div>
    </Panel>
  )
}
