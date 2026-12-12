import type { DrugCheckResult, DrugFinding, DrugStatus, GraphNode } from '../../api/types'
import { decimalComma } from '../../components/shared/format'

export interface Chain {
  key: string
  product: string | null
  ingredient: string | null
  cls: string | null
  fact: DrugFinding['patientFact']
  severity: DrugFinding['severity']
}

const PATIENT_KINDS = new Set<GraphNode['kind']>(['diagnosis', 'therapy', 'allergy', 'lab', 'sex'])

/** Reconstructs product → ingredient → class ✕ patient fact for each finding (deduplicated). */
export function buildChains(r: DrugCheckResult): Chain[] {
  const nodes = new Map(r.graph.nodes.map(n => [n.id, n]))
  const edges = r.graph.edges
  const into = (to: string, kind: string) => edges.find(e => e.to === to && e.kind === kind)
  const out: Chain[] = []
  const seen = new Set<string>()

  for (const f of r.findings) {
    const factNode = r.graph.nodes.find(n => PATIENT_KINDS.has(n.kind) &&
      (n.id === f.patientFact.factId || n.label === f.patientFact.label || (f.patientFact.factId != null && n.id.endsWith(f.patientFact.factId))))
    let product: string | null = null, ingredient: string | null = null, cls: string | null = null
    if (factNode) {
      const conflict = edges.find(e => (e.kind === 'conflicts' || e.kind === 'caution') && (e.to === factNode.id || e.from === factNode.id))
      const other = conflict ? nodes.get(conflict.to === factNode.id ? conflict.from : conflict.to) : undefined
      let ingId: string | undefined
      if (other?.kind === 'class') { cls = other.label; ingId = into(other.id, 'is_a')?.from }
      else if (other?.kind === 'ingredient') ingId = other.id
      else if (other?.kind === 'product') product = other.label
      if (ingId) {
        ingredient = nodes.get(ingId)?.label ?? null
        const p = into(ingId, 'contains')?.from
        if (p) product = nodes.get(p)?.label ?? null
      }
    }
    product ??= r.product?.brand ?? r.query
    ingredient ??= r.product?.ingredients[0]?.name ?? null
    const key = `${product}|${ingredient}|${cls}|${f.patientFact.label}`
    if (seen.has(key)) continue
    seen.add(key)
    out.push({ key, product, ingredient, cls, fact: f.patientFact, severity: f.severity })
  }
  return out
}

/** Backend lab facts read like "eGFR: 52 mL/min/1.73m² (2026-11-20)": drop the ISO date (the stamp shows it) and use decimal commas. */
export function cleanFactLabel(label: string): string {
  return decimalComma(label.replace(/\s*\(\d{4}-\d{2}-\d{2}\)/g, ''))
}

export function headline(r: DrugCheckResult): string {
  const brand = r.product?.brand ?? r.query
  switch (r.status) {
    case 'avoid': return `Не земајте ${brand} без да разговарате со лекар или фармацевт`
    case 'caution': return `Внимавајте со ${brand}`
    case 'ok': return `${brand} нема позната пречка со вашата терапија`
    default: return 'Не го најдов лекот во базата'
  }
}

export const STATUS_SURFACE: Record<DrugStatus, string> = {
  avoid: 'border-caution bg-caution-wash',
  caution: 'border-caution bg-caution-wash',
  ok: 'border-ok bg-ok-wash',
  unknown: 'border-rule bg-paper',
}

export const SEVERITY_WORD: Record<DrugFinding['severity'], string> = { high: 'Сериозно', moderate: 'Умерено', low: 'Благо' }

/** Reads a design token at runtime (canvas drawing can't use CSS variables directly). */
export function token(name: string, fallback = 'currentColor'): string {
  const v = getComputedStyle(document.documentElement).getPropertyValue(`--color-${name}`).trim()
  return v || fallback
}
