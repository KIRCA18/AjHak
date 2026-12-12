import type { DrugFinding } from '../../api/types'
import { docLabel, formatDate } from '../../components/shared/Stamp'
import { useDocViewer } from '../records/DocViewerContext'
import { usePatientData } from '../records/PatientDataContext'
import { SourceLine } from './SourceLine'
import { cleanFactLabel } from './drugModel'

export function DrugPath({ findings }: { findings: DrugFinding[] }) {
  const { docById } = usePatientData()
  const { open } = useDocViewer()

  return (
    <ul className="space-y-5" aria-label="Наоди од проверката на лекот">
      {findings.map(({ ruleId, title, explanation, patientFact, source: evidence }) => {
        const { label, sourceDocId } = patientFact
        const doc = docById(sourceDocId)
        const source = doc ? `${doc.typeLabel}, ${formatDate(doc.date)}` : null

        return (
          <li key={`${ruleId}:${patientFact.factId ?? label}`} className="border-l-2 border-dashed border-stamp/35 pl-3 sm:pl-4">
            <div className="flex items-start justify-between gap-3">
              <div className="min-w-0">
                <h4 className="font-semibold leading-snug text-ink">{title}</h4>
                {label && <p className="mt-1 text-sm leading-snug text-ink-soft">{cleanFactLabel(label)}</p>}
              </div>
              {sourceDocId && (
                <button type="button" onClick={() => open(sourceDocId)}
                  title={source ?? `Документ ${docLabel(sourceDocId)}`}
                  aria-label={`Отворете го изворот ${docLabel(sourceDocId)}${source ? `, ${source}` : ''}`}
                  className="du-btn du-btn-ghost h-11 min-h-11 min-w-11 shrink-0 rounded-[var(--radius-stamp)] border border-stamp/30 bg-stamp-wash/50 px-2 text-xs font-medium tabular text-stamp shadow-none hover:border-stamp hover:bg-stamp-wash">
                  {docLabel(sourceDocId)}
                </button>
              )}
            </div>
            <p className="mt-2 max-w-[68ch] text-sm leading-relaxed text-ink">{explanation}</p>
            {evidence && <SourceLine source={evidence} />}
          </li>
        )
      })}
    </ul>
  )
}
