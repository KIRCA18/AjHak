import { useEffect, useState, type ReactNode } from 'react'
import { Outlet, Route, Routes, useLocation, useNavigate } from 'react-router-dom'
import { useLayout } from '../../components/shared/useMediaQuery'
import { ChatProvider } from '../../features/chat/ChatContext'
import { ChatView } from '../../features/chat/ChatView'
import { ASK_EVENT } from '../../features/chat/speech'
import { EmergencyProvider } from '../../features/emergency/EmergencyContext'
import { GlucoseProvider } from '../../features/glucose/GlucoseContext'
import { GlucosePanel, GlucoseStrip } from '../../features/glucose/GlucosePanel'
import { JournalProvider } from '../../features/journal/JournalContext'
import { JournalView } from '../../features/journal/JournalView'
import { QuickJournal } from '../../features/journal/QuickJournal'
import { MemoryRail } from '../../features/memory/MemoryRail'
import { DocViewer } from '../../features/records/DocViewer'
import { DocViewerProvider } from '../../features/records/DocViewerContext'
import { PatientDataProvider } from '../../features/records/PatientDataContext'
import { RecordsView } from '../../features/records/RecordsView'
import { TherapyToday } from '../../features/therapy/TherapyToday'
import { TherapyView } from '../../features/therapy/TherapyView'
import { DevicesView } from './DevicesView'
import { Header } from './Header'
import { TabBar } from './nav'

const MOCK = import.meta.env.VITE_MOCK === '1'

/** Dev-only: with VITE_MOCK=1 the API and live stream are faked in the browser (see devMock.ts). */
function MockGate({ children }: { children: ReactNode }) {
  const [ready, setReady] = useState(!MOCK)
  useEffect(() => {
    if (MOCK) import('./devMock').then(m => { m.installDevMock(); setReady(true) })
  }, [])
  return ready ? <>{children}</> : null
}

function Scroll({ children }: { children: ReactNode }) {
  return <div className="vz-scroll relative h-full min-h-0 overflow-y-auto">{children}</div>
}

function ChatRoute() {
  const layout = useLayout()
  return (
    <div className="flex h-full min-h-0 flex-col">
      {layout === 'mobile' && <GlucoseStrip />}
      <div className="min-h-0 flex-1"><ChatView /></div>
    </div>
  )
}

function KartonRoute() {
  const layout = useLayout()
  return (
    <Scroll>
      <div className="mx-auto w-full max-w-3xl space-y-10 px-4 py-5 md:px-6">
        {layout === 'mobile' && <MemoryRail showLabs={false} />}
        <RecordsView />
      </div>
    </Scroll>
  )
}

/** Demo simulator prompts land in the chat: switch to it if another section is open. */
function useAskNavigation() {
  const nav = useNavigate()
  const loc = useLocation()
  useEffect(() => {
    const onAsk = () => { if (loc.pathname !== '/') nav({ pathname: '/', search: loc.search }) }
    window.addEventListener(ASK_EVENT, onAsk)
    return () => window.removeEventListener(ASK_EVENT, onAsk)
  }, [nav, loc.pathname, loc.search])
}

function Shell() {
  const layout = useLayout()
  useAskNavigation()
  return (
    <div className="flex h-dvh min-w-0 flex-col bg-paper text-ink">
      <Header layout={layout} />
      {layout === 'mobile' && (
        <main className="relative min-h-0 flex-1 overflow-hidden"><Outlet /></main>
      )}
      {layout === 'tablet' && (
        <div className="grid min-h-0 flex-1 grid-cols-[minmax(240px,280px)_minmax(0,1fr)]">
          <aside aria-label="Вашиот картон и глукоза" className="vz-scroll relative min-h-0 space-y-6 overflow-y-auto border-r border-rule px-4 py-5">
            <GlucosePanel chartHeight={120} />
            <MemoryRail />
          </aside>
          <main className="relative min-h-0 min-w-0 overflow-hidden"><Outlet /></main>
        </div>
      )}
      {layout === 'desktop' && (
        <div className="grid min-h-0 flex-1 grid-cols-[minmax(240px,280px)_minmax(0,1fr)_minmax(280px,320px)] xl:grid-cols-[minmax(280px,320px)_minmax(0,1fr)_minmax(320px,360px)]">
          <aside aria-label="Што знам за вас" className="vz-scroll relative min-h-0 overflow-y-auto border-r border-rule px-5 py-5">
            <MemoryRail />
          </aside>
          <main className="relative min-h-0 min-w-0 overflow-hidden"><Outlet /></main>
          <aside aria-label="Глукоза, терапија и дневник" className="vz-scroll relative min-h-0 space-y-4 overflow-y-auto border-l border-rule px-4 py-5">
            <GlucosePanel />
            <TherapyToday compact />
            <QuickJournal />
          </aside>
        </div>
      )}
      {layout === 'mobile' && <TabBar />}
    </div>
  )
}

export default function PatientApp() {
  return (
    <MockGate>
      <PatientDataProvider>
        <EmergencyProvider>
          <GlucoseProvider>
            <JournalProvider>
              <ChatProvider>
                <DocViewerProvider>
                  <Routes>
                    <Route element={<Shell />}>
                      <Route index element={<ChatRoute />} />
                      <Route path="karton" element={<KartonRoute />} />
                      <Route path="terapija" element={<Scroll><TherapyView /></Scroll>} />
                      <Route path="dnevnik" element={<Scroll><JournalView /></Scroll>} />
                      <Route path="uredi" element={<Scroll><DevicesView /></Scroll>} />
                      <Route path="*" element={<ChatRoute />} />
                    </Route>
                  </Routes>
                  <DocViewer />
                </DocViewerProvider>
              </ChatProvider>
            </JournalProvider>
          </GlucoseProvider>
        </EmergencyProvider>
      </PatientDataProvider>
    </MockGate>
  )
}
