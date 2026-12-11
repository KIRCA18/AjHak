import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from 'react'
import { api } from '../../api/client'
import type { DocumentSummary, PatientProfile } from '../../api/types'
import { useLive } from '../../lib/useLive'

interface PatientData {
  profile: PatientProfile | null
  documents: DocumentSummary[]
  loading: boolean
  error: string | null
  reload: () => void
  addDocument: (d: DocumentSummary) => void
  docById: (id: string | null | undefined) => DocumentSummary | undefined
}

const Ctx = createContext<PatientData | null>(null)

const byDateDesc = (a: DocumentSummary, b: DocumentSummary) => b.date.localeCompare(a.date)

/** Patient profile (facts, labs) and the document list, kept fresh from the live stream. */
export function PatientDataProvider({ children }: { children: ReactNode }) {
  const [profile, setProfile] = useState<PatientProfile | null>(null)
  const [documents, setDocuments] = useState<DocumentSummary[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)
  const [tick, setTick] = useState(0)

  useEffect(() => {
    let alive = true
    setLoading(true)
    Promise.allSettled([api.patient(), api.documents()]).then(([p, d]) => {
      if (!alive) return
      if (p.status === 'fulfilled') { setProfile(p.value); setError(null) }
      else setError('Не можам да го вчитам вашиот картон. Проверете ја врската и обидете се повторно.')
      if (d.status === 'fulfilled') setDocuments([...d.value].sort(byDateDesc))
      setLoading(false)
    })
    return () => { alive = false }
  }, [tick])

  const reload = useCallback(() => setTick(t => t + 1), [])
  const addDocument = useCallback((d: DocumentSummary) => {
    setDocuments(prev => prev.some(x => x.id === d.id) ? prev : [d, ...prev].sort(byDateDesc))
  }, [])
  useLive('document', addDocument)
  useLive('reset', reload)

  const value = useMemo<PatientData>(() => ({
    profile, documents, loading, error, reload, addDocument,
    docById: (id) => (id ? documents.find(d => d.id === id) : undefined),
  }), [profile, documents, loading, error, reload, addDocument])

  return <Ctx.Provider value={value}>{children}</Ctx.Provider>
}

export function usePatientData(): PatientData {
  const v = useContext(Ctx)
  if (!v) throw new Error('usePatientData outside PatientDataProvider')
  return v
}
