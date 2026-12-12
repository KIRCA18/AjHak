import type { JournalKind, Measurements } from '../../api/types'
import { fmtNum } from '../../components/shared/format'

export const KINDS: { kind: JournalKind; label: string }[] = [
  { kind: 'meal', label: 'Оброк' },
  { kind: 'symptom', label: 'Симптом' },
  { kind: 'measurement', label: 'Мерење' },
  { kind: 'note', label: 'Белешка' },
]
export const KIND_LABEL: Record<JournalKind, string> = { meal: 'Оброк', symptom: 'Симптом', measurement: 'Мерење', note: 'Белешка' }

export function KindIcon({ kind, className = 'size-5' }: { kind: JournalKind; className?: string }) {
  const s = { fill: 'none', stroke: 'currentColor', strokeWidth: 1.6, strokeLinecap: 'round' as const, strokeLinejoin: 'round' as const }
  return (
    <svg viewBox="0 0 20 20" className={className} aria-hidden="true">
      {kind === 'meal' && <><path {...s} d="M3 10h14a7 7 0 0 1-14 0z" /><path {...s} d="M7 6.5c0-1 1-1.2 1-2.2M11 6.5c0-1 1-1.2 1-2.2" /></>}
      {kind === 'symptom' && <path {...s} d="M10 16.5s-6-3.6-6-8a3.3 3.3 0 0 1 6-1.9 3.3 3.3 0 0 1 6 1.9c0 4.4-6 8-6 8z" />}
      {kind === 'measurement' && <><circle {...s} cx="10" cy="11" r="6" /><path {...s} d="M10 11l2.6-2.6M10 3v2" /></>}
      {kind === 'note' && <><path {...s} d="M5 3h7l3 3v11H5z" /><path {...s} d="M8 9h5M8 12h5" /></>}
    </svg>
  )
}

/** Readable measurement pieces, e.g. ["Притисок 135/85 mmHg", "Пулс 72/мин"]. */
export function measurementParts(m: Measurements | null | undefined): string[] {
  if (!m) return []
  const out: string[] = []
  if (m.systolic != null && m.diastolic != null) out.push(`Притисок ${m.systolic}/${m.diastolic} mmHg`)
  else if (m.systolic != null) out.push(`Систолен притисок ${m.systolic} mmHg`)
  if (m.pulse != null) out.push(`Пулс ${m.pulse}/мин`)
  if (m.weightKg != null) out.push(`Тежина ${fmtNum(m.weightKg)} kg`)
  if (m.glucoseMmol != null) out.push(`Глукоза ${fmtNum(m.glucoseMmol)} mmol/L`)
  return out
}

/** Segmented control for the entry kind (radio group semantics). */
export function KindPicker({ value, onChange, compact = false }: { value: JournalKind; onChange: (k: JournalKind) => void; compact?: boolean }) {
  return (
    <div role="radiogroup" aria-label="Вид на запис" className={`grid ${compact ? 'grid-cols-4' : 'grid-cols-2 sm:grid-cols-4'} gap-0.5 rounded-[var(--radius-control)] bg-paper p-0.5 ring-1 ring-rule`}>
      {KINDS.map(k => (
        <button key={k.kind} type="button" role="radio" aria-checked={value === k.kind} onClick={() => onChange(k.kind)}
          className={`flex min-h-11 items-center justify-center gap-1.5 rounded-[var(--radius-control)] ${compact ? 'text-xs' : 'text-sm'} ${value === k.kind ? 'bg-sheet font-medium text-stamp shadow-[0_0_0_1px_var(--color-rule)]' : 'text-ink-soft hover:text-ink'}`}>
          {!compact && <KindIcon kind={k.kind} className="size-4 max-sm:hidden" />}
          {k.label}
        </button>
      ))}
    </div>
  )
}
