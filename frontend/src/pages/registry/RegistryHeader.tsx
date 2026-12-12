import { Link, NavLink } from 'react-router-dom'
import { VezilkaMark } from '../patient/VezilkaMark'

const TABS = [
  { to: '/lekovi', label: 'Сите лекови' },
  { to: '/lekovi/interakcii', label: 'Интеракции' },
]

/** Header of the register pages: two views, and the way back to the app. */
export function RegistryHeader() {
  return (
    <header className="flex min-h-14 items-center gap-3 bg-sheet px-4 py-2 md:gap-5 md:px-6">
      <Link to="/" className="flex shrink-0 items-center rounded-[var(--radius-control)]" aria-label="Везилка Здравје, почетна">
        <VezilkaMark className="size-7" />
      </Link>
      <nav aria-label="Регистар на лекови" className="flex gap-1">
        {TABS.map(t => (
          <NavLink key={t.to} to={t.to} end
            className={({ isActive }) => `rounded-[var(--radius-control)] px-3 py-2 text-sm ${isActive ? 'bg-stamp-wash font-medium text-stamp' : 'text-ink-soft hover:text-ink'}`}>
            {t.label}
          </NavLink>
        ))}
      </nav>
      <Link to="/terapija" className="ml-auto text-sm font-medium text-stamp underline-offset-4 hover:underline">Назад</Link>
    </header>
  )
}
