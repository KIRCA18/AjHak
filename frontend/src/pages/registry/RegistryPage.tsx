import { Suspense, lazy, useDeferredValue, useEffect, useMemo, useState, type ReactNode } from 'react'
import { ErrorBoundary } from '../../components/shared/ErrorBoundary'
import { Spinner } from '../../components/shared/Spinner'
import { formatDate } from '../../components/shared/Stamp'
import type { Pick } from '../../features/registry/RegistryGraph3D'
import {
  ISSUE_OPTIONS, ISSUE_WORD, NO_FILTERS, isActive, loadRegistry, matchDrugs, priceText,
  type Filters, type Registry, type RegistryDrug,
} from '../../features/registry/registryModel'
import { RegistryHeader } from './RegistryHeader'

const RegistryGraph3D = lazy(() => import('../../features/registry/RegistryGraph3D'))
const PAGE = 60

const field = 'h-10 rounded-[var(--radius-control)] border border-rule bg-sheet px-3 text-sm text-ink focus:border-stamp focus:outline-none'
const linkBtn = 'text-sm font-medium text-stamp underline-offset-4 hover:underline'

function FilterRow({ reg, f, set, count }: { reg: Registry; f: Filters; set: (p: Partial<Filters>) => void; count: number }) {
  const [more, setMore] = useState(f.issue !== 'all' || f.positive || f.originator)
  return (
    <div className="flex flex-wrap items-center gap-2 px-4 py-3 md:px-6" role="search">
      <label htmlFor="reg-q" className="sr-only">Барај лек</label>
      <input id="reg-q" value={f.q} onChange={e => set({ q: e.target.value })} placeholder="Име, супстанција или ATC код"
        autoComplete="off" className={`${field} w-full min-w-0 sm:w-72`} />
      <label htmlFor="reg-group" className="sr-only">ATC група</label>
      <select id="reg-group" value={f.group ?? ''} onChange={e => set({ group: e.target.value || null })} className={`${field} max-sm:flex-1 sm:w-64`}>
        <option value="">Сите групи</option>
        {reg.groups.map(g => <option key={g.code} value={g.code}>{g.name}</option>)}
      </select>
      {!more && <button type="button" onClick={() => setMore(true)} className={`${linkBtn} px-1`}>Повеќе филтри</button>}
      {more && (
        <>
          <label htmlFor="reg-issue" className="sr-only">Начин на издавање</label>
          <select id="reg-issue" value={f.issue} onChange={e => set({ issue: e.target.value as Filters['issue'] })} className={field}>
            {ISSUE_OPTIONS.map(o => <option key={o.value} value={o.value}>{o.label}</option>)}
          </select>
          <label className="flex h-10 items-center gap-2 px-1 text-sm text-ink">
            <input type="checkbox" checked={f.positive} onChange={e => set({ positive: e.target.checked })} className="size-4 accent-[var(--color-stamp)]" />
            Позитивна листа
          </label>
          <label className="flex h-10 items-center gap-2 px-1 text-sm text-ink">
            <input type="checkbox" checked={f.originator} onChange={e => set({ originator: e.target.checked })} className="size-4 accent-[var(--color-stamp)]" />
            Оригинален лек
          </label>
        </>
      )}
      <p className="ml-auto text-sm text-ink-soft tabular" aria-live="polite">
        {count} {count === 1 ? 'лек' : 'лекови'}
      </p>
      {isActive(f) && <button type="button" onClick={() => set(NO_FILTERS)} className={linkBtn}>Исчисти</button>}
    </div>
  )
}

function Row({ label, children }: { label: string; children: ReactNode }) {
  return (
    <div>
      <dt className="text-xs text-ink-soft">{label}</dt>
      <dd className="text-sm text-ink">{children}</dd>
    </div>
  )
}

function DrugDetail({ reg, d, onSubstance }: { reg: Registry; d: RegistryDrug; onSubstance: () => void }) {
  const group = reg.groups.find(g => g.code === d.group)?.name
  const price = priceText(d.price)
  return (
    <article className="space-y-4">
      <header>
        <h2 className="text-xl font-semibold leading-tight text-ink">{d.name}</h2>
        <button type="button" onClick={onSubstance} className={`${linkBtn} mt-1 text-left`}>{reg.substances[d.sub]?.name}</button>
      </header>
      <dl className="space-y-3">
        <Row label="Група">{group}, <span className="tabular">{d.atc}</span></Row>
        <Row label="Облик и јачина">{d.forms.join(', ')}{d.strengths.length ? `; ${d.strengths.join(', ')}` : ''}</Row>
        <Row label="Издавање">{d.issue.map(i => ISSUE_WORD[i]).join(', ')}</Row>
        {price && <Row label="Цена на мало"><span className="tabular">{price}</span></Row>}
        {(d.positive || d.originator) && (
          <Row label="Статус">{[d.positive && 'На позитивна листа на Фондот', d.originator && 'Оригинален лек'].filter(Boolean).join(', ')}</Row>
        )}
        <Row label="Производител"><span title={d.holder ? `Носител на одобрение: ${d.holder}` : undefined}>{d.maker}</span></Row>
      </dl>
    </article>
  )
}

function DrugList({ reg, ids, onPick, title }: { reg: Registry; ids: number[]; onPick: (i: number) => void; title?: string }) {
  const [shown, setShown] = useState(PAGE)
  useEffect(() => setShown(PAGE), [ids])
  const sorted = useMemo(() => [...ids].sort((a, b) => reg.drugs[a].name.localeCompare(reg.drugs[b].name, 'mk')), [ids, reg])
  if (!ids.length) return <p className="text-sm text-ink-soft">Нема лек што одговара на филтрите.</p>
  return (
    <div>
      {title && <h2 className="mb-2 text-base font-semibold text-ink">{title}</h2>}
      <ul className="-mx-2">
        {sorted.slice(0, shown).map(i => {
          const d = reg.drugs[i]
          return (
            <li key={i}>
              <button type="button" onClick={() => onPick(i)} className="w-full rounded-[var(--radius-control)] px-2 py-1.5 text-left hover:bg-stamp-wash">
                <span className="block text-sm font-medium text-ink">{d.name}</span>
                <span className="block truncate text-xs text-ink-soft">{reg.substances[d.sub]?.name}</span>
              </button>
            </li>
          )
        })}
      </ul>
      {sorted.length > shown && (
        <button type="button" onClick={() => setShown(s => s + PAGE)} className={`${linkBtn} mt-2`}>Прикажи повеќе</button>
      )}
    </div>
  )
}

function GroupList({ reg, onGroup }: { reg: Registry; onGroup: (code: string) => void }) {
  const counts = useMemo(() => {
    const m = new Map<string, number>()
    for (const d of reg.drugs) m.set(d.group, (m.get(d.group) ?? 0) + 1)
    return m
  }, [reg])
  return (
    <ul className="-mx-2">
      {reg.groups.map(g => (
        <li key={g.code}>
          <button type="button" onClick={() => onGroup(g.code)} className="flex w-full items-baseline gap-3 rounded-[var(--radius-control)] px-2 py-1.5 text-left hover:bg-stamp-wash">
            <span className="min-w-0 flex-1 text-sm text-ink">{g.name}</span>
            <span className="text-sm tabular text-ink-soft">{counts.get(g.code) ?? 0}</span>
          </button>
        </li>
      ))}
    </ul>
  )
}

/** "Регистар на лекови": every medicine registered in North Macedonia, in 3D, with a list view beside it. */
export default function RegistryPage() {
  const [reg, setReg] = useState<Registry | null>(null)
  const [error, setError] = useState(false)
  const [filters, setFilters] = useState<Filters>(NO_FILTERS)
  const [pick, setPick] = useState<Pick | null>(null)
  const deferred = useDeferredValue(filters)

  useEffect(() => { document.title = 'Регистар на лекови · Везилка' }, [])
  useEffect(() => {
    loadRegistry().then(setReg).catch(() => setError(true))
  }, [])
  useEffect(() => {
    const onKey = (e: KeyboardEvent) => { if (e.key === 'Escape') setPick(null) }
    window.addEventListener('keydown', onKey)
    return () => window.removeEventListener('keydown', onKey)
  }, [])

  const active = isActive(deferred)
  const ids = useMemo(() => (reg ? matchDrugs(reg, deferred) : []), [reg, deferred])
  const matched = useMemo(() => (active ? new Set(ids) : null), [active, ids])
  const focusKey = JSON.stringify(deferred)

  const set = (p: Partial<Filters>) => { setFilters(f => ({ ...f, ...p })); setPick(null) }
  const onPick = (p: Pick | null) => {
    if (p?.kind === 'group') { set({ group: p.key as string }); return }
    setPick(p)
  }

  const subIds = useMemo(() => {
    if (!reg || pick?.kind !== 'substance') return []
    return reg.drugs.flatMap((d, i) => (d.sub === pick.key ? [i] : []))
  }, [reg, pick])

  return (
    <div className="flex h-dvh flex-col bg-paper text-ink">
      <RegistryHeader />

      {error && (
        <div className="p-6">
          <p className="text-sm text-ink">Регистарот не можеше да се вчита.</p>
          <button type="button" onClick={() => { setError(false); loadRegistry().then(setReg).catch(() => setError(true)) }} className={`${linkBtn} mt-2`}>
            Обидете се повторно
          </button>
        </div>
      )}
      {!reg && !error && <div className="p-6"><Spinner className="text-sm text-ink-soft" label="Се вчитува регистарот…" /></div>}

      {reg && (
        <>
          <FilterRow reg={reg} f={filters} set={set} count={active ? ids.length : reg.drugs.length} />
          <div className="grid min-h-0 flex-1 grid-cols-[minmax(0,1fr)] grid-rows-[minmax(0,55fr)_minmax(0,45fr)] md:grid-cols-[minmax(0,1fr)_340px] md:grid-rows-1">
            <div className="relative min-h-0 min-w-0">
              <ErrorBoundary fallback={<p className="p-6 text-sm text-ink-soft">Овој уред не може да прикаже 3Д. Користете ја листата.</p>}>
                <Suspense fallback={<div className="p-6"><Spinner className="text-sm text-ink-soft" label="Се подготвува приказот…" /></div>}>
                  <RegistryGraph3D reg={reg} matched={matched} selected={pick} focusKey={focusKey} onPick={onPick} />
                </Suspense>
              </ErrorBoundary>
            </div>
            <aside aria-label="Листа на лекови" className="vz-scroll min-h-0 overflow-y-auto bg-sheet px-4 py-4 md:px-5">
              {pick?.kind === 'drug' && (
                <>
                  <button type="button" onClick={() => setPick(null)} className={`${linkBtn} mb-3`}>Назад кон листата</button>
                  <DrugDetail reg={reg} d={reg.drugs[pick.key as number]} onSubstance={() => setPick({ kind: 'substance', key: reg.drugs[pick.key as number].sub })} />
                </>
              )}
              {pick?.kind === 'substance' && (
                <>
                  <button type="button" onClick={() => setPick(null)} className={`${linkBtn} mb-3`}>Назад кон листата</button>
                  <DrugList reg={reg} ids={subIds} onPick={i => setPick({ kind: 'drug', key: i })} title={reg.substances[pick.key as number]?.name} />
                </>
              )}
              {!pick && (active
                ? <DrugList reg={reg} ids={ids} onPick={i => setPick({ kind: 'drug', key: i })} />
                : <GroupList reg={reg} onGroup={code => set({ group: code })} />)}
              <p className="mt-6 text-xs text-ink-soft">
                {reg.source.title}{reg.source.latestDecision ? `, одлуки до ${formatDate(reg.source.latestDecision)}` : ''}
              </p>
            </aside>
          </div>
        </>
      )}
    </div>
  )
}
