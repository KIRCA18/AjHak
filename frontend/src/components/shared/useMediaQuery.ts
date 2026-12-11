import { useSyncExternalStore } from 'react'

export function useMediaQuery(query: string): boolean {
  return useSyncExternalStore(
    cb => { const m = window.matchMedia(query); m.addEventListener('change', cb); return () => m.removeEventListener('change', cb) },
    () => window.matchMedia(query).matches,
    () => false,
  )
}

export type Layout = 'mobile' | 'tablet' | 'desktop'
/** Patient layout tiers: <768px phone, 768–1099px two columns, ≥1100px three columns. */
export function useLayout(): Layout {
  const desk = useMediaQuery('(min-width: 1100px)')
  const tab = useMediaQuery('(min-width: 768px)')
  return desk ? 'desktop' : tab ? 'tablet' : 'mobile'
}
