import { usePatientData } from './PatientDataContext'
import { DocumentList } from './DocumentList'
import { LabTable } from './LabTable'
import { ScanUpload } from './ScanUpload'

/** "Картон": documents, labs and scanning a new paper result. */
export function RecordsView() {
  const { profile } = usePatientData()
  return (
    <div className="space-y-8">
      <section aria-labelledby="rv-docs">
        <div className="mb-3 flex flex-wrap items-end justify-between gap-3">
          <div>
            <h2 id="rv-docs" className="text-xl font-semibold text-ink">Документи</h2>
            <p className="mt-0.5 text-sm text-ink-soft">Наоди, извештаи и отпусни листи од Мое Здравје, најновите прво.</p>
          </div>
          <ScanUpload />
        </div>
        <DocumentList />
      </section>
      <section aria-labelledby="rv-labs">
        <h2 id="rv-labs" className="mb-3 text-xl font-semibold text-ink">Лабораториски наоди</h2>
        <LabTable labs={profile?.labs ?? []} />
      </section>
    </div>
  )
}
