import { useCallback, useState } from 'react'
import { api } from '../../../api/client'
import type { DoctorAlert } from '../../../api/types'
import { useLive } from '../../../lib/useLive'
import { beep } from './alertSignals'
import { errorText } from './format'
import { useResource } from './useResource'

const byNewest = (a: DoctorAlert, b: DoctorAlert) => b.createdAt.localeCompare(a.createdAt)

export interface AlertsState {
  pinned: DoctorAlert[]      // unacknowledged critical, newest first
  rest: DoctorAlert[]        // everything else, newest first
  loading: boolean
  error: string | null
  selectedId: string | null
  select: (id: string | null) => void
  freshId: string | null     // the critical alert that just arrived (pulses once)
  announcement: string       // text for the assertive live region
  ack: (id: string) => Promise<void>
  ackError: string | null
  reload: () => void
}

export function useAlerts(sound: boolean): AlertsState {
  const res = useResource(api.alerts)
  const [selectedId, setSelectedId] = useState<string | null>(null)
  const [freshId, setFreshId] = useState<string | null>(null)
  const [announcement, setAnnouncement] = useState('')
  const [ackError, setAckError] = useState<string | null>(null)
  const { setData } = res

  const upsert = useCallback((a: DoctorAlert) => {
    setData(list => [a, ...(list ?? []).filter(x => x.id !== a.id)].sort(byNewest))
  }, [setData])

  useLive('alert', a => {
    upsert(a)
    if (a.priority === 'critical' && !a.acknowledged) {
      setFreshId(a.id)
      setSelectedId(a.id)
      setAnnouncement(`Итно: ${a.title}`)
      if (sound) beep()
    }
  })
  useLive('alert_ack', ({ id }) => {
    setData(list => list?.map(a => a.id === id && !a.acknowledged
      ? { ...a, acknowledged: true, acknowledgedAt: new Date().toISOString() } : a) ?? null)
  })
  useLive('reset', () => { setSelectedId(null); setFreshId(null); res.reload() })

  const ack = useCallback(async (id: string) => {
    setAckError(null)
    try { upsert(await api.ackAlert(id)) } catch (e) { setAckError(errorText(e)) }
  }, [upsert])

  const all = [...(res.data ?? [])].sort(byNewest)
  const isPinned = (a: DoctorAlert) => a.priority === 'critical' && !a.acknowledged
  return {
    pinned: all.filter(isPinned),
    rest: all.filter(a => !isPinned(a)),
    loading: res.loading,
    error: res.error,
    selectedId,
    select: setSelectedId,
    freshId,
    announcement,
    ack,
    ackError,
    reload: res.reload,
  }
}
