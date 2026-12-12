import type { DrugCheckResult, DrugStatus } from '../../api/types'
import { decimalComma } from '../../components/shared/format'

/** Backend lab facts read like "eGFR: 52 mL/min/1.73m² (2026-11-20)": drop the ISO date (the stamp shows it) and use decimal commas. */
export function cleanFactLabel(label: string): string {
  return decimalComma(label.replace(/\s*\(\d{4}-\d{2}-\d{2}\)/g, ''))
}

export function headline(r: DrugCheckResult): string {
  const brand = r.product?.brand ?? r.query
  switch (r.status) {
    case 'avoid': return `Избегнувајте ${brand}`
    case 'caution': return `Потребна е претпазливост со ${brand}`
    case 'ok': return `Нема пронајдени пречки за ${brand}`
    default: return `„${brand}“ не е пронајден во базата на лекови`
  }
}

export const STATUS_SURFACE: Record<DrugStatus, { border: string; background: string }> = {
  avoid: { border: 'border-caution/50', background: 'bg-caution-wash' },
  caution: { border: 'border-caution/40', background: 'bg-caution-wash' },
  ok: { border: 'border-ok/35', background: 'bg-ok-wash' },
  unknown: { border: 'border-rule', background: 'bg-paper' },
}

export const STATUS_GUIDANCE: Record<DrugStatus, string> = {
  avoid: 'Разговарајте со вашиот лекар или фармацевт пред да го земете.',
  caution: 'Прашајте го вашиот лекар или фармацевт пред да го земете.',
  ok: 'Оваа проверка се заснова на податоците во вашиот картон.',
  unknown: 'Проверете го името на пакувањето или прашајте фармацевт.',
}

/** Reads a design token at runtime (canvas drawing can't use CSS variables directly). */
export function token(name: string, fallback = 'currentColor'): string {
  const v = getComputedStyle(document.documentElement).getPropertyValue(`--color-${name}`).trim()
  return v || fallback
}
