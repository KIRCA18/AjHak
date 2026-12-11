import { usePatientData } from '../records/PatientDataContext'

/** Phones: a compact "Користени факти" strip under an answer, since the rail lives in another tab. */
export function UsedFactsStrip({ factIds }: { factIds: string[] }) {
  const { profile } = usePatientData()
  const facts = (profile?.facts ?? []).filter(f => factIds.includes(f.id))
  if (!facts.length) return null
  return (
    <div className="mt-4 border-l-2 border-dashed border-thread pl-3">
      <p className="text-xs font-medium text-thread">Користени факти од вашиот картон</p>
      <ul className="mt-1 space-y-0.5 text-xs text-ink">
        {facts.map(f => <li key={f.id}>{f.label}</li>)}
      </ul>
    </div>
  )
}
