import { useEffect, useRef } from 'react'
import { Link } from 'react-router-dom'
import type { Fact, FactKind } from '../../api/types'
import { Button } from '../../components/shared/Button'
import { Skeleton } from '../../components/shared/Spinner'
import { useChat } from '../chat/ChatContext'
import { useDocViewer } from '../records/DocViewerContext'
import { usePatientData } from '../records/PatientDataContext'
import { FactItem } from './FactItem'
import { LabHighlights } from './LabHighlights'

const GROUPS: { kind: FactKind; title: string }[] = [
  { kind: 'diagnosis', title: 'Дијагнози' },
  { kind: 'surgery', title: 'Претходни операции' },
  { kind: 'allergy', title: 'Алергии' },
  { kind: 'therapy', title: 'Терапија' },
  { kind: 'limit', title: 'Ограничувања' },
]

const prefersReducedMotion = () => window.matchMedia?.('(prefers-reduced-motion: reduce)').matches

/** "Што знам за вас": the pinned clinical memory every answer is checked against. */
export function MemoryRail({ showLabs = true }: { showLabs?: boolean }) {
  const { profile, loading, error, reload, docById } = usePatientData()
  const { activeFactIds, activeKey } = useChat()
  const { open } = useDocViewer()
  const root = useRef<HTMLDivElement>(null)

  // Bring the first stitched fact into view when a new answer lands.
  useEffect(() => {
    if (!activeKey || !activeFactIds.length) return
    const el = root.current?.querySelector('[data-used]')
    el?.scrollIntoView({ block: 'nearest', behavior: prefersReducedMotion() ? 'auto' : 'smooth' })
  }, [activeKey, activeFactIds])

  return (
    <div ref={root} className="space-y-6">
      <header>
        <h2 className="text-lg font-semibold text-ink">Што знам за вас</h2>
        <p className="mt-0.5 text-xs text-ink-soft">Од вашиот картон. Секој одговор се проверува според овие податоци.</p>
      </header>

      {loading && !profile && (
        <div className="space-y-5" aria-label="Се вчитува картонот">
          {[0, 1, 2].map(i => (
            <div key={i} className="space-y-2"><Skeleton className="h-3 w-24" /><Skeleton className="h-4 w-4/5" /><Skeleton className="h-3 w-full" /><Skeleton className="h-5 w-32" /></div>
          ))}
        </div>
      )}
      {error && !profile && (
        <div className="space-y-3 text-sm text-ink">
          <p>{error}</p>
          <Button size="sm" onClick={reload}>Обидете се повторно</Button>
        </div>
      )}

      {profile && GROUPS.map(g => {
        const facts: Fact[] = profile.facts.filter(f => f.kind === g.kind)
        if (!facts.length) return null
        return (
          <section key={g.kind} aria-labelledby={`mg-${g.kind}`}>
            <h3 id={`mg-${g.kind}`} className="mb-1 text-xs font-semibold text-ink-soft">{g.title}</h3>
            <ul className="-mx-2 space-y-0.5">
              {facts.map(f => (
                <FactItem key={f.id} fact={f} doc={docById(f.sourceDocId)} used={activeFactIds.includes(f.id)}
                  stitchKey={activeKey} onOpenDoc={open} />
              ))}
            </ul>
          </section>
        )
      })}

      {profile && showLabs && <LabHighlights labs={profile.labs} />}
      {profile && showLabs && (
        <Link to="/karton" className="inline-block text-sm font-medium text-stamp underline-offset-4 hover:underline">Сите документи и наоди</Link>
      )}
    </div>
  )
}
