import { createContext, useCallback, useContext, useMemo, type ReactNode } from 'react'
import { useSearchParams } from 'react-router-dom'

interface DocViewerApi { docId: string | null; open: (id: string) => void; close: () => void }
const Ctx = createContext<DocViewerApi | null>(null)

/** The document viewer is driven by `?doc=D4`, so any citation is deep-linkable. */
export function DocViewerProvider({ children }: { children: ReactNode }) {
  const [params, setParams] = useSearchParams()
  const docId = params.get('doc')
  const open = useCallback((id: string) => setParams(p => { const n = new URLSearchParams(p); n.set('doc', id); return n }), [setParams])
  const close = useCallback(() => setParams(p => { const n = new URLSearchParams(p); n.delete('doc'); return n }), [setParams])
  const value = useMemo(() => ({ docId, open, close }), [docId, open, close])
  return <Ctx.Provider value={value}>{children}</Ctx.Provider>
}

export function useDocViewer(): DocViewerApi {
  const v = useContext(Ctx)
  if (!v) throw new Error('useDocViewer outside DocViewerProvider')
  return v
}
