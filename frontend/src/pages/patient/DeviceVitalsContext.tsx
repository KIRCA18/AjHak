import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from 'react'
import { useJournal } from '../../features/journal/JournalContext'
import { useLive } from '../../lib/useLive'

export type VitalKind = 'pulse' | 'pressure'
/**
 * One vital-sign reading for a side-panel graph. Pulse comes from a wearable (simulated until hardware integration and
 * never written to the journal). Blood pressure is measured with a cuff now and then, so its readings are the patient's
 * own journal measurements: no wearable measures blood pressure continuously.
 */
export type DeviceVitalReading = { deviceId: string; ts: string; source: 'device' | 'simulation' | 'journal' } & (
  | { kind: 'pulse'; pulse: number }
  | { kind: 'pressure'; systolic: number; diastolic: number }
)
export interface PulseStream { readings: DeviceVitalReading[]; running: boolean; step: number }
interface DeviceVitals {
  pulse: PulseStream
  toggle: () => void
  reset: () => void
}

const TICK_MS = 5000
const HISTORY = 14
const MAX_READINGS = 60
const Ctx = createContext<DeviceVitals | null>(null)

function sample(step: number, timestamp: number): DeviceVitalReading {
  return {
    deviceId: 'simulated-pulse', ts: new Date(timestamp).toISOString(), source: 'simulation', kind: 'pulse',
    pulse: Math.round(74 + 6 * Math.sin(step * 0.7) + 2 * Math.cos(step * 1.3)),
  }
}

function initialStream(now: number, running = true): PulseStream {
  return {
    running, step: HISTORY - 1,
    readings: Array.from({ length: HISTORY }, (_, step) => sample(step, now - (HISTORY - 1 - step) * TICK_MS)),
  }
}
function advance(stream: PulseStream, now: number): PulseStream {
  if (!stream.running) return stream
  const step = stream.step + 1
  return { ...stream, step, readings: [...stream.readings, sample(step, now)].slice(-MAX_READINGS) }
}

/** Browser-local demo pulse wearable; state survives navigation but is never persisted as clinical data. */
export function DeviceVitalsProvider({ children }: { children: ReactNode }) {
  const [pulse, setPulse] = useState<PulseStream>(() => initialStream(Date.now()))
  useEffect(() => {
    const timer = window.setInterval(() => setPulse(prev => advance(prev, Date.now())), TICK_MS)
    return () => window.clearInterval(timer)
  }, [])
  useLive('reset', () => setPulse(initialStream(Date.now())))

  const toggle = useCallback(() => setPulse(prev => ({ ...prev, running: !prev.running })), [])
  const reset = useCallback(() => setPulse(prev => initialStream(Date.now(), prev.running)), [])
  const value = useMemo(() => ({ pulse, toggle, reset }), [pulse, toggle, reset])
  return <Ctx.Provider value={value}>{children}</Ctx.Provider>
}

export function useDeviceVitals(): DeviceVitals {
  const value = useContext(Ctx)
  if (!value) throw new Error('useDeviceVitals outside DeviceVitalsProvider')
  return value
}

/** Cuff measurements the patient entered in the journal (typed, spoken or read from a photo), oldest first. */
export function usePressureReadings(): DeviceVitalReading[] {
  const { entries } = useJournal()
  return useMemo(() => entries.flatMap((e): DeviceVitalReading[] => {
    const { systolic, diastolic } = e.measurements
    return systolic != null && diastolic != null
      ? [{ deviceId: 'cuff', ts: e.ts, source: 'journal', kind: 'pressure', systolic, diastolic }]
      : []
  }).reverse(), [entries])
}
