import { createContext, useCallback, useContext, useMemo, useRef, useState, type ReactNode } from 'react'
import type { EmergencyPayload } from '../../api/types'
import { useLive } from '../../lib/useLive'
import { EmergencyTakeover } from './EmergencyTakeover'

interface EmergencyApi {
  current: EmergencyPayload | null
  /** Show the full-screen takeover (deduplicated by alertId). */
  raise: (p: EmergencyPayload) => void
  /** Re-open a payload the person already dismissed (e.g. from the chat note). */
  reopen: (p: EmergencyPayload) => void
  dismiss: () => void
}

const Ctx = createContext<EmergencyApi | null>(null)

/** Hosts the emergency takeover; listens for live `emergency` events from the stream. */
export function EmergencyProvider({ children }: { children: ReactNode }) {
  const [current, setCurrent] = useState<EmergencyPayload | null>(null)
  const seen = useRef(new Set<string>())

  const raise = useCallback((p: EmergencyPayload) => {
    if (p.alertId && seen.current.has(p.alertId)) return
    if (p.alertId) seen.current.add(p.alertId)
    setCurrent(p)
  }, [])
  const reopen = useCallback((p: EmergencyPayload) => setCurrent(p), [])
  const dismiss = useCallback(() => setCurrent(null), [])

  useLive('emergency', raise)
  useLive('reset', () => { setCurrent(null); seen.current.clear() })

  const value = useMemo(() => ({ current, raise, reopen, dismiss }), [current, raise, reopen, dismiss])
  return (
    <Ctx.Provider value={value}>
      {children}
      {current && <EmergencyTakeover payload={current} onDismiss={dismiss} />}
    </Ctx.Provider>
  )
}

export function useEmergency(): EmergencyApi {
  const v = useContext(Ctx)
  if (!v) throw new Error('useEmergency outside EmergencyProvider')
  return v
}
