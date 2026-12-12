import { useEffect, useState } from 'react'

/**
 * Plain text for speaking: no markdown, no [D4] tags, no HTML. Each heading or list item ends with a full stop,
 * so the voice pauses between them instead of running them together. Numbers and units are left for the server
 * (MacedonianSpeechText turns them into words).
 */
export function toSpeakable(md: string): string {
  return md
    .replace(/\[(?:D|U)\d+\]/g, '')
    .replace(/<\/?[a-zA-Z][^>]*>/g, '')
    .replace(/!\[[^\]]*\]\([^)]*\)/g, '')
    .replace(/\[([^\]]+)\]\([^)]*\)/g, '$1')
    .replace(/`{1,3}[^`]*`{1,3}/g, m => m.replace(/`/g, ''))
    .split('\n')
    .map(line => line
      .replace(/^\s{0,3}#{1,6}\s+/, '')
      .replace(/^\s*>\s?/, '')
      .replace(/^\s*[-*+]\s+/, '')
      .replace(/[*_~|]/g, '')
      .replace(/^\s*\d+[.)]\s+/, '')
      .trim())
    .filter(Boolean)
    .map(line => (/[.!?…:;,]$/.test(line) ? line : `${line}.`))
    .join(' ')
    .replace(/\s+/g, ' ')
    .trim()
}

/**
 * Splits speakable text at sentence ends into pieces the TTS model synthesizes quickly. The first piece is short,
 * so playback starts within a few seconds; the rest are fetched one ahead while the previous one plays.
 */
export function speechChunks(text: string, max = 300, first = 160): string[] {
  const pieces: string[] = []
  for (const sentence of text.split(/(?<=[.!?…:;])\s+/)) {
    let rest = sentence.trim()
    while (rest.length > max) {
      let cut = rest.lastIndexOf(', ', max)
      if (cut < max / 3) cut = rest.lastIndexOf(' ', max)
      if (cut <= 0) cut = max
      pieces.push(rest.slice(0, cut + 1).trim())
      rest = rest.slice(cut + 1).trim()
    }
    if (rest) pieces.push(rest)
  }
  const chunks: string[] = []
  let cur = ''
  for (const p of pieces) {
    const limit = chunks.length === 0 ? first : max
    if (cur && cur.length + 1 + p.length > limit) { chunks.push(cur); cur = p } else cur = cur ? `${cur} ${p}` : p
  }
  if (cur) chunks.push(cur)
  return chunks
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
