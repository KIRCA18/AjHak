import { useEffect, useState } from 'react'

/** Plain text for speaking: no markdown, no [D4] tags, no HTML. */
export function toSpeakable(md: string): string {
  return md
    .replace(/\[(?:D|U)\d+\]/g, '')
    .replace(/<[^>]+>/g, '')
    .replace(/!\[[^\]]*\]\([^)]*\)/g, '')
    .replace(/\[([^\]]+)\]\([^)]*\)/g, '$1')
    .replace(/`{1,3}[^`]*`{1,3}/g, m => m.replace(/`/g, ''))
    .replace(/^\s{0,3}#{1,6}\s+/gm, '')
    .replace(/^\s*[-*+]\s+/gm, '')
    .replace(/^\s*\d+\.\s+/gm, '')
    .replace(/[*_~>|]/g, '')
    .replace(/\s+/g, ' ')
    .trim()
}

/** Browser TTS fallback. Prefers a Macedonian voice, otherwise any available voice. */
export function speakInBrowser(text: string, onEnd: () => void): (() => void) | null {
  const synth = window.speechSynthesis
  if (!synth) return null
  const u = new SpeechSynthesisUtterance(text)
  u.lang = 'mk-MK'
  const voices = synth.getVoices()
  const voice = voices.find(v => v.lang.toLowerCase().startsWith('mk'))
    ?? voices.find(v => /^(sr|bg|ru)/i.test(v.lang))
    ?? voices.find(v => v.default) ?? voices[0]
  if (voice) u.voice = voice
  u.onend = onEnd
  u.onerror = onEnd
  synth.cancel()
  synth.speak(u)
  return () => { synth.cancel(); onEnd() }
}

/** True when localStorage (or the URL) opts into demo details (model badges). */
export function isDemo(): boolean {
  try {
    return localStorage.getItem('demo') === '1' || new URLSearchParams(window.location.search).get('demo') === '1'
  } catch { return false }
}

/** Live demo flag: follows the simulator's `vezilka:demo` event ({ on: boolean }). */
export function useDemo(): boolean {
  const [on, setOn] = useState(isDemo)
  useEffect(() => {
    const h = (e: Event) => setOn(Boolean((e as CustomEvent<{ on: boolean }>).detail?.on) || isDemo())
    window.addEventListener('vezilka:demo', h)
    return () => window.removeEventListener('vezilka:demo', h)
  }, [])
  return on
}

export const ASK_EVENT = 'vezilka:ask'
export const PENDING_ASK_KEY = 'vezilka:pendingAsk'

/** Reads and clears a prompt the demo simulator left for the chat. */
export function takePendingAsk(): string | null {
  try {
    const v = sessionStorage.getItem(PENDING_ASK_KEY)
    if (v != null) sessionStorage.removeItem(PENDING_ASK_KEY)
    return v
  } catch { return null }
}
