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

  return (
    <div className="mx-auto w-full max-w-3xl space-y-8 px-4 py-5 md:px-6">
      <section aria-labelledby="dc-h">
        <h1 id="dc-h" className="text-xl font-semibold text-ink">Провери лек</h1>
        <p className="mb-3 mt-1 text-sm text-ink-soft">Пред да земете нов лек, проверете дали се поклопува со вашите дијагнози, алергии и терапија.</p>
        <DrugSearch />
      </section>

      <TherapyToday />

      {therapy.length > 0 && (
        <section aria-labelledby="th-h">
          <h2 id="th-h" className="mb-3 text-xl font-semibold text-ink">Вашите лекови</h2>
          <ul className="divide-y divide-rule overflow-hidden rounded-[var(--radius-sheet)] border border-rule bg-sheet">
            {therapy.map(f => {
              const doc = docById(f.sourceDocId)
              return (
                <li key={f.id} className="px-4 py-3">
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
        </section>
      )}
    </div>
  )
}
