import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from 'react'
import { useLive } from '../../lib/useLive'

export type VitalKind = 'pulse' | 'pressure'
/** Device integration input. Simulation is explicitly marked and never written to the journal. */
export type DeviceVitalReading = { deviceId: string; ts: string; source: 'device' | 'simulation' } & (
  | { kind: 'pulse'; pulse: number }
  | { kind: 'pressure'; systolic: number; diastolic: number }
)
interface DeviceStream { readings: DeviceVitalReading[]; running: boolean; step: number }
type Streams = Record<VitalKind, DeviceStream>
interface DeviceVitals {
  streams: Streams
  toggle: (kind: VitalKind) => void
  reset: (kind: VitalKind) => void
}

const TICK_MS = 5000
const HISTORY = 14
const MAX_READINGS = 60
const Ctx = createContext<DeviceVitals | null>(null)

function sample(kind: VitalKind, step: number, timestamp: number): DeviceVitalReading {
  const base = { deviceId: `simulated-${kind}`, ts: new Date(timestamp).toISOString(), source: 'simulation' as const }
  if (kind === 'pulse') return { ...base, kind, pulse: Math.round(74 + 6 * Math.sin(step * 0.7) + 2 * Math.cos(step * 1.3)) }
  return {
    ...base, kind,
    systolic: Math.round(130 + 7 * Math.sin(step * 0.45) + 2 * Math.cos(step * 0.9)),
    diastolic: Math.round(81 + 4 * Math.sin(step * 0.45 + 0.4) + Math.cos(step * 0.9)),
  }
}

function initialStream(kind: VitalKind, now: number, running = true): DeviceStream {
  return {
    running, step: HISTORY - 1,
    readings: Array.from({ length: HISTORY }, (_, step) => sample(kind, step, now - (HISTORY - 1 - step) * TICK_MS)),
  }
}
function initialStreams(): Streams {
  const now = Date.now()
  return { pulse: initialStream('pulse', now), pressure: initialStream('pressure', now) }
}
function advance(stream: DeviceStream, kind: VitalKind, now: number): DeviceStream {
  if (!stream.running) return stream
  const step = stream.step + 1
  return { ...stream, step, readings: [...stream.readings, sample(kind, step, now)].slice(-MAX_READINGS) }
}

/** Browser-local demo devices; state survives navigation but is never persisted as clinical data. */
export function DeviceVitalsProvider({ children }: { children: ReactNode }) {
  const [streams, setStreams] = useState<Streams>(initialStreams)
  useEffect(() => {
    const timer = window.setInterval(() => {
      const now = Date.now()
      setStreams(prev => {
        if (!prev.pulse.running && !prev.pressure.running) return prev
        return { pulse: advance(prev.pulse, 'pulse', now), pressure: advance(prev.pressure, 'pressure', now) }
      })
    }, TICK_MS)
    return () => window.clearInterval(timer)
  }, [])
  useLive('reset', () => setStreams(initialStreams()))

  const toggle = useCallback((kind: VitalKind) => {
    setStreams(prev => ({ ...prev, [kind]: { ...prev[kind], running: !prev[kind].running } }))
  }, [])
  const reset = useCallback((kind: VitalKind) => {
    setStreams(prev => ({ ...prev, [kind]: initialStream(kind, Date.now(), prev[kind].running) }))
  }, [])
  const value = useMemo(() => ({ streams, toggle, reset }), [streams, toggle, reset])
  return <Ctx.Provider value={value}>{children}</Ctx.Provider>
}

export function useDeviceVitals(): DeviceVitals {
  const value = useContext(Ctx)
  if (!value) throw new Error('useDeviceVitals outside DeviceVitalsProvider')
  return value
}
