import type { ButtonHTMLAttributes, ReactNode } from 'react'

/** A white reading sheet with a heading row. */
export function Panel({ title, actions, children, className = '', id, meta }: {
  title: ReactNode; actions?: ReactNode; children: ReactNode; className?: string; id?: string; meta?: ReactNode
}) {
  return (
    <section aria-labelledby={id} className={`du-card min-w-0 rounded-[var(--radius-sheet)] border border-rule bg-sheet shadow-none ${className}`}>
      <header className="flex flex-wrap items-baseline gap-x-3 gap-y-1 px-5 pt-4 pb-2">
        <h2 id={id} className="text-base font-semibold">{title}</h2>
        {meta && <div className="text-xs text-ink-soft">{meta}</div>}
        {actions && <div className="ml-auto flex min-w-0 flex-wrap items-center gap-2">{actions}</div>}
      </header>
      {children}
    </section>
  )
}

type Tone = 'primary' | 'quiet' | 'danger'
const tones: Record<Tone, string> = {
  primary: 'bg-stamp text-sheet hover:bg-stamp/90 border-stamp',
  quiet: 'bg-sheet text-ink border-rule hover:bg-stamp-wash hover:border-stamp/40',
  danger: 'bg-sheet text-alarm border-alarm/50 hover:bg-alarm-wash',
}
export function Btn({ tone = 'quiet', className = '', ...rest }: ButtonHTMLAttributes<HTMLButtonElement> & { tone?: Tone }) {
  return (
    <button
      type="button"
      {...rest}
      className={`du-btn min-h-11 items-center justify-center gap-1.5 rounded-[var(--radius-control)] border px-3 py-1.5 text-sm font-medium shadow-none transition-colors disabled:cursor-not-allowed disabled:opacity-55 ${tones[tone]} ${className}`}
    />
  )
}

/** Empty / error / loading line inside a panel. */
export function Note({ children, tone = 'soft', onRetry }: { children: ReactNode; tone?: 'soft' | 'error'; onRetry?: () => void }) {
  return (
    <div role={tone === 'error' ? 'alert' : undefined} className={`flex flex-wrap items-center gap-3 px-5 py-4 text-sm ${tone === 'error' ? 'text-alarm' : 'text-ink-soft'}`}>
      <span>{children}</span>
      {onRetry && <Btn onClick={onRetry}>Обиди се повторно</Btn>}
    </div>
  )
}

/** Toggle rendered as a switch with a visible label. */
export function Toggle({ checked, onChange, label }: { checked: boolean; onChange: (v: boolean) => void; label: string }) {
  return (
    <button
      type="button"
      role="switch"
      aria-checked={checked}
      onClick={() => onChange(!checked)}
      className="inline-flex min-h-11 items-center gap-2 rounded-[var(--radius-control)] px-2 py-1 text-sm text-ink-soft hover:text-ink"
    >
      <span className={`relative h-4 w-7 rounded-full border transition-colors ${checked ? 'border-stamp bg-stamp' : 'border-rule bg-paper'}`}>
        <span className={`absolute top-[1px] h-3 w-3 rounded-full transition-transform ${checked ? 'translate-x-[13px] bg-sheet' : 'translate-x-[1px] bg-ink-soft'}`} />
      </span>
      {label}
    </button>
  )
}

/** Segmented tabs: one row of buttons, the active one filled. Pass `count` for a small number after the label. */
export function Tabs<T extends string>({ value, onChange, items, label, size = 'md' }: {
  value: T; onChange: (v: T) => void; items: { id: T; label: string; count?: number }[]; label: string; size?: 'sm' | 'md'
}) {
  return (
    <div role="tablist" aria-label={label} className="inline-flex max-w-full flex-wrap gap-1 rounded-[var(--radius-control)] border border-rule bg-paper p-1">
      {items.map(it => {
        const on = it.id === value
        return (
          <button
            key={it.id}
            type="button"
            role="tab"
            aria-selected={on}
            onClick={() => onChange(it.id)}
            className={`inline-flex items-center gap-1.5 rounded-[var(--radius-control)] px-3 font-medium transition-colors ${size === 'sm' ? 'min-h-9 text-xs' : 'min-h-10 text-sm'} ${on ? 'bg-sheet text-stamp shadow-[0_0_0_1px_var(--color-rule)]' : 'text-ink-soft hover:text-ink'}`}
          >
            {it.label}
            {it.count !== undefined && <span className={`tabular rounded-full px-1.5 text-xs ${on ? 'bg-stamp-wash' : 'bg-sheet'}`}>{it.count}</span>}
          </button>
        )
      })}
    </div>
  )
}

/** A small titled group inside a panel. */
export function Group({ title, children, className = '' }: { title: ReactNode; children: ReactNode; className?: string }) {
  return (
    <div className={`min-w-0 ${className}`}>
      <h3 className="text-xs font-semibold tracking-wide text-ink-soft">{title}</h3>
      <div className="mt-1.5">{children}</div>
    </div>
  )
}
