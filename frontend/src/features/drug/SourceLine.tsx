import type { Source } from '../../api/types'

/** Where a drug-check finding comes from (DDInter, openFDA, AwareDX …); the original quote shows on hover. */
export function SourceLine({ source }: { source: Source }) {
  const label = source.url
    ? <a href={source.url} target="_blank" rel="noreferrer" className="underline-offset-4 hover:underline">{source.dataset}</a>
    : source.dataset
  return <p className="mt-1 text-xs text-ink-soft" title={source.quote ?? undefined}>Извор: {label}</p>
}
