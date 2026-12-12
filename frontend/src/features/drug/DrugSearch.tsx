import { useEffect, useId, useRef, useState, type FormEvent, type KeyboardEvent } from 'react'
import { api } from '../../api/client'
import type { DrugCheckResult } from '../../api/types'
import { Button } from '../../components/shared/Button'
import { Spinner } from '../../components/shared/Spinner'
import { DrugCheckCard } from './DrugCheckCard'

type Suggestion = { id: string; brand: string; form: string }

/** "Провери лек": autocomplete over the medication base, then the deterministic check. */
export function DrugSearch() {
  const [q, setQ] = useState('')
  const [items, setItems] = useState<Suggestion[]>([])
  const [openList, setOpenList] = useState(false)
  const [active, setActive] = useState(-1)
  const [result, setResult] = useState<DrugCheckResult | null>(null)
  const [checking, setChecking] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const listId = useId()
  const skipNext = useRef(false)

  useEffect(() => {
    if (skipNext.current) { skipNext.current = false; return }
    const term = q.trim()
    if (term.length < 2) { setItems([]); return }
    let alive = true
    const t = setTimeout(() => {
      api.searchMedications(term)
        .then(r => { if (alive) { setItems(r.slice(0, 8)); setActive(-1) } })
        .catch(() => { if (alive) setItems([]) })
    }, 180)
    return () => { alive = false; clearTimeout(t) }
  }, [q])

  const check = async (query: string) => {
    const term = query.trim()
    if (!term || checking) return
    setOpenList(false); setChecking(true); setError(null); setResult(null)
    try { setResult(await api.checkMedication(term)) }
    catch { setError('Проверете ја врската и обидете се повторно.') }
    finally { setChecking(false) }
  }
  const choose = (s: Suggestion) => { skipNext.current = true; setQ(s.brand); void check(s.brand) }

  const onKey = (e: KeyboardEvent<HTMLInputElement>) => {
    if (!openList || !items.length) return
    if (e.key === 'ArrowDown') { e.preventDefault(); setActive(i => (i + 1) % items.length) }
    else if (e.key === 'ArrowUp') { e.preventDefault(); setActive(i => (i <= 0 ? items.length - 1 : i - 1)) }
    else if (e.key === 'Escape') setOpenList(false)
    // Enter on a partial name ("Оспа") takes the top suggestion instead of checking an unknown string.
    else if (e.key === 'Enter') { e.preventDefault(); choose(items[Math.max(active, 0)]) }
  }
  const onSubmit = (e: FormEvent) => { e.preventDefault(); void check(q) }

  return (
    <div>
      <form onSubmit={onSubmit} className="flex gap-2" role="search">
        <div className="relative min-w-0 flex-1">
          <label htmlFor={`${listId}-in`} className="sr-only">Име на лекот</label>
          <input
            id={`${listId}-in`}
            value={q}
            onChange={e => { setQ(e.target.value); setOpenList(true) }}
            onKeyDown={onKey}
            onBlur={() => setTimeout(() => setOpenList(false), 120)}
            placeholder="На пример: Бруфен, Аспирин, Панадол"
            role="combobox"
            aria-expanded={openList && items.length > 0}
            aria-controls={listId}
            aria-autocomplete="list"
            aria-activedescendant={active >= 0 ? `${listId}-${active}` : undefined}
            autoComplete="off"
            className="h-11 w-full rounded-[var(--radius-control)] border border-rule bg-sheet px-3 text-base text-ink placeholder:text-ink-soft/80 focus:border-stamp focus:outline-none focus-visible:outline-2"
          />
          {openList && items.length > 0 && (
            <ul id={listId} role="listbox" className="absolute inset-x-0 top-full z-20 mt-1 overflow-hidden rounded-[var(--radius-control)] border border-rule bg-sheet py-1 shadow-[0_8px_24px_rgb(24_33_58/0.12)]">
              {items.map((s, i) => (
                <li key={s.id} id={`${listId}-${i}`} role="option" aria-selected={i === active}
                  onMouseDown={e => { e.preventDefault(); choose(s) }}
                  className={`cursor-pointer px-3 py-2 text-sm ${i === active ? 'bg-stamp-wash' : 'hover:bg-paper'}`}>
                  <span className="font-medium text-ink">{s.brand}</span> <span className="text-ink-soft">{s.form}</span>
                </li>
              ))}
            </ul>
          )}
        </div>
        <Button type="submit" variant="primary" disabled={checking || !q.trim()}>Провери</Button>
      </form>
      <div className="mt-4" aria-live="polite">
        {checking && <Spinner className="text-sm text-ink-soft" label="Го проверувам лекот со вашата терапија и дијагнози…" />}
        {error && (
          <div role="alert" className="rounded-[var(--radius-control)] border border-rule bg-paper px-4 py-3 text-sm">
            <p className="font-semibold text-ink">Проверката е недостапна</p>
            <p className="mt-0.5 text-ink-soft">{error}</p>
          </div>
        )}
        {result && !checking && <DrugCheckCard result={result} />}
      </div>
    </div>
  )
}
