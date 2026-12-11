// Formatted by hand: many browsers ship without mk-MK number data and fall back to a decimal point.
const comma = (s: string) => s.replace('.', ',')

/** Decimal comma inside free text from the API ("3.9–6.1", "1.73m²"); dates such as 15.06.2019 are left alone. */
export const decimalComma = (s: string) => s.replace(/(?<![\d.])(\d+)\.(\d+)(?![.\d])/g, '$1,$2')

/** Macedonian number formatting (decimal comma, at most one decimal). */
export const fmtNum = (n: number) => comma(String(Math.round(n * 10) / 10))
/** Always one decimal, e.g. glucose 9,4. */
export const fmt1 = (n: number) => comma(n.toFixed(1))

const pad = (n: number) => String(n).padStart(2, '0')
export function fmtTime(iso: string | number | Date): string {
  const d = new Date(iso)
  return Number.isNaN(d.getTime()) ? '' : `${pad(d.getHours())}:${pad(d.getMinutes())}`
}

const MONTHS = ['јануари', 'февруари', 'март', 'април', 'мај', 'јуни', 'јули', 'август', 'септември', 'октомври', 'ноември', 'декември']
export function fmtLongDate(iso: string | Date): string {
  const d = new Date(iso)
  return Number.isNaN(d.getTime()) ? String(iso) : `${d.getDate()} ${MONTHS[d.getMonth()]} ${d.getFullYear()}`
}

const dayKey = (d: Date) => `${d.getFullYear()}-${d.getMonth()}-${d.getDate()}`
/** "Денес", "Вчера" or a long date. */
export function dayLabel(iso: string): string {
  const d = new Date(iso)
  const now = new Date()
  const y = new Date(now); y.setDate(now.getDate() - 1)
  if (dayKey(d) === dayKey(now)) return 'Денес'
  if (dayKey(d) === dayKey(y)) return 'Вчера'
  return fmtLongDate(d)
}
export const sameDay = (a: string, b: string) => dayKey(new Date(a)) === dayKey(new Date(b))

/** "пред 2 мин" style relative time for recent events. */
export function fmtAgo(ms: number, now = Date.now()): string {
  const s = Math.max(0, Math.round((now - ms) / 1000))
  if (s < 45) return 'штотуку'
  const m = Math.round(s / 60)
  if (m < 60) return `пред ${m} мин`
  const h = Math.round(m / 60)
  return `пред ${h} ч`
}

/** Model badge text: real models show "provider / model"; the rule engine and scripted demo answers get Macedonian labels. */
export function providerLabel(provider: string, model?: string | null): string {
  if (provider === 'rules') return 'Безбедносни правила'
  if (provider === 'scripted') return 'Подготвен демо одговор'
  return model ? `${provider} / ${model}` : provider
}
