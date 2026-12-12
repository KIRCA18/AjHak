import type { ComponentType } from 'react'
import { GlucoseCompact } from '../../features/glucose/GlucosePanel'
import { useDeviceVitals, usePressureReadings } from './DeviceVitalsContext'
import { HealthWidgetFrame } from './HealthWidgetFrame'
import { VitalsWidget } from './VitalsWidget'

function GlucoseWidget() {
  return (
    <HealthWidgetFrame metric="glucose" title="Глукоза">
      <GlucoseCompact />
    </HealthWidgetFrame>
  )
}

function PulseWidget() {
  const { pulse } = useDeviceVitals()
  return <VitalsWidget kind="pulse" readings={pulse.readings} paused={!pulse.running} />
}

/** Blood pressure comes from cuff measurements in the journal, not from a continuous feed. */
function PressureWidget() {
  return <VitalsWidget kind="pressure" readings={usePressureReadings()} />
}

export interface HealthWidgetDefinition {
  id: string
  Component: ComponentType
}

/** Sidebar widget order and contents. Add another entry here to include a new metric. */
export const HEALTH_WIDGETS: readonly HealthWidgetDefinition[] = [
  { id: 'glucose', Component: GlucoseWidget },
  { id: 'pulse', Component: PulseWidget },
  { id: 'pressure', Component: PressureWidget },
]
