import type { Layout } from '../../components/shared/useMediaQuery'
import { TopNav } from './nav'
import { UserMenu } from './UserMenu'
import { VezilkaMark } from './VezilkaMark'

export function Header({ layout }: { layout: Layout }) {
  const desktop = layout === 'desktop'
  return (
    <header className={desktop ? 'grid h-20 shrink-0 grid-cols-[232px_minmax(0,1fr)_auto] items-center bg-sheet' : 'flex min-h-16 shrink-0 flex-wrap items-center gap-x-3 gap-y-2 bg-sheet px-4 py-3 pt-[max(0.75rem,env(safe-area-inset-top))] md:px-6'}>
      <a href="/" className={`flex shrink-0 items-center gap-2.5 ${desktop ? 'h-full bg-ink px-5 text-sheet' : 'rounded-[var(--radius-control)] text-ink'}`} aria-label="Везилка Здравје, почетна">
        <span className={desktop ? 'flex size-10 shrink-0 items-center justify-center rounded-[var(--radius-control)] bg-sheet p-1.5' : 'flex size-7 shrink-0 items-center justify-center'}><VezilkaMark className="size-7" /></span>
        <span className="text-sm font-semibold tracking-tight sm:text-base">Везилка Здравје</span>
      </a>
      {layout !== 'mobile' && <TopNav desktop={desktop} />}
      <div className={`ml-auto flex min-w-0 items-center ${desktop ? 'pr-5' : ''}`}>
        <UserMenu compact={layout !== 'desktop'} />
      </div>
    </header>
  )
}
