import type { Trend } from '../../api/types'

export const TARGET_LOW = 3.9
export const TARGET_HIGH = 10

export type GlucoseStatus = 'low' | 'in' | 'high'
export const statusOf = (mmol: number): GlucoseStatus => mmol < TARGET_LOW ? 'low' : mmol > TARGET_HIGH ? 'high' : 'in'

export const STATUS_WORD: Record<GlucoseStatus, string> = { low: 'Ниско', in: 'Во опсег', high: 'Високо' }
/** Token classes per status (text tones for large numerals, dot fills for small marks). */
export const STATUS_TEXT: Record<GlucoseStatus, string> = { low: 'text-alarm', in: 'text-ink', high: 'text-caution' }
export const STATUS_DOT: Record<GlucoseStatus, string> = { low: 'bg-alarm', in: 'bg-ok', high: 'bg-caution' }
export const STATUS_WASH: Record<GlucoseStatus, string> = { low: 'bg-alarm-wash', in: 'bg-ok-wash', high: 'bg-caution-wash' }

export const TREND_ANGLE: Record<Trend, number> = { rising_fast: -90, rising: -45, flat: 0, falling: 45, falling_fast: 90 }
export const TREND_WORD: Record<Trend, string> = {
  rising_fast: 'расте брзо', rising: 'расте', flat: 'стабилно', falling: 'опаѓа', falling_fast: 'опаѓа брзо',
}
