import { useEffect, useId, useState } from 'react'
import { api } from '../../api/client'
import type { ClinicalDocument } from '../../api/types'
import { AnswerMarkdown } from './AnswerMarkdown'
import { Sheet } from './Sheet'
import { docLabel, formatDate } from './Stamp'

/** Modal side sheet that loads and shows one clinical document. Pass `docId = null` to close. */
export function DocumentSheet({ docId, onClose }: { docId: string | null; onClose: () => void }) {
  const [doc, setDoc] = useState<ClinicalDocument | null>(null)
  const [error, setError] = useState<string | null>(null)
  const titleId = useId()

  useEffect(() => {
    if (!docId) return
    let live = true
    setDoc(null); setError(null)
    api.document(docId)
      .then(d => { if (live) setDoc(d) })
      .catch(() => { if (live) setError('Документот не може да се вчита. Проверете дали серверот е стартуван.') })
    return () => { live = false }
  }, [docId])

  return (
    <Sheet open={docId !== null} onClose={onClose} labelledBy={titleId}>
      <header className="grid max-h-[50dvh] shrink-0 grid-cols-[minmax(0,1fr)_auto] items-start gap-2 overflow-y-auto border-b border-rule px-4 py-4 sm:flex sm:gap-3 sm:px-6">
        <span className="mt-1 justify-self-start rounded-[var(--radius-stamp)] border border-stamp/60 bg-stamp-wash px-1.5 text-sm font-semibold text-stamp tabular">
          {docId ? docLabel(docId) : ''}
        </span>
        <div className="col-span-2 row-start-2 min-w-0 flex-1">
          <h2 id={titleId} className="text-lg leading-tight font-semibold">{doc?.title ?? 'Документ'}</h2>
          {doc && (
            <p className="mt-0.5 text-sm text-ink-soft">
              {doc.typeLabel}, <span className="tabular">{formatDate(doc.date)}</span>, {doc.institution}{doc.author ? `, ${doc.author}` : ''}
            </p>
          )}
        </div>
        <button type="button" onClick={onClose} className="col-start-2 row-start-1 min-h-11 shrink-0 rounded-[var(--radius-control)] border border-rule px-3 py-1.5 text-sm hover:bg-stamp-wash">
          Затвори
        </button>
      </header>
      <div className="min-h-0 min-w-0 flex-1 overflow-y-auto px-4 py-5 pb-[max(1.25rem,env(safe-area-inset-bottom))] sm:px-6">
        {error && <p role="alert" className="text-sm text-alarm">{error}</p>}
        {!doc && !error && <p className="text-sm text-ink-soft">Се вчитува документот…</p>}
        {doc && <AnswerMarkdown text={doc.content} />}
      </div>
    </Sheet>
  )
}
