import { useCallback, useEffect, useRef, useState } from 'react'

export const recordingSupported = () =>
  typeof window !== 'undefined' && typeof window.MediaRecorder !== 'undefined' && !!navigator.mediaDevices?.getUserMedia

/** Minimal MediaRecorder wrapper: start(), then stop() resolves with the recorded audio. */
export function useRecorder() {
  const [recording, setRecording] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const rec = useRef<MediaRecorder | null>(null)
  const chunks = useRef<Blob[]>([])
  const resolver = useRef<((b: Blob | null) => void) | null>(null)

  const start = useCallback(async () => {
    setError(null)
    try {
      const stream = await navigator.mediaDevices.getUserMedia({ audio: true })
      const mime = ['audio/webm;codecs=opus', 'audio/webm', 'audio/ogg'].find(m => MediaRecorder.isTypeSupported?.(m))
      const r = new MediaRecorder(stream, mime ? { mimeType: mime } : undefined)
      chunks.current = []
      r.ondataavailable = e => { if (e.data.size) chunks.current.push(e.data) }
      r.onstop = () => {
        stream.getTracks().forEach(t => t.stop())
        const blob = chunks.current.length ? new Blob(chunks.current, { type: r.mimeType || 'audio/webm' }) : null
        resolver.current?.(blob); resolver.current = null
        setRecording(false)
      }
      r.start()
      rec.current = r
      setRecording(true)
    } catch {
      setError('Немам пристап до микрофонот. Дозволете го микрофонот во прелистувачот или напишете ја пораката.')
    }
  }, [])

  const stop = useCallback(() => new Promise<Blob | null>(res => {
    const r = rec.current
    if (!r || r.state === 'inactive') { res(null); return }
    resolver.current = res
    r.stop()
    rec.current = null
  }), [])

  useEffect(() => () => { if (rec.current && rec.current.state !== 'inactive') rec.current.stop() }, [])
  return { recording, error, start, stop, setError }
}
