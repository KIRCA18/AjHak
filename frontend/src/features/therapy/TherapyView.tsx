import { useState } from 'react'
import { Link } from 'react-router-dom'
import { SourceStamp } from '../../components/shared/Stamp'
import { fmtLongDate } from '../../components/shared/format'
import { DrugSearch } from '../drug/DrugSearch'
import { useDocViewer } from '../records/DocViewerContext'
import { usePatientData } from '../records/PatientDataContext'
import { TherapyToday } from './TherapyToday'

/** "Терапија": today's schedule, each medicine in detail, and the drug check search. */
export function TherapyView() {
  const { profile, docById } = usePatientData()
  const { open } = useDocViewer()
  const therapy = (profile?.facts ?? []).filter(f => f.kind === 'therapy')
  const [showAll, setShowAll] = useState(false)

  return (
    <div className="mx-auto w-full max-w-3xl space-y-8 px-4 py-5 md:px-6">
      <section aria-labelledby="dc-h">
        <h1 id="dc-h" className="mb-3 text-xl font-semibold text-ink">Провери лек</h1>
        <DrugSearch />
        <Link to="/lekovi" className="mt-3 inline-block text-sm font-medium text-stamp underline-offset-4 hover:underline">Сите лекови во регистарот</Link>
      </section>

      <TherapyToday />

      {therapy.length > 0 && (
        <section aria-label="Вашите лекови">
          <button type="button" onClick={() => setShowAll(v => !v)} aria-expanded={showAll}
            className="text-sm font-medium text-stamp underline-offset-4 hover:underline">
            {showAll ? 'Скриј ги деталите за лековите' : 'Детали за секој лек'}
          </button>
          {showAll && (
            <ul className="mt-3 space-y-4 rounded-[var(--radius-sheet)] border border-rule bg-sheet px-4 py-4">
              {therapy.map(f => {
                const doc = docById(f.sourceDocId)
                return (
                  <li key={f.id}>
                    <p className="flex flex-wrap items-baseline gap-x-2"><span className="text-base font-semibold text-ink">{f.label}</span><span className="tabular text-ink">{f.dose}</span></p>
                    <p className="text-sm text-ink">{f.schedule}</p>
                    <p className="mt-0.5 text-sm text-ink-soft">{f.detail}</p>
                    <div className="mt-1.5 flex flex-wrap items-center gap-3 text-xs text-ink-soft">
                      {f.since && <span>Од {fmtLongDate(f.since)}</span>}
                      {f.sourceDocId && <SourceStamp docId={f.sourceDocId} typeLabel={doc?.typeLabel} date={doc?.date} onOpen={open} />}
                    </div>
                  </li>
                )
              })}
            </ul>
          )}
        </section>
      )}
    </div>
  )
}
