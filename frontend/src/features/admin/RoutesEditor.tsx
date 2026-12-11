import { useState } from 'react'
import { api } from '../../api/client'
import type { ProviderStatus, RouteKey, RoutesConfig } from '../../api/types'
import { errorText } from '../../pages/doctor/lib/format'
import type { Notify } from '../simulator/Toasts'

const ROUTES: { key: RouteKey; label: string }[] = [
  { key: 'chat', label: 'Разговор' },
  { key: 'baseline', label: 'Општ модел (споредба)' },
  { key: 'intent', label: 'Препознавање намера' },
  { key: 'brief', label: 'Извештаи за лекарот' },
  { key: 'insight', label: 'Совети за глукоза' },
  { key: 'ocr', label: 'Читање документи' },
]

export function RoutesEditor({ config, providers, onChange, notify }: {
  config: RoutesConfig; providers: ProviderStatus[]; onChange: (c: RoutesConfig) => void; notify: Notify
}) {
  const [busy, setBusy] = useState(false)
  const [adding, setAdding] = useState('')

  const save = async (patch: Parameters<typeof api.admin.setRoutes>[0], done: string) => {
    setBusy(true)
    try { onChange(await api.admin.setRoutes(patch)); notify(done) } catch (e) { notify(errorText(e), 'error') } finally { setBusy(false) }
  }

  const optionsFor = (key: RouteKey) => {
    const kinds: ProviderStatus['kind'][] = key === 'ocr' ? ['ocr', 'llm'] : ['llm']
    const names = providers.filter(p => kinds.includes(p.kind)).map(p => p.name)
    const current = config.routes[key]
    return current && !names.includes(current) ? [current, ...names] : names
  }

  const chain = config.fallbackChain
  const move = (i: number, dir: -1 | 1) => {
    const next = [...chain]
    ;[next[i], next[i + dir]] = [next[i + dir], next[i]]
    void save({ fallbackChain: next }, 'Редоследот на резервните модели е зачуван.')
  }
  const remove = (i: number) => void save({ fallbackChain: chain.filter((_, j) => j !== i) }, 'Моделот е отстранет од резервите.')
  const candidates = providers.filter(p => p.kind === 'llm' && !chain.includes(p.name)).map(p => p.name)

  return (
    <div className="grid gap-5">
      <div>
        <h4 className="text-sm font-semibold">Кој модел што работи</h4>
        <p className="text-xs text-ink-soft">Промената важи веднаш, без рестарт.</p>
        <div className="mt-2 grid gap-1.5">
          {ROUTES.map(r => (
            <label key={r.key} className="grid grid-cols-[1fr_9.5rem] items-center gap-2 text-sm">
              <span>{r.label}</span>
              <select
                value={config.routes[r.key] ?? ''}
                disabled={busy}
                onChange={e => save({ routes: { [r.key]: e.target.value } as RoutesConfig['routes'] }, `${r.label}: сега користи ${e.target.value}.`)}
                className="rounded-[var(--radius-control)] border border-rule bg-sheet px-2 py-1 text-sm"
              >
                {optionsFor(r.key).map(n => <option key={n} value={n}>{n}</option>)}
              </select>
            </label>
          ))}
        </div>
      </div>

      <div>
        <h4 className="text-sm font-semibold">Резервни модели, по редослед</h4>
        <p className="text-xs text-ink-soft">Ако избраниот модел не одговори, се пробуваат овие, па зачуваните одговори.</p>
        {chain.length === 0 && <p className="mt-2 text-sm text-ink-soft">Нема резервни модели.</p>}
        <ol className="mt-2 grid gap-1">
          {chain.map((name, i) => (
            <li key={name} className="flex items-center gap-2 rounded-[var(--radius-control)] border border-rule bg-sheet px-2 py-1 text-sm">
              <span className="tabular w-5 text-ink-soft">{i + 1}.</span>
              <span className="flex-1 font-medium">{name}</span>
              <button type="button" disabled={busy || i === 0} onClick={() => move(i, -1)} aria-label={`Помести ${name} нагоре`}
                className="rounded px-1.5 hover:bg-stamp-wash disabled:opacity-30">↑</button>
              <button type="button" disabled={busy || i === chain.length - 1} onClick={() => move(i, 1)} aria-label={`Помести ${name} надолу`}
                className="rounded px-1.5 hover:bg-stamp-wash disabled:opacity-30">↓</button>
              <button type="button" disabled={busy} onClick={() => remove(i)} aria-label={`Отстрани ${name}`}
                className="rounded px-1.5 text-ink-soft hover:bg-alarm-wash hover:text-alarm">✕</button>
            </li>
          ))}
        </ol>
        {candidates.length > 0 && (
          <div className="mt-2 flex gap-2">
            <label htmlFor="chain-add" className="sr-only">Додај резервен модел</label>
            <select id="chain-add" value={adding} onChange={e => setAdding(e.target.value)}
              className="flex-1 rounded-[var(--radius-control)] border border-rule bg-sheet px-2 py-1 text-sm">
              <option value="">Избери модел…</option>
              {candidates.map(n => <option key={n} value={n}>{n}</option>)}
            </select>
            <button type="button" disabled={!adding || busy}
              onClick={() => { void save({ fallbackChain: [...chain, adding] }, `${adding} е додаден на крајот.`); setAdding('') }}
              className="rounded-[var(--radius-control)] border border-rule bg-sheet px-3 py-1 text-sm hover:bg-stamp-wash disabled:opacity-50">
              Додај
            </button>
          </div>
        )}
      </div>
    </div>
  )
}
