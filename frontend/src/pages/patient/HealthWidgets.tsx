import type { ComponentType } from 'react'
import { GlucoseCompact } from '../../features/glucose/GlucosePanel'
import { HealthWidgetFrame } from './HealthWidgetFrame'
import { VitalsWidget } from './VitalsWidget'

function GlucoseWidget() {
  return (
    <HealthWidgetFrame metric="glucose" title="Глукоза">
      <GlucoseCompact />
    </HealthWidgetFrame>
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
