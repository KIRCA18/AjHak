import type { Fact } from '../../api/types'

export type Slot = 'morning' | 'evening' | 'daily'
export const SLOT_LABEL: Record<Slot, string> = { morning: 'Наутро', evening: 'Навечер', daily: 'Еднаш дневно, во исто време' }

/** Maps a free-text schedule ("2× дневно, со појадок и вечера") to time-of-day slots. */
export function slotsFor(f: Fact): Slot[] {
  const s = (f.schedule ?? '').toLowerCase()
  const slots: Slot[] = []
  if (/2\s*[×x]/.test(s) || /појадок и вечера/.test(s)) return ['morning', 'evening']
  if (/наутро|утро|појадок/.test(s)) slots.push('morning')
  if (/навечер|вечер|пред спиење/.test(s)) slots.push('evening')
  return slots.length ? slots : ['daily']
}

export function mealNote(f: Fact, slot: Slot): string | null {
  const s = (f.schedule ?? '').toLowerCase()
  if (slot === 'morning' && s.includes('појадок')) return 'со појадок'
  if (slot === 'evening' && s.includes('вечера')) return 'со вечера'
  return null
}
