import { BrowserRouter, Route, Routes } from 'react-router-dom'
import PatientApp from './pages/patient/PatientApp'
import DoctorApp from './pages/doctor/DoctorApp'
import DemoSimulator from './features/simulator/DemoSimulator'
import { ErrorBoundary } from './components/shared/ErrorBoundary'

export default function App() {
  return (
    <BrowserRouter>
      <Routes>
        <Route path="/doctor/*" element={<ErrorBoundary><DoctorApp /></ErrorBoundary>} />
        <Route path="/*" element={<ErrorBoundary><PatientApp /></ErrorBoundary>} />
      </Routes>
      <ErrorBoundary fallback={null}><DemoSimulator /></ErrorBoundary>
    </BrowserRouter>
  )
}
