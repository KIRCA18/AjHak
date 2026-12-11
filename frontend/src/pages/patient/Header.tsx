import { useLiveConnected } from '../../lib/useLive'
import type { Layout } from '../../components/shared/useMediaQuery'
import { usePatientData } from '../../features/records/PatientDataContext'
import { TopNav } from './nav'
import { VezilkaMark } from './VezilkaMark'

function LiveDot() {
  const ok = useLiveConnected()
  return (
    <span className="flex items-center gap-1.5 text-xs text-ink-soft" role="status" title={ok ? 'Податоците стигнуваат во живо' : 'Се поврзува со серверот'}>
      <span className={`size-2 rounded-full ${ok ? 'bg-ok' : 'border border-ink-soft'}`} aria-hidden="true" />
      <span className="max-sm:sr-only">{ok ? 'Во живо' : 'Се поврзува…'}</span>
    </span>
  )
}

export function Header({ layout }: { layout: Layout }) {
  const { profile } = usePatientData()
  return (
    <header className="flex min-h-14 items-center gap-3 border-b border-rule bg-sheet px-4 py-2 md:gap-5 md:px-6">
      <a href="/" className="flex shrink-0 items-center gap-2 rounded-[var(--radius-control)]" aria-label="Везилка Здравје, почетна">
        <VezilkaMark className="size-7" />
        <span className="text-base font-semibold text-ink md:text-lg">Везилка Здравје</span>
      </a>
      {layout !== 'mobile' && <TopNav />}
      <div className="ml-auto flex min-w-0 items-center gap-3 md:gap-4">
        <div className="min-w-0 text-right leading-tight">
          {profile
            ? <p className="truncate text-sm font-medium text-ink">{layout === 'mobile' ? profile.fullName.split(' ')[0] : profile.fullName}, <span className="tabular">{profile.age}</span> год.</p>
            : <p className="text-sm text-ink-soft">&nbsp;</p>}
          <p className="text-[0.75rem] leading-tight text-ink-soft sm:truncate">{layout === 'mobile' ? 'Мое Здравје (синтетички)' : 'Податоци: Мое Здравје (синтетички)'}</p>
        </div>
        <LiveDot />
      </div>
    </header>
  )
}
