import { useEffect, useRef, useState } from 'react'
import { api } from '../../api/client'
import { speakInBrowser, speechChunks, toSpeakable } from './speech'

/**
 * Reads an answer aloud with the server voice, sentence by sentence: the next piece is fetched while the current one
 * plays, so a long answer starts in seconds. Browser speechSynthesis reads the rest when the server says so (503)
 * or a piece fails twice.
 */
export function ReadAloud({ text }: { text: string }) {
  const [state, setState] = useState<'idle' | 'loading' | 'playing'>('idle')
  const [error, setError] = useState<string | null>(null)
  const stopRef = useRef<(() => void) | null>(null)

  useEffect(() => () => stopRef.current?.(), [])

  const stop = () => { stopRef.current?.(); stopRef.current = null; setState('idle') }

  const play = async () => {
    setError(null)
    const chunks = speechChunks(toSpeakable(text))
    if (!chunks.length) return
    setState('loading')
    let stopped = false
    let src: string | null = null
    const audio = new Audio()
    const release = () => { if (src) URL.revokeObjectURL(src); src = null }
    const done = () => { release(); stopRef.current = null; setState('idle') }
    stopRef.current = () => { stopped = true; audio.pause(); done() }

    const browser = (from: number) => {
      release()
      const s = speakInBrowser(chunks.slice(from).join(' '), () => { stopRef.current = null; setState('idle') })
      if (s) { stopRef.current = () => { stopped = true; s() }; setState('playing') }
      else { stopRef.current = null; setState('idle'); setError('Читањето на глас не е достапно на овој уред.') }
    }
    // null = use the browser: at once for the first piece (503 means no server voice), after one retry for later ones.
    const fetchPiece = (i: number): Promise<Blob | null> =>
      api.tts(chunks[i]).catch(() => (i > 0 ? api.tts(chunks[i]).catch(() => null) : null))

    let next = fetchPiece(0)
    for (let i = 0; i < chunks.length; i++) {
      const blob = await next
      if (stopped) return
      if (!blob) { browser(i); return }
      next = i + 1 < chunks.length ? fetchPiece(i + 1) : Promise.resolve(null)
      release()
      src = URL.createObjectURL(blob)
      audio.src = src
      const ended = new Promise<boolean>(resolve => {
        audio.onended = () => resolve(true)
        audio.onerror = () => resolve(false)
      })
      try {
        await audio.play()
      } catch {
        if (!stopped) browser(i)
        return
      }
      setState('playing')
      const ok = await ended
      if (stopped) return
      if (!ok) { browser(i); return }
    }
    done()
  }

  return (
    <span className="inline-flex items-center gap-2">
      <button
        type="button"
        onClick={state === 'idle' ? play : stop}
        aria-pressed={state === 'playing'}
        className="inline-flex h-9 items-center gap-1.5 rounded-[var(--radius-control)] px-2 text-sm font-medium text-stamp hover:bg-stamp-wash"
      >
        <svg viewBox="0 0 20 20" className="size-4" aria-hidden="true">
          <path d="M3 8v4h3l4 3.5v-11L6 8H3z" fill="currentColor" />
          {state === 'playing'
            ? <path d="M13 7.5v5M16 6v8" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" />
            : <path d="M13 7.2a4 4 0 0 1 0 5.6M15.3 5a7 7 0 0 1 0 10" fill="none" stroke="currentColor" strokeWidth="1.6" strokeLinecap="round" />}
        </svg>
        {state === 'idle' ? 'Прочитај на глас' : state === 'loading' ? 'Се подготвува…' : 'Запри'}
      </button>
      {error && <span className="text-xs text-ink-soft">{error}</span>}
    </span>
  )
}
