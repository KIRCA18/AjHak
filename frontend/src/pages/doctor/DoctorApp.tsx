import { useEffect, useState } from 'react'
import { api } from '../../api/client'
import type { PatientProfile } from '../../api/types'
import { DocumentSheet } from '../../components/shared/DocumentSheet'
import { formatDate } from '../../components/shared/Stamp'
import { useLive, useLiveConnected } from '../../lib/useLive'
import { AlertInbox } from './AlertInbox'
import { BriefPanel } from './BriefPanel'
import { DocumentsPanel } from './DocumentsPanel'
import { DoctorHeader } from './DoctorHeader'
import { FactsPanel } from './FactsPanel'
import { GlucosePanel } from './GlucosePanel'
import { JournalPanel } from './JournalPanel'
import { LabsTable } from './LabsTable'
import { unlockAudioOnGesture, useStoredFlag, useTitleFlash } from './lib/alertSignals'
import { useAlerts } from './lib/useAlerts'
import { useResource } from './lib/useResource'
import { Btn } from './ui'

const BASE_TITLE = 'Везилка Здравје · Лекар'

function PatientIdentity({ p }: { p: PatientProfile }) {
  const allergies = p.facts.filter(f => f.kind === 'allergy')
  const cgm = p.devices.find(d => d.kind === 'CGM')
  return (
    <div className="flex flex-wrap items-end gap-x-6 gap-y-2">
      <div>
        <h1 className="text-2xl leading-tight font-semibold">{p.fullName}</h1>
        <p className="text-sm text-ink-soft">
          <span className="tabular">{p.age}</span> год., {p.sex === 'M' ? 'машки' : 'женски'}, роден{p.sex === 'M' ? '' : 'а'}{' '}
          <span className="tabular">{formatDate(p.dateOfBirth)}</span>, {p.city}, <span className="tabular">{p.heightCm}</span> cm
          {cgm && <>, сензор за глукоза од <span className="tabular">{formatDate(cgm.since)}</span></>}
        </p>
      </div>
      {allergies.length > 0 && (
        <p className="rounded-[var(--radius-control)] bg-caution-wash px-3 py-1 text-sm">
          <span className="text-ink-soft">Алергија: </span>
          <span className="font-semibold">{allergies.map(a => a.label.replace(/^Алергија на /i, '')).join(', ')}</span>
        </p>
      )}
    </div>
  )
}

/** Larger root font for a projector / second screen. Restored when leaving the doctor view. */
function useProjectorMode(on: boolean) {
  useEffect(() => {
    const el = document.documentElement
    const before = el.style.fontSize
    el.style.fontSize = on ? '125%' : ''
    return () => { el.style.fontSize = before }
  }, [on])
}

export default function DoctorApp() {
  const patient = useResource(api.patient)
  const connected = useLiveConnected()
  const [sound, setSound] = useStoredFlag('doctor.sound', true)
  const [projector, setProjector] = useStoredFlag('doctor.projector', false)
  const [docId, setDocId] = useState<string | null>(null)
  const alerts = useAlerts(sound)

  useLive('reset', patient.reload)
  useEffect(unlockAudioOnGesture, [])
  useProjectorMode(projector)
  useTitleFlash(alerts.pinned.length, BASE_TITLE)

  const p = patient.data
  const name = p?.fullName ?? 'Горан Петровски'

  return (
    <div className="flex min-h-dvh min-w-0 flex-col bg-paper text-ink min-[1100px]:h-dvh">
      <a href="#doctor-main" className="sr-only focus:not-sr-only focus:absolute focus:top-2 focus:left-2 focus:z-50 focus:bg-sheet focus:px-3 focus:py-2">
        Прескокни до картонот
      </a>
      <DoctorHeader
        doctorName={p?.primaryDoctor.name ?? ''}
        practice={p?.primaryDoctor.practice ?? ''}
        connected={connected}
        sound={sound}
        onSound={setSound}
        projector={projector}
        onProjector={setProjector}
      />

      <div className="flex min-w-0 flex-1 flex-col min-[1100px]:grid min-[1100px]:min-h-0 min-[1100px]:grid-cols-[minmax(18rem,22rem)_minmax(0,1fr)]">
        <aside className="flex flex-col border-b border-rule bg-paper max-[1099px]:max-h-[60vh] min-[1100px]:min-h-0 min-[1100px]:border-r min-[1100px]:border-b-0">
          <AlertInbox state={alerts} patientName={name} onOpenDoc={setDocId} />
        </aside>

        <main id="doctor-main" className="relative min-w-0 px-5 py-5 lg:px-7 min-[1100px]:overflow-y-auto">
          {patient.error && !p && (
            <div role="alert" className="mb-5 flex flex-wrap items-center gap-3 rounded-[var(--radius-sheet)] border border-rule bg-sheet px-5 py-4">
              <p className="text-alarm">{patient.error}</p>
              <Btn onClick={patient.reload}>Обиди се повторно</Btn>
            </div>
          )}
          {patient.loading && !p && <p className="text-ink-soft">Се вчитува картонот на пациентот…</p>}

          {p && (
            <div className="grid min-w-0 grid-cols-1 gap-5">
              <PatientIdentity p={p} />
              <div className="grid min-w-0 grid-cols-1 items-start gap-5 min-[1440px]:grid-cols-[minmax(0,1fr)_minmax(0,22rem)]">
                <div className="grid min-w-0 gap-5">
                  <GlucosePanel />
                  <BriefPanel onOpenDoc={setDocId} />
                  <LabsTable labs={p.labs} onOpenDoc={setDocId} />
                </div>
                <div className="grid min-w-0 gap-5">
                  <FactsPanel patient={p} onOpenDoc={setDocId} />
                  <JournalPanel />
                  <DocumentsPanel onOpenDoc={setDocId} />
                </div>
              </div>
            </div>
          )}
        </main>
      </div>

      <DocumentSheet docId={docId} onClose={() => setDocId(null)} />
    </div>
  )
}
