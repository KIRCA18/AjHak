import { useId, useRef, type KeyboardEvent } from 'react'

export interface TabItem<K extends string> { key: K; label: string }

/** Accessible tab list (arrow keys move between tabs). Render the active panel yourself with `role="tabpanel"`. */
export function Tabs<K extends string>({ items, value, onChange, label, className = '' }: {
  items: TabItem<K>[]; value: K; onChange: (k: K) => void; label: string; className?: string
}) {
  const base = useId()
  const refs = useRef<(HTMLButtonElement | null)[]>([])
  const onKey = (e: KeyboardEvent, i: number) => {
    const dir = e.key === 'ArrowRight' ? 1 : e.key === 'ArrowLeft' ? -1 : 0
    if (!dir) return
    e.preventDefault()
    const next = (i + dir + items.length) % items.length
    onChange(items[next].key)
    refs.current[next]?.focus()
  }
  return (
    <div role="tablist" aria-label={label} className={`du-tabs du-tabs-box flex min-w-0 flex-wrap gap-1 bg-paper ${className}`}>
      {items.map((t, i) => {
        const selected = t.key === value
        return (
          <button
            key={t.key}
            ref={el => { refs.current[i] = el }}
            type="button"
            role="tab"
            id={`${base}-${t.key}`}
            aria-selected={selected}
            tabIndex={selected ? 0 : -1}
            onClick={() => onChange(t.key)}
            onKeyDown={e => onKey(e, i)}
            className={`du-tab h-11 min-h-11 rounded-[var(--radius-control)] px-3 py-1.5 text-sm font-medium transition-colors ${
              selected ? 'du-tab-active bg-sheet text-stamp' : 'text-ink-soft hover:bg-sheet hover:text-ink'
            }`}
          >
            {t.label}
          </button>
        )
      })}
    </div>
  )
}
