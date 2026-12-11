import { useEffect, useState } from 'react'

// ---- WebAudio beep: browsers only allow audio after a user gesture, so we unlock on the first one. ----
let ctx: AudioContext | null = null
function audio(): AudioContext | null {
  if (ctx) return ctx
  const Ctor = window.AudioContext ?? (window as unknown as { webkitAudioContext?: typeof AudioContext }).webkitAudioContext
  if (!Ctor) return null
  try { ctx = new Ctor() } catch { ctx = null }
  return ctx
}
export function unlockAudioOnGesture(): () => void {
  const unlock = () => { audio()?.resume().catch(() => undefined) }
  window.addEventListener('pointerdown', unlock, { once: true })
  window.addEventListener('keydown', unlock, { once: true })
  return () => { window.removeEventListener('pointerdown', unlock); window.removeEventListener('keydown', unlock) }
}

/** Two short tones. Silently does nothing if audio is blocked. Returns whether it played. */
export function beep(): boolean {
  const a = audio()
  if (!a || a.state !== 'running') return false
  const now = a.currentTime
  ;[0, 0.22].forEach((offset, i) => {
    const osc = a.createOscillator()
    const gain = a.createGain()
    osc.type = 'sine'
    osc.frequency.value = i === 0 ? 880 : 660
    gain.gain.setValueAtTime(0.0001, now + offset)
    gain.gain.exponentialRampToValueAtTime(0.25, now + offset + 0.02)
    gain.gain.exponentialRampToValueAtTime(0.0001, now + offset + 0.18)
    osc.connect(gain).connect(a.destination)
    osc.start(now + offset)
    osc.stop(now + offset + 0.2)
  })
  return true
}

/** Flashes "(n) Итно — Везилка" in the tab title while there are unacknowledged critical alerts. */
export function useTitleFlash(count: number, base: string) {
  useEffect(() => {
    const original = document.title
    document.title = base
    if (count <= 0) return () => { document.title = original }
    let on = true
    const flash = `(${count}) Итно — Везилка`
    document.title = flash
    const t = setInterval(() => { on = !on; document.title = on ? flash : base }, 1000)
    return () => { clearInterval(t); document.title = original }
  }, [count, base])
}

/** Boolean preference persisted in localStorage. */
export function useStoredFlag(key: string, initial: boolean): [boolean, (v: boolean) => void] {
  const [v, setV] = useState<boolean>(() => {
    const s = localStorage.getItem(key)
    return s === null ? initial : s === '1'
  })
  const set = (next: boolean) => { localStorage.setItem(key, next ? '1' : '0'); setV(next) }
  return [v, set]
}
