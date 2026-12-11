import { Link } from 'react-router-dom'
import { Skeleton } from '../../components/shared/Spinner'
import { usePatientData } from '../records/PatientDataContext'
import { SLOT_LABEL, mealNote, slotsFor, type Slot } from './schedule'

/** Today's therapy grouped by time of day (from the therapy facts). */
export function TherapyToday({ compact = false }: { compact?: boolean }) {
  const { profile, loading } = usePatientData()
  const therapy = (profile?.facts ?? []).filter(f => f.kind === 'therapy')
  const slots: Slot[] = ['morning', 'evening', 'daily']

  return (
    <section aria-labelledby="tt-h" className="rounded-[var(--radius-sheet)] border border-rule bg-sheet p-4">
      <div className="flex items-baseline justify-between">
        <h2 id="tt-h" className="text-sm font-semibold text-ink">Терапија денес</h2>
        {compact && <Link to="/terapija" className="text-xs font-medium text-stamp underline-offset-4 hover:underline">Провери лек</Link>}
      </div>
      {loading && !profile && <div className="mt-3 space-y-2"><Skeleton className="h-4 w-2/3" /><Skeleton className="h-4 w-3/4" /><Skeleton className="h-4 w-1/2" /></div>}
      {profile && !therapy.length && <p className="mt-2 text-sm text-ink-soft">Во картонот нема запишана терапија.</p>}
      <div className="mt-2 space-y-3">
        {slots.map(slot => {
          const items = therapy.filter(f => slotsFor(f).includes(slot))
          if (!items.length) return null
          return (
            <div key={slot}>
              <h3 className="text-xs text-ink-soft">{SLOT_LABEL[slot]}</h3>
              <ul className="mt-1 space-y-1">
                {items.map(f => (
                  <li key={f.id} className="flex items-baseline justify-between gap-3 text-sm">
                    <span className="min-w-0 text-ink">
                      {f.label}
                      {mealNote(f, slot) && <span className="text-xs text-ink-soft">, {mealNote(f, slot)}</span>}
                    </span>
                    <span className="shrink-0 font-medium tabular text-ink">{f.dose}</span>
                  </li>
                ))}
              </ul>
            </div>
          )
        })}
      </div>
    </section>
  )
}
