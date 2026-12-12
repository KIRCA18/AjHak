import type { Layout } from '../../components/shared/useMediaQuery'
import { TopNav } from './nav'
import { UserMenu } from './UserMenu'
import { VezilkaMark } from './VezilkaMark'

export function Header({ layout }: { layout: Layout }) {
  return (
    <header className="flex min-h-14 shrink-0 flex-wrap items-center gap-x-3 gap-y-2 bg-sheet px-3 py-2 pt-[max(0.5rem,env(safe-area-inset-top))] md:gap-x-5 md:px-6">
      <a href="/" className="flex shrink-0 items-center gap-2 rounded-[var(--radius-control)]" aria-label="Везилка Здравје, почетна">
        <VezilkaMark className="size-6 shrink-0 sm:size-7" />
        <span className="text-sm font-semibold text-ink sm:text-base md:text-lg">Везилка Здравје</span>
      </a>
      {layout !== 'mobile' && <TopNav />}
      <div className="ml-auto flex min-w-0 items-center">
        <UserMenu compact={layout !== 'desktop'} />
      </div>
    </header>
  )
}
