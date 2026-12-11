import { useEffect, useRef, useState } from 'react'
import { onLive, onLiveStatus } from '../api/client'
import type { LiveEventMap } from '../api/types'

/** Subscribe to a live event from GET /api/stream for the component's lifetime. */
export function useLive<K extends keyof LiveEventMap>(event: K, handler: (d: LiveEventMap[K]) => void) {
  const ref = useRef(handler)
  ref.current = handler
  useEffect(() => onLive(event, d => ref.current(d)), [event])
}

export function useLiveConnected(): boolean {
  const [ok, setOk] = useState(false)
  useEffect(() => onLiveStatus(setOk), [])
  return ok
}
