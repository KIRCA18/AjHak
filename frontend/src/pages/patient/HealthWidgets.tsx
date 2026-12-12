import { useId, type ComponentType } from 'react'
import { Link, useLocation } from 'react-router-dom'
import { GlucoseCompact } from '../../features/glucose/GlucosePanel'
import { VitalsWidget } from './VitalsWidget'

function GlucoseWidget() {
  const id = useId()
  const { search } = useLocation()
  return (
    <section aria-labelledby={`${id}-glucose`} className="rounded-[var(--radius-sheet)] bg-paper py-3">
      <div className="mb-3 flex items-center justify-between gap-2 px-3">
        <h2 id={`${id}-glucose`} className="text-sm font-semibold text-ink">Глукоза</h2>
        <Link to={{ pathname: '/uredi', search }} className="flex min-h-8 items-center text-xs font-medium text-stamp hover:underline">Уреди</Link>
      </div>
      <GlucoseCompact />
    </section>
  )
}

export interface HealthWidgetDefinition {
  id: string
  Component: ComponentType
}

/** Sidebar widget order and contents. Add another entry here to include a new metric. */
export const HEALTH_WIDGETS: readonly HealthWidgetDefinition[] = [
  { id: 'glucose', Component: GlucoseWidget },
  { id: 'pulse', Component: () => <VitalsWidget kind="pulse" /> },
  { id: 'pressure', Component: () => <VitalsWidget kind="pressure" /> },
]
