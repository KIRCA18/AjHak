import { useEffect, useState } from 'react'
import { Route, Routes, useParams, useSearchParams } from 'react-router-dom'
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
import { LabsTable } from './LabsTable'
import { unlockAudioOnGesture, useStoredFlag, useTitleFlash } from './lib/alertSignals'
import { useAlerts } from './lib/useAlerts'
import type { AlertsState } from './lib/useAlerts'
import { useResource } from './lib/useResource'
import { BackToList, PanelPatientView } from './PanelPatientView'
import { PatientList } from './PatientList'
import { WeeklyActivityPanel } from './WeeklyActivityPanel'
import { Btn, Tabs } from './ui'

const BASE_TITLE = 'Везилка Здравје · Лекар'

function PatientIdentity({ p }: { p: PatientProfile }) {
  const allergies = p.facts.filter(f => f.kind === 'allergy')
  return (
    <div className="flex flex-wrap items-end gap-x-6 gap-y-2">
      <div>
        <h1 className="text-2xl leading-tight font-semibold">{p.fullName}</h1>
        <p className="text-sm text-ink-soft" title={`Роден${p.sex === 'M' ? '' : 'а'} ${formatDate(p.dateOfBirth)}, ${p.heightCm} cm`}>
          <span className="tabular">{p.age}</span> год., {p.city}
        </p>
      </div>
      {allergies.length > 0 && (
        <p className="rounded-[var(--radius-control)] bg-caution-wash px-3 py-1 text-sm">
          <span className="font-semibold">Алергија на {allergies.map(a => a.label.replace(/^Алергија на /i, '')).join(', ')}</span>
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

type Section = 'week' | 'record' | 'brief'
const sections: { id: Section; label: string }[] = [
  { id: 'week', label: 'Неделен преглед' },
  { id: 'record', label: 'Картон и наоди' },
  { id: 'brief', label: 'Извештај за посета' },
]

/**
 * The live patient: alerts inbox beside three sections, kept in ?del= – the week (activity + CGM),
 * the record (facts, labs, documents) and the visit brief.
 */
function LivePatientView({ p, alerts, onOpenDoc }: { p: PatientProfile; alerts: AlertsState; onOpenDoc: (id: string) => void }) {
  const [params, setParams] = useSearchParams()
  const raw = params.get('del')
  const section: Section = raw === 'record' || raw === 'brief' ? raw : 'week'
  const setSection = (v: Section) => setParams(prev => {
    const next = new URLSearchParams(prev)
    if (v === 'week') next.delete('del'); else next.set('del', v)
    return next
  }, { replace: true })
  return (
    <div className="flex min-w-0 flex-1 flex-col min-[1100px]:grid min-[1100px]:min-h-0 min-[1100px]:grid-cols-[minmax(18rem,22rem)_minmax(0,1fr)]">
      <aside className="flex flex-col bg-paper max-[1099px]:max-h-[60vh] min-[1100px]:min-h-0">
        <AlertInbox state={alerts} patientName={p.fullName} onOpenDoc={onOpenDoc} />
      </aside>

      <main id="doctor-main" className="relative min-w-0 px-5 py-5 lg:px-7 min-[1100px]:overflow-y-auto">
        <div className="grid min-w-0 grid-cols-1 gap-5">
          <div><BackToList /><PatientIdentity p={p} /></div>
          <Tabs label="Делови од картонот" value={section} onChange={setSection} items={sections} />
          {section === 'week' && (
            <div className="grid min-w-0 gap-5">
              <WeeklyActivityPanel key={p.id} patientId={p.id} live />
              <GlucosePanel />
            </div>
          )}
          {section === 'record' && (
            <div className="grid min-w-0 grid-cols-1 items-start gap-5 min-[1440px]:grid-cols-[minmax(0,22rem)_minmax(0,1fr)]">
              <FactsPanel patient={p} onOpenDoc={onOpenDoc} />
              <div className="grid min-w-0 gap-5">
                <LabsTable labs={p.labs} onOpenDoc={onOpenDoc} />
                <DocumentsPanel onOpenDoc={onOpenDoc} />
              </div>
            </div>
          )}
          {section === 'brief' && <BriefPanel onOpenDoc={onOpenDoc} />}
        </div>
      </main>
    </div>
  )
}

/** /doctor/pacient/:id → the live patient's full view, or a synthetic patient from the list. */
function PatientRoute({ live, liveError, onRetry, alerts, onOpenDoc }: {
  live: PatientProfile | null; liveError: string | null; onRetry: () => void; alerts: AlertsState; onOpenDoc: (id: string) => void
}) {
  const { id = '' } = useParams()
  const panel = useResource(api.doctorPatients)
  if (live && live.id === id) return <LivePatientView p={live} alerts={alerts} onOpenDoc={onOpenDoc} />
  const other = panel.data?.find(x => x.id === id)
  if (other && !other.live) return <PanelPatientView p={other} />
  const error = panel.error ?? (panel.data && !live && liveError) ?? null
  return (
    <main id="doctor-main" className="mx-auto w-full max-w-5xl flex-1 px-5 py-5 lg:px-7">
      <BackToList />
      {error && (
        <div role="alert" className="mt-3 flex flex-wrap items-center gap-3 rounded-[var(--radius-sheet)] border border-rule bg-sheet px-5 py-4">
          <p className="text-alarm">{error}</p>
          <Btn onClick={() => { panel.reload(); onRetry() }}>Обиди се повторно</Btn>
        </div>
      )}
      {!error && (panel.loading || (!live && !liveError))
        ? <p className="mt-3 text-ink-soft">Се вчитува картонот на пациентот…</p>
        : !error && <p className="mt-3 text-ink-soft">Пациентот не е најден.</p>}
    </main>
  )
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

  return (
    <div className="flex min-h-dvh min-w-0 flex-col bg-paper text-ink min-[1100px]:h-dvh">
      <a href="#doctor-main" className="sr-only focus:not-sr-only focus:absolute focus:top-2 focus:left-2 focus:z-50 focus:bg-sheet focus:px-3 focus:py-2">
        Прескокни до содржината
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

      <div className="flex min-h-0 min-w-0 flex-1 flex-col min-[1100px]:overflow-y-auto">
        <Routes>
          <Route index element={<PatientList pinnedAlerts={alerts.pinned.length} />} />
          <Route path="pacient/:id" element={
            <PatientRoute live={p} liveError={patient.error} onRetry={patient.reload} alerts={alerts} onOpenDoc={setDocId} />
          } />
          <Route path="*" element={<PatientList pinnedAlerts={alerts.pinned.length} />} />
        </Routes>
      </div>

      <DocumentSheet docId={docId} onClose={() => setDocId(null)} />
    </div>
  )
}
