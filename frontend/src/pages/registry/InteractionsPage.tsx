import { Suspense, lazy, useDeferredValue, useEffect, useMemo, useState } from 'react'
import { ErrorBoundary } from '../../components/shared/ErrorBoundary'
import { Spinner } from '../../components/shared/Spinner'
import {
  SEVERITY_WORD, buildModel, loadInteractions, rulesForInn, rulesForSide, search, shortName,
  type Focus, type Model, type Rule, type Side,
} from '../../features/registry/interactionModel'
import { loadRegistry, type Registry } from '../../features/registry/registryModel'
import { RegistryHeader } from './RegistryHeader'

const InteractionGraph3D = lazy(() => import('../../features/registry/InteractionGraph3D'))

const linkBtn = 'text-sm font-medium text-stamp underline-offset-4 hover:underline'
const rowBtn = 'w-full rounded-[var(--radius-control)] px-2 py-1.5 text-left hover:bg-stamp-wash'

function Severity({ r }: { r: Rule }) {
  return <span className={`shrink-0 text-xs ${r.severity === 'low' ? 'text-ink-soft' : 'font-medium text-caution'}`}>{SEVERITY_WORD[r.severity]}</span>
}

function InnButtons({ inns, onInn }: { inns: string[]; onInn: (inn: string) => void }) {
  return (
    <ul className="flex flex-wrap gap-1.5">
      {inns.map(inn => (
        <li key={inn}>
          <button type="button" onClick={() => onInn(inn)} className="rounded-[var(--radius-stamp)] bg-paper px-2 py-0.5 text-sm text-ink hover:bg-stamp-wash hover:text-stamp">{inn}</button>
        </li>
      ))}
    </ul>
  )
}

function RuleList({ m, onRule }: { m: Model; onRule: (id: string) => void }) {
  return (
    <ul className="-mx-2">
      {m.ix.rules.map(r => (
        <li key={r.id}>
          <button type="button" onClick={() => onRule(r.id)} className={rowBtn}>
            <span className="flex items-baseline gap-3">
              <span className="min-w-0 flex-1 text-sm font-medium text-ink">
                {shortName(m.sideById.get(r.a)!.name)} и {shortName(m.sideById.get(r.b)!.name)}
              </span>
              <Severity r={r} />
            </span>
            <span className="block text-xs text-ink-soft">{r.title}</span>
          </button>
        </li>
      ))}
    </ul>
  )
}

function RuleDetail({ m, r, onInn }: { m: Model; r: Rule; onInn: (inn: string) => void }) {
  const a = m.sideById.get(r.a)!, b = m.sideById.get(r.b)!
  return (
    <article className="space-y-4">
      <header>
        <h2 className="text-xl font-semibold leading-tight text-ink">{shortName(a.name)} и {shortName(b.name)}</h2>
        <p className="mt-1 flex items-baseline gap-2"><Severity r={r} /><span className="text-sm text-ink">{r.title}</span></p>
      </header>
      <p className="text-sm leading-relaxed text-ink">{r.explanation}</p>
      {r.leafletQuote && (
        <p className="font-serif text-sm leading-relaxed text-ink-soft">Од упатството, {r.leafletSection}: „{r.leafletQuote}“</p>
      )}
      {[a, b].map(s => (
        <section key={s.id}>
          <h3 className="mb-1.5 text-sm font-semibold text-ink">{s.name}</h3>
          <InnButtons inns={s.inns} onInn={onInn} />
        </section>
      ))}
    </article>
  )
}

function Reacts({ items, onRule }: { items: { rule: Rule; partner: Side }[]; onRule: (id: string) => void }) {
  if (!items.length) return <p className="text-sm text-ink-soft">Нема курирано правило за интеракција.</p>
  return (
    <ul className="-mx-2">
      {items.map(({ rule, partner }) => (
        <li key={rule.id}>
          <button type="button" onClick={() => onRule(rule.id)} className={rowBtn}>
            <span className="flex items-baseline gap-3">
              <span className="min-w-0 flex-1 text-sm font-medium text-ink">{shortName(partner.name)}</span>
              <Severity r={rule} />
            </span>
            <span className="block text-xs text-ink-soft">{rule.title}</span>
            {partner.inns.length > 1 && <span className="mt-0.5 block text-xs text-ink-soft">{partner.inns.join(', ')}</span>}
          </button>
        </li>
      ))}
    </ul>
  )
}

function InnDetail({ m, reg, inn, onRule, onDrug }: { m: Model; reg: Registry; inn: string; onRule: (id: string) => void; onDrug: (d: number) => void }) {
  const [all, setAll] = useState(false)
  const drugs = useMemo(() => [...(m.ix.inns[inn]?.drugs ?? [])].sort((a, b) => reg.drugs[a].name.localeCompare(reg.drugs[b].name, 'mk')), [m, reg, inn])
  const groups = (m.sidesOfInn.get(inn) ?? []).filter(s => s.kind === 'class').map(s => shortName(s.name))
  return (
    <article className="space-y-5">
      <header>
        <h2 className="text-xl font-semibold leading-tight text-ink">{inn}</h2>
        {groups.length > 0 && <p className="text-sm text-ink-soft">{groups.join(', ')}</p>}
      </header>
      <section>
        <h3 className="mb-1 text-sm font-semibold text-ink">Реагира со</h3>
        <Reacts items={rulesForInn(m, inn)} onRule={onRule} />
      </section>
      <section>
        <h3 className="mb-1 text-sm font-semibold text-ink">Лекови со {inn} <span className="font-normal text-ink-soft tabular">({drugs.length})</span></h3>
        <ul className="-mx-2">
          {(all ? drugs : drugs.slice(0, 12)).map(d => (
            <li key={d}><button type="button" onClick={() => onDrug(d)} className={`${rowBtn} text-sm text-ink`}>{reg.drugs[d].name}</button></li>
          ))}
        </ul>
        {drugs.length > 12 && !all && <button type="button" onClick={() => setAll(true)} className={`${linkBtn} mt-1`}>Прикажи ги сите</button>}
      </section>
    </article>
  )
}

function SideDetail({ m, s, onRule, onInn }: { m: Model; s: Side; onRule: (id: string) => void; onInn: (inn: string) => void }) {
  return (
    <article className="space-y-5">
      <h2 className="text-xl font-semibold leading-tight text-ink">{s.name}</h2>
      <section>
        <h3 className="mb-1 text-sm font-semibold text-ink">Реагира со</h3>
        <Reacts items={rulesForSide(m, s.id)} onRule={onRule} />
      </section>
      <section>
        <h3 className="mb-1.5 text-sm font-semibold text-ink">Супстанции во групата</h3>
        <InnButtons inns={s.inns} onInn={onInn} />
      </section>
    </article>
  )
}

/** "Интеракции": which drug groups and substances react with each other, with the brands that carry them. */
export default function InteractionsPage() {
  const [reg, setReg] = useState<Registry | null>(null)
  const [m, setM] = useState<Model | null>(null)
  const [error, setError] = useState(false)
  const [q, setQ] = useState('')
  const [focus, setFocus] = useState<Focus>(null)
  const dq = useDeferredValue(q)

  const load = () => {
    setError(false)
    Promise.all([loadRegistry(), loadInteractions()])
      .then(([r, ix]) => { setReg(r); setM(buildModel(ix)) })
      .catch(() => setError(true))
  }
  useEffect(() => { document.title = 'Интеракции · Везилка'; load() }, [])
  useEffect(() => {
    const onKey = (e: KeyboardEvent) => { if (e.key === 'Escape') setFocus(null) }
    window.addEventListener('keydown', onKey)
    return () => window.removeEventListener('keydown', onKey)
  }, [])

  const results = useMemo(() => (m && reg ? search(m, reg, dq) : { inns: [], drugs: [] }), [m, reg, dq])
  const pick = (f: Focus) => setFocus(f)
  const onRule = (id: string) => pick({ kind: 'rule', id })
  const onInn = (id: string) => pick({ kind: 'inn', id })
  const onDrug = (id: number) => pick({ kind: 'drug', id })

  return (
    <div className="flex h-dvh flex-col bg-paper text-ink">
      <RegistryHeader />

      {error && (
        <div className="p-6">
          <p className="text-sm text-ink">Податоците не можеа да се вчитаат.</p>
          <button type="button" onClick={load} className={`${linkBtn} mt-2`}>Обидете се повторно</button>
        </div>
      )}
      {(!m || !reg) && !error && <div className="p-6"><Spinner className="text-sm text-ink-soft" label="Се вчитуваат интеракциите…" /></div>}

      {m && reg && (
        <>
          <div className="flex flex-wrap items-center gap-2 px-4 py-3 md:px-6" role="search">
            <label htmlFor="ix-q" className="sr-only">Барај супстанција или лек</label>
            <input id="ix-q" value={q} onChange={e => { setQ(e.target.value); setFocus(null) }} placeholder="Супстанција или име на лек"
              autoComplete="off" className="h-10 w-full min-w-0 rounded-[var(--radius-control)] border border-rule bg-sheet px-3 text-sm text-ink focus:border-stamp focus:outline-none sm:w-72" />
            {(q || focus) && <button type="button" onClick={() => { setQ(''); setFocus(null) }} className={`${linkBtn} px-1`}>Исчисти</button>}
          </div>
          <div className="grid min-h-0 flex-1 grid-cols-[minmax(0,1fr)] grid-rows-[minmax(0,55fr)_minmax(0,45fr)] md:grid-cols-[minmax(0,1fr)_360px] md:grid-rows-1">
            <div className="relative min-h-0 min-w-0">
              <ErrorBoundary fallback={<p className="p-6 text-sm text-ink-soft">Овој уред не може да прикаже 3Д. Користете ја листата.</p>}>
                <Suspense fallback={<div className="p-6"><Spinner className="text-sm text-ink-soft" label="Се подготвува приказот…" /></div>}>
                  <InteractionGraph3D m={m} reg={reg} focus={focus} onPick={pick} />
                </Suspense>
              </ErrorBoundary>
            </div>
            <aside aria-label="Интеракции" className="vz-scroll min-h-0 overflow-y-auto bg-sheet px-4 py-4 md:px-5">
              {focus && <button type="button" onClick={() => setFocus(null)} className={`${linkBtn} mb-3`}>Назад кон листата</button>}

              {focus?.kind === 'rule' && (() => { const r = m.ix.rules.find(x => x.id === focus.id); return r ? <RuleDetail m={m} r={r} onInn={onInn} /> : null })()}
              {focus?.kind === 'side' && (() => { const s = m.sideById.get(focus.id); return s ? <SideDetail m={m} s={s} onRule={onRule} onInn={onInn} /> : null })()}
              {focus?.kind === 'inn' && <InnDetail m={m} reg={reg} inn={focus.id} onRule={onRule} onDrug={onDrug} />}
              {focus?.kind === 'drug' && (
                <article className="space-y-5">
                  <h2 className="text-xl font-semibold leading-tight text-ink">{reg.drugs[focus.id].name}</h2>
                  {(m.innsOfDrug.get(focus.id) ?? []).map(inn => (
                    <section key={inn}>
                      <h3 className="mb-1 text-sm font-semibold text-ink">
                        <button type="button" onClick={() => onInn(inn)} className="hover:text-stamp">{inn}</button> реагира со
                      </h3>
                      <Reacts items={rulesForInn(m, inn)} onRule={onRule} />
                    </section>
                  ))}
                </article>
              )}

              {!focus && dq.trim() !== '' && (
                results.inns.length + results.drugs.length === 0
                  ? <p className="text-sm text-ink-soft">Нема супстанција или лек со курирана интеракција за „{dq.trim()}“.</p>
                  : (
                    <div className="space-y-4">
                      {results.inns.length > 0 && (
                        <section>
                          <h2 className="mb-1.5 text-sm font-semibold text-ink">Супстанции</h2>
                          <InnButtons inns={results.inns} onInn={onInn} />
                        </section>
                      )}
                      {results.drugs.length > 0 && (
                        <section>
                          <h2 className="mb-1 text-sm font-semibold text-ink">Лекови</h2>
                          <ul className="-mx-2">
                            {results.drugs.slice(0, 40).map(d => (
                              <li key={d}>
                                <button type="button" onClick={() => onDrug(d)} className={rowBtn}>
                                  <span className="block text-sm font-medium text-ink">{reg.drugs[d].name}</span>
                                  <span className="block truncate text-xs text-ink-soft">{reg.substances[reg.drugs[d].sub]?.name}</span>
                                </button>
                              </li>
                            ))}
                          </ul>
                        </section>
                      )}
                    </div>
                  )
              )}
              {!focus && dq.trim() === '' && <RuleList m={m} onRule={onRule} />}

              <p className="mt-6 text-xs text-ink-soft">
                Прикажани се само курираните правила на Везилка ({m.ix.rules.length}), применети на регистарот преку ATC групите. Ова не е целосен список на интеракции.
              </p>
            </aside>
          </div>
        </>
      )}
    </div>
  )
}
