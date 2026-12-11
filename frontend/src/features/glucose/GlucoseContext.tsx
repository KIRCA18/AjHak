import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from 'react'
import { api } from '../../api/client'
import type { GlucoseReading } from '../../api/types'
import { useLive, useLiveConnected } from '../../lib/useLive'

const WINDOW_MS = 6 * 60 * 60 * 1000

interface GlucoseState {
  readings: GlucoseReading[]
  latest: GlucoseReading | null
  loading: boolean
  error: string | null
  /** Wall-clock time the last live reading arrived. */
  lastReceivedAt: number | null
  connected: boolean
}

const Ctx = createContext<GlucoseState | null>(null)

const trim = (list: GlucoseReading[]) => {
  if (!list.length) return list
  const end = new Date(list[list.length - 1].ts).getTime()
  return list.filter(r => end - new Date(r.ts).getTime() <= WINDOW_MS)
}

/** Last 6 h of CGM readings, extended by live `glucose` events. */
export function GlucoseProvider({ children }: { children: ReactNode }) {
  const [readings, setReadings] = useState<GlucoseReading[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)
  const [lastReceivedAt, setLast] = useState<number | null>(null)
  const [tick, setTick] = useState(0)
  const connected = useLiveConnected()

  useEffect(() => {
    let alive = true
    setLoading(true)
    api.glucose(6)
      .then(r => { if (alive) { setReadings(trim(r)); setError(null) } })
      .catch(() => { if (alive) setError('Нема податоци од сензорот.') })
      .finally(() => { if (alive) setLoading(false) })
    return () => { alive = false }
  }, [tick])

  const onReading = useCallback((r: GlucoseReading) => {
    setLast(Date.now())
    setError(null)
    setReadings(prev => prev.some(x => x.ts === r.ts) ? prev : trim([...prev, r].sort((a, b) => a.ts.localeCompare(b.ts))))
  }, [])
  useLive('glucose', onReading)
  useLive('reset', () => { setLast(null); setTick(t => t + 1) })

  const value = useMemo<GlucoseState>(() => ({
    readings, latest: readings.length ? readings[readings.length - 1] : null, loading, error, lastReceivedAt, connected,
  }), [readings, loading, error, lastReceivedAt, connected])
  return <Ctx.Provider value={value}>{children}</Ctx.Provider>
}

export function useGlucose(): GlucoseState {
  const v = useContext(Ctx)
  if (!v) throw new Error('useGlucose outside GlucoseProvider')
  return v
}
