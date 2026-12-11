import { fmt1, fmtNum } from '../../../components/shared/format'
import { ApiError } from '../../../api/client'
import type { Trend } from '../../../api/types'

const pad = (n: number) => String(n).padStart(2, '0')

export const hhmm = (iso: string) => {
  const d = new Date(iso)
  return Number.isNaN(d.getTime()) ? '' : `${pad(d.getHours())}:${pad(d.getMinutes())}`
}
export const ddmm = (iso: string) => {
  const d = new Date(iso)
  return Number.isNaN(d.getTime()) ? iso : `${pad(d.getDate())}.${pad(d.getMonth() + 1)}.`
}

/** "сега", "пред 4 мин", "пред 2 ч", "вчера", "08.12." */
export function relative(iso: string, now = Date.now()): string {
  const t = new Date(iso).getTime()
  if (Number.isNaN(t)) return ''
  const min = Math.round((now - t) / 60000)
  if (min < 1) return 'сега'
  if (min < 60) return `пред ${min} мин`
  const h = Math.floor(min / 60)
  if (h < 24) return `пред ${h} ч`
  if (h < 48) return 'вчера'
  return ddmm(iso)
}

// Formatted by hand: Chromium ships without mk-MK number data (would show a decimal point).
/** Glucose-style number: always one decimal, Macedonian comma. */
export const num1 = (n: number) => fmt1(n)
/** Generic number, up to one decimal. */
export const num = (n: number) => fmtNum(n)

export const trendGlyph: Record<Trend, string> = {
  rising_fast: '⇈', rising: '↗', flat: '→', falling: '↘', falling_fast: '⇊',
}
export const trendLabel: Record<Trend, string> = {
  rising_fast: 'брзо расте', rising: 'расте', flat: 'стабилно', falling: 'опаѓа', falling_fast: 'брзо опаѓа',
}
export const isTrend = (t: string | null | undefined): t is Trend => !!t && t in trendGlyph

export const OFFLINE = 'Не можам да се поврзам со серверот. Проверете дали е стартуван.'

/** Human message for a failed request: the server's Macedonian message when it sent one, otherwise the offline hint. */
export function errorText(e: unknown): string {
  if (e instanceof ApiError) {
    if (e.status === 401 || e.status === 403) return 'Потребен е админ-токен. Внесете го погоре и зачувајте.'
    if (!/^Грешка \d+$/.test(e.message)) return e.message
    if (e.status < 500) return `Барањето не успеа (грешка ${e.status}). Обидете се повторно.`
  }
  return OFFLINE
}
