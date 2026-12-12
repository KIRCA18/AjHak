import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from 'react'
import { api } from '../../api/client'
import type { EmergencyPayload, JournalEntry, JournalKind, Measurements } from '../../api/types'
import { useLive } from '../../lib/useLive'
import { useEmergency } from '../emergency/EmergencyContext'

interface JournalApi {
  entries: JournalEntry[]
  loading: boolean
  error: string | null
  reload: () => void
  add: (kind: JournalKind, text: string, m?: Partial<Measurements>) => Promise<JournalEntry>
  addVoice: (audio: Blob, kind: JournalKind) => Promise<{ entry: JournalEntry; transcript: string }>
  addPhoto: (file: File, caption: string, kind: JournalKind, m: Partial<Measurements>, ocrText?: string | null) => Promise<JournalEntry>
}

const Ctx = createContext<JournalApi | null>(null)
const newestFirst = (a: JournalEntry, b: JournalEntry) => b.ts.localeCompare(a.ts)

/** Journal entries (newest first), live `journal` events, and the add actions. Emergencies raise the takeover. */
export function JournalProvider({ children }: { children: ReactNode }) {
  const [entries, setEntries] = useState<JournalEntry[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)
  const [tick, setTick] = useState(0)
  const { raise } = useEmergency()

  useEffect(() => {
    let alive = true
    setLoading(true)
    api.journal()
      .then(e => { if (alive) { setEntries([...e].sort(newestFirst)); setError(null) } })
      .catch(() => { if (alive) setError('Дневникот не можеше да се вчита.') })
      .finally(() => { if (alive) setLoading(false) })
    return () => { alive = false }
  }, [tick])

  const upsert = useCallback((e: JournalEntry) => {
    setEntries(prev => prev.some(x => x.id === e.id) ? prev : [e, ...prev].sort(newestFirst))
  }, [])
  const handle = useCallback((entry: JournalEntry, emergency: EmergencyPayload | null) => {
    upsert(entry)
    if (emergency) raise(emergency)
  }, [upsert, raise])

  useLive('journal', upsert)
  const reload = useCallback(() => setTick(t => t + 1), [])
  useLive('reset', reload)

  const add = useCallback(async (kind: JournalKind, text: string, m?: Partial<Measurements>) => {
    const r = await api.addJournal(kind, text, m)
    handle(r.entry, r.emergency)
    return r.entry
  }, [handle])
  const addVoice = useCallback(async (audio: Blob, kind: JournalKind) => {
    const r = await api.addJournalVoice(audio, kind)
    handle(r.entry, r.emergency)
    return { entry: r.entry, transcript: r.transcript }
  }, [handle])
  const addPhoto = useCallback(async (file: File, caption: string, kind: JournalKind, m: Partial<Measurements>, ocrText?: string | null) => {
    const r = await api.addJournalPhoto(file, caption, kind, m, ocrText)
    handle(r.entry, r.emergency)
    return r.entry
  }, [handle])

  const value = useMemo(() => ({ entries, loading, error, reload, add, addVoice, addPhoto }),
    [entries, loading, error, reload, add, addVoice, addPhoto])
  return <Ctx.Provider value={value}>{children}</Ctx.Provider>
}

export function useJournal(): JournalApi {
  const v = useContext(Ctx)
  if (!v) throw new Error('useJournal outside JournalProvider')
  return v
}
