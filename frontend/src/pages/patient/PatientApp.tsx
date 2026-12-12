import { useEffect, useState, type ReactNode } from 'react'
import { Outlet, Route, Routes, useLocation, useNavigate } from 'react-router-dom'
import { useLayout } from '../../components/shared/useMediaQuery'
import { ChatProvider } from '../../features/chat/ChatContext'
import { ChatView } from '../../features/chat/ChatView'
import { ConversationList } from '../../features/chat/ConversationList'
import { ASK_EVENT } from '../../features/chat/speech'
import { EmergencyProvider } from '../../features/emergency/EmergencyContext'
import { GlucoseProvider } from '../../features/glucose/GlucoseContext'
import { GlucoseStrip } from '../../features/glucose/GlucosePanel'
import { JournalProvider } from '../../features/journal/JournalContext'
import { JournalView } from '../../features/journal/JournalView'
import { MemoryRail } from '../../features/memory/MemoryRail'
import { DocViewer } from '../../features/records/DocViewer'
import { DocViewerProvider } from '../../features/records/DocViewerContext'
import { PatientDataProvider } from '../../features/records/PatientDataContext'
import { RecordsView } from '../../features/records/RecordsView'
import { TherapyView } from '../../features/therapy/TherapyView'
import { DevicesView } from './DevicesView'
import { DeviceVitalsProvider } from './DeviceVitalsContext'
import { Header } from './Header'
import { SidePanel } from './SidePanel'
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
  const { hash } = useLocation()
  useEffect(() => {
    if (hash === '#rv-docs') document.getElementById('rv-docs')?.scrollIntoView({ block: 'start' })
  }, [hash])
  return (
    <Scroll>
      <div className="mx-auto w-full max-w-3xl space-y-10 px-4 py-5 md:px-6">
        <MemoryRail />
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
    <div className="vz-patient-shell flex h-dvh min-w-0 flex-col bg-paper text-ink">
      <Header layout={layout} />
      {layout === 'mobile' && (
        <main className="relative min-h-0 flex-1 overflow-hidden"><Outlet /></main>
      )}
      {layout === 'desktop' && (
        <div className="grid min-h-0 flex-1 grid-cols-[232px_minmax(0,1fr)_300px]">
          <aside aria-label="Разговори" className="flex min-h-0 min-w-0 flex-col overflow-x-hidden bg-ink px-4 pb-5 pt-4 text-sheet">
            <div className="vz-scroll min-h-0 min-w-0 flex-1 overflow-x-hidden overflow-y-auto"><ConversationList inverse /></div>
            <div className="shrink-0 space-y-1 px-2 pt-6 text-xs leading-relaxed text-paper/65">
              <p className="text-paper/85">Конектор за Мое Здравје</p>
              <p>Синтетички податоци</p>
            </div>
          </aside>
          <main className="relative min-h-0 min-w-0 overflow-hidden"><Outlet /></main>
          <aside aria-label="Здравствени графици" className="vz-scroll relative min-h-0 overflow-y-auto bg-paper">
            <SidePanel />
          </aside>
        </div>
      )}
      {layout === 'tablet' && (
        <div className="grid min-h-0 flex-1 grid-cols-[minmax(0,1fr)_minmax(240px,280px)]">
          <main className="relative min-h-0 min-w-0 overflow-hidden"><Outlet /></main>
          <aside aria-label="Разговори и здравствени графици" className="vz-scroll relative min-h-0 overflow-y-auto bg-paper">
            <SidePanel withHistory />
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
        <DeviceVitalsProvider>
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
        </DeviceVitalsProvider>
      </PatientDataProvider>
    </MockGate>
  )
}
