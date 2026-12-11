import { useCallback, useEffect, useRef, useState, type Dispatch, type SetStateAction } from 'react'
import { errorText } from './format'

export interface Resource<T> {
  data: T | null
  error: string | null
  loading: boolean
  reload: () => void
  setData: Dispatch<SetStateAction<T | null>>
}

/** Fetch once on mount (and on `reload`), keeping the last good data while reloading. */
export function useResource<T>(load: () => Promise<T>): Resource<T> {
  const [data, setData] = useState<T | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [loading, setLoading] = useState(true)
  const loadRef = useRef(load)
  loadRef.current = load
  const seq = useRef(0)

  const reload = useCallback(() => {
    const id = ++seq.current
    setLoading(true)
    loadRef.current()
      .then(d => { if (id === seq.current) { setData(d); setError(null) } })
      .catch(e => { if (id === seq.current) setError(errorText(e)) })
      .finally(() => { if (id === seq.current) setLoading(false) })
  }, [])

  useEffect(() => { reload() }, [reload])
  return { data, error, loading, reload, setData }
}

/** Re-render every `ms` so relative times stay fresh. */
export function useNow(ms = 30000): number {
  const [now, setNow] = useState(() => Date.now())
  useEffect(() => {
    const t = setInterval(() => setNow(Date.now()), ms)
    return () => clearInterval(t)
  }, [ms])
  return now
}
