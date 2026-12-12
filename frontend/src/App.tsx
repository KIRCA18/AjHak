import { Suspense, lazy } from 'react'
import { BrowserRouter, Route, Routes } from 'react-router-dom'
import PatientApp from './pages/patient/PatientApp'
import DoctorApp from './pages/doctor/DoctorApp'
import DemoSimulator from './features/simulator/DemoSimulator'
import { ErrorBoundary } from './components/shared/ErrorBoundary'

// three.js only loads when someone opens the register.
const RegistryPage = lazy(() => import('./pages/registry/RegistryPage'))
const InteractionsPage = lazy(() => import('./pages/registry/InteractionsPage'))

export default function App() {
  return (
    <BrowserRouter>
      <Routes>
        <Route path="/doctor/*" element={<ErrorBoundary><DoctorApp /></ErrorBoundary>} />
        <Route path="/lekovi" element={<ErrorBoundary><Suspense fallback={null}><RegistryPage /></Suspense></ErrorBoundary>} />
        <Route path="/lekovi/interakcii" element={<ErrorBoundary><Suspense fallback={null}><InteractionsPage /></Suspense></ErrorBoundary>} />
        <Route path="/*" element={<ErrorBoundary><PatientApp /></ErrorBoundary>} />
      </Routes>
      <ErrorBoundary fallback={null}><DemoSimulator /></ErrorBoundary>
    </BrowserRouter>
  )
}
