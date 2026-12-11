import type { Citation } from '../../api/types'

/** Doc IDs are ASCII (D4, U1); shown in Cyrillic on stamps. */
export const docLabel = (id: string) => id.replace(/^D/, 'Д').replace(/^U/, 'П')

export function formatDate(iso: string): string {
  const d = new Date(iso)
  if (Number.isNaN(d.getTime())) return iso
  return `${String(d.getDate()).padStart(2, '0')}.${String(d.getMonth() + 1).padStart(2, '0')}.${d.getFullYear()}`
}

/** Inline citation mark inside answer text: [D4] → small violet stamp "Д4". */
export function InlineStamp({ docId, citation, onOpen }: { docId: string; citation?: Citation; onOpen?: (docId: string) => void }) {
  const title = citation ? `${citation.typeLabel}, ${formatDate(citation.date)}: ${citation.title}` : `Документ ${docLabel(docId)}`
  return (
    <button
      type="button"
      onClick={() => onOpen?.(docId)}
      title={title}
      aria-label={`Извор: ${title}`}
      className="mx-0.5 inline-flex translate-y-[-1px] items-center rounded-[var(--radius-stamp)] border border-stamp/70 px-1 py-0 align-baseline font-sans text-[0.72em] font-semibold leading-[1.35] text-stamp hover:bg-stamp-wash"
    >
      {docLabel(docId)}
    </button>
  )
}

/** Full source stamp shown under an answer or next to a fact. */
export function SourceStamp({ docId, typeLabel, date, onOpen }: { docId: string; typeLabel?: string; date?: string; onOpen?: (docId: string) => void }) {
  return (
    <button
      type="button"
      onClick={() => onOpen?.(docId)}
      className="group inline-flex items-stretch overflow-hidden rounded-[var(--radius-stamp)] border border-stamp/60 bg-sheet text-left text-xs text-stamp outline-offset-2 hover:bg-stamp-wash"
    >
      <span className="border-r border-stamp/40 bg-stamp-wash px-1.5 py-0.5 font-semibold tabular">{docLabel(docId)}</span>
      {(typeLabel || date) && (
        <span className="px-1.5 py-0.5">
          {typeLabel}{typeLabel && date ? ', ' : ''}{date && <span className="tabular">{formatDate(date)}</span>}
        </span>
      )}
    </button>
  )
}
