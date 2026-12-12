/** Curated drug-drug interaction rules expanded onto the register (built by frontend/scripts/build-interactions.py). */
import { latin, norm, type Registry } from './registryModel'

export type Severity = 'high' | 'moderate' | 'low'

export interface Side { id: string; kind: 'class' | 'ingredient'; name: string; inns: string[] }
export interface Rule {
  id: string; a: string; b: string; severity: Severity; title: string; explanation: string
  leafletSection?: string | null; leafletQuote?: string | null; source: 'curated' | string
}
export interface Interactions {
  source: { rules: string; register: string; latestDecision: string | null }
  sides: Side[]
  rules: Rule[]
  inns: Record<string, { atc: string[]; drugs: number[] }>
}

export type Focus =
  | { kind: 'rule'; id: string } | { kind: 'side'; id: string } | { kind: 'inn'; id: string } | { kind: 'drug'; id: number } | null

export const SEVERITY_WORD: Record<Severity, string> = { high: 'Сериозно', moderate: 'Умерено', low: 'Благо' }
export const SEVERITY_ORDER: Record<Severity, number> = { high: 0, moderate: 1, low: 2 }

/** "НСАИЛ (нестероидни …)" → "НСАИЛ" for labels; the full name stays in the panel. */
export const shortName = (s: string) => s.replace(/\s*\([^)]*\)/g, '').trim() || s

let cache: Promise<Interactions> | null = null
export function loadInteractions(): Promise<Interactions> {
  cache ??= fetch(`${import.meta.env.BASE_URL}registry/interactions.json`).then(r => {
    if (!r.ok) throw new Error(`HTTP ${r.status}`)
    return r.json() as Promise<Interactions>
  })
  cache.catch(() => { cache = null })
  return cache
}

/** The graph node a side's interaction lines attach to: a single-substance side is the substance itself. */
export const endpointId = (s: Side) => (s.kind === 'ingredient' && s.inns.length === 1 ? `i:${s.inns[0]}` : `g:${s.id}`)

export interface Model {
  ix: Interactions
  sideById: Map<string, Side>
  sidesOfInn: Map<string, Side[]>
  innsOfDrug: Map<number, string[]>
  drugIds: number[]
}

export function buildModel(ix: Interactions): Model {
  const sideById = new Map(ix.sides.map(s => [s.id, s]))
  const sidesOfInn = new Map<string, Side[]>()
  for (const s of ix.sides) for (const inn of s.inns) sidesOfInn.set(inn, [...(sidesOfInn.get(inn) ?? []), s])
  const innsOfDrug = new Map<number, string[]>()
  for (const [inn, v] of Object.entries(ix.inns)) for (const d of v.drugs) innsOfDrug.set(d, [...(innsOfDrug.get(d) ?? []), inn])
  return { ix, sideById, sidesOfInn, innsOfDrug, drugIds: [...innsOfDrug.keys()] }
}

/** Rules that apply to a substance, each with the side on the other end. */
export function rulesForInn(m: Model, inn: string): { rule: Rule; partner: Side }[] {
  const mine = new Set((m.sidesOfInn.get(inn) ?? []).map(s => s.id))
  const out: { rule: Rule; partner: Side }[] = []
  for (const r of m.ix.rules) {
    if (mine.has(r.a)) out.push({ rule: r, partner: m.sideById.get(r.b)! })
    else if (mine.has(r.b)) out.push({ rule: r, partner: m.sideById.get(r.a)! })
  }
  return out.sort((x, y) => SEVERITY_ORDER[x.rule.severity] - SEVERITY_ORDER[y.rule.severity])
}

/** Rules that start or end at a group, each with the side on the other end. */
export function rulesForSide(m: Model, sideId: string): { rule: Rule; partner: Side }[] {
  return m.ix.rules
    .filter(r => r.a === sideId || r.b === sideId)
    .map(r => ({ rule: r, partner: m.sideById.get(r.a === sideId ? r.b : r.a)! }))
    .sort((x, y) => SEVERITY_ORDER[x.rule.severity] - SEVERITY_ORDER[y.rule.severity])
}

/** Which nodes and interaction lines a focus lights up. `null` = nothing focused, everything normal. */
export function litSet(m: Model, f: Focus): { nodes: Set<string>; rules: Set<string> } | null {
  if (!f) return null
  const nodes = new Set<string>(), rules = new Set<string>()
  const addSide = (s: Side, withDrugs: boolean) => {
    nodes.add(endpointId(s)); nodes.add(`g:${s.id}`)
    for (const inn of s.inns) {
      nodes.add(`i:${inn}`)
      if (withDrugs) for (const d of m.ix.inns[inn]?.drugs ?? []) nodes.add(`d:${d}`)
    }
  }
  const addInn = (inn: string) => {
    nodes.add(`i:${inn}`)
    for (const d of m.ix.inns[inn]?.drugs ?? []) nodes.add(`d:${d}`)
    for (const s of m.sidesOfInn.get(inn) ?? []) nodes.add(endpointId(s))
    for (const { rule, partner } of rulesForInn(m, inn)) { rules.add(rule.id); addSide(partner, false) }
  }
  if (f.kind === 'rule') {
    const r = m.ix.rules.find(x => x.id === f.id)
    if (r) { rules.add(r.id); addSide(m.sideById.get(r.a)!, true); addSide(m.sideById.get(r.b)!, true) }
  } else if (f.kind === 'side') {
    const s = m.sideById.get(f.id)
    if (s) {
      addSide(s, true)
      for (const { rule, partner } of rulesForSide(m, s.id)) { rules.add(rule.id); addSide(partner, false) }
    }
  } else if (f.kind === 'inn') addInn(f.id)
  else { nodes.add(`d:${f.id}`); for (const inn of m.innsOfDrug.get(f.id) ?? []) addInn(inn) }
  return { nodes, rules }
}

/** Search over the substances and the brands that contain them. */
export function search(m: Model, reg: Registry, q: string): { inns: string[]; drugs: number[] } {
  const n = norm(q), l = latin(n)
  if (!n) return { inns: [], drugs: [] }
  const inns = Object.keys(m.ix.inns).filter(inn => inn.includes(l))
  const drugs = m.drugIds.filter(i => norm(reg.drugs[i].name).includes(n) || norm(reg.drugs[i].latin).includes(l))
  return { inns, drugs: drugs.sort((a, b) => reg.drugs[a].name.localeCompare(reg.drugs[b].name, 'mk')) }
}
