import type { Trend } from '../../api/types'
import { TREND_ANGLE, TREND_WORD } from './glucoseFormat'

/** Rotated arrow glyph; fast trends get a double chevron. */
export function TrendArrow({ trend, className = 'size-7' }: { trend: Trend; className?: string }) {
  const fast = trend === 'rising_fast' || trend === 'falling_fast'
  return (
    <svg viewBox="0 0 24 24" className={className} role="img" aria-label={`Тренд: ${TREND_WORD[trend]}`}
      style={{ transform: `rotate(${TREND_ANGLE[trend]}deg)` }}>
      <path d="M4 12h14" stroke="currentColor" strokeWidth="2.4" strokeLinecap="round" />
      <path d="M13 6.5L18.5 12 13 17.5" fill="none" stroke="currentColor" strokeWidth="2.4" strokeLinecap="round" strokeLinejoin="round" />
      {fast && <path d="M8 6.5L13.5 12 8 17.5" fill="none" stroke="currentColor" strokeWidth="2.4" strokeLinecap="round" strokeLinejoin="round" opacity=".55" />}
    </svg>
  )
}
