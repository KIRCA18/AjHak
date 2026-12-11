/**
 * Demo mode contract (shared with the patient app):
 * - localStorage `demo` = "1" while demo mode is on (the patient app may show model badges).
 * - `window` CustomEvent `vezilka:ask` with `detail: { prompt: string }` asks the patient chat to fill its input.
 *   The prompt is also stored in sessionStorage `vezilka:pendingAsk` for a chat that mounts later.
 * - `window` CustomEvent `vezilka:demo` with `detail: { on: boolean }` fires when demo mode toggles.
 */
export const DEMO_KEY = 'demo'
export const ASK_EVENT = 'vezilka:ask'
export const PENDING_ASK_KEY = 'vezilka:pendingAsk'
export interface AskDetail { prompt: string }

export const isDemoMode = () => localStorage.getItem(DEMO_KEY) === '1'
export function setDemoMode(on: boolean) {
  if (on) localStorage.setItem(DEMO_KEY, '1')
  else localStorage.removeItem(DEMO_KEY)
  window.dispatchEvent(new CustomEvent('vezilka:demo', { detail: { on } }))
}

/** Sends a prompt to the patient chat and copies it to the clipboard. Resolves true if the clipboard copy worked. */
export async function askPatient(prompt: string): Promise<boolean> {
  sessionStorage.setItem(PENDING_ASK_KEY, prompt)
  window.dispatchEvent(new CustomEvent<AskDetail>(ASK_EVENT, { detail: { prompt } }))
  try { await navigator.clipboard.writeText(prompt); return true } catch { return false }
}
