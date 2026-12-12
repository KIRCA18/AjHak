import type { Layout } from '../../components/shared/useMediaQuery'
import { TopNav } from './nav'
import { UserMenu } from './UserMenu'
import { VezilkaMark } from './VezilkaMark'

export function Header({ layout }: { layout: Layout }) {
  return (
    <header className="flex min-h-14 items-center gap-3 bg-sheet px-4 py-2 md:gap-5 md:px-6">
      <a href="/" className="flex shrink-0 items-center gap-2 rounded-[var(--radius-control)]" aria-label="Везилка Здравје, почетна">
        <VezilkaMark className="size-7" />
        <span className="text-base font-semibold text-ink md:text-lg">Везилка Здравје</span>
      </a>
      {layout !== 'mobile' && <TopNav />}
      <div className="ml-auto flex min-w-0 items-center">
        <UserMenu compact={layout !== 'desktop'} />
      </div>
    </header>
  )
}
