import { useEffect, useRef, useState } from 'react'
import { api } from '../../api/client'
import { speakInBrowser, toSpeakable } from './speech'

/** Reads an answer aloud: server TTS first, browser speechSynthesis when the server says so (503). */
export function ReadAloud({ text }: { text: string }) {
  const [state, setState] = useState<'idle' | 'loading' | 'playing'>('idle')
  const [error, setError] = useState<string | null>(null)
  const stopRef = useRef<(() => void) | null>(null)

  useEffect(() => () => stopRef.current?.(), [])

  const stop = () => { stopRef.current?.(); stopRef.current = null; setState('idle') }

  const play = async () => {
    setError(null)
    const speakable = toSpeakable(text)
    if (!speakable) return
    setState('loading')
    const browser = () => {
      const s = speakInBrowser(speakable, () => { stopRef.current = null; setState('idle') })
      if (s) { stopRef.current = s; setState('playing') }
      else { setState('idle'); setError('Читањето на глас не е достапно на овој уред.') }
    }
    try {
      const blob = await api.tts(speakable)
      if (!blob) { browser(); return }
      const src = URL.createObjectURL(blob)
      const audio = new Audio(src)
      const done = () => { URL.revokeObjectURL(src); stopRef.current = null; setState('idle') }
      audio.onended = done
      audio.onerror = done
      stopRef.current = () => { audio.pause(); done() }
      await audio.play()
      setState('playing')
    } catch {
      browser()
    }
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
