import { useRef, useState } from 'react'
import { ApiError, api } from '../../api/client'
import type { ClinicalDocument } from '../../api/types'
import { Button } from '../../components/shared/Button'
import { Spinner } from '../../components/shared/Spinner'
import { useDocViewer } from './DocViewerContext'
import { usePatientData } from './PatientDataContext'

/** "Скенирај наод": photo of a paper result → OCR → a new citable document. */
export function ScanUpload() {
  const input = useRef<HTMLInputElement>(null)
  const { addDocument } = usePatientData()
  const { open } = useDocViewer()
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [result, setResult] = useState<{ document: ClinicalDocument; extractedText: string } | null>(null)

  const onFile = async (file: File | undefined) => {
    if (!file) return
    setBusy(true); setError(null); setResult(null)
    try {
      const r = await api.ocr(file)
      setResult(r)
      addDocument(r.document)
    } catch (e) {
      setError(e instanceof ApiError && e.status === 503
        ? 'Скенирањето моментално не е достапно. Обидете се подоцна или донесете го наодот кај вашиот лекар.'
        : 'Наодот не можеше да се прочита. Сликајте го повторно при подобро светло, рамно и без сенки.')
    } finally { setBusy(false) }
  }

  return (
    <div>
      <input ref={input} type="file" accept="image/*" capture="environment" className="sr-only" tabIndex={-1} aria-hidden="true"
        onChange={e => { void onFile(e.target.files?.[0]); e.target.value = '' }} />
      <Button variant="primary" onClick={() => input.current?.click()} disabled={busy}>
        {busy ? <Spinner /> : (
          <svg viewBox="0 0 20 20" className="size-4" aria-hidden="true"><path d="M3 7V4h3M14 4h3v3M17 13v3h-3M6 16H3v-3M6 10h8" fill="none" stroke="currentColor" strokeWidth="1.6" strokeLinecap="round" /></svg>
        )}
        {busy ? 'Го читам наодот…' : 'Скенирај наод'}
      </Button>
      <div aria-live="polite">
        {error && <p className="mt-3 text-sm text-ink">{error}</p>}
        {result && (
          <div className="mt-4 rounded-[var(--radius-sheet)] border border-rule bg-sheet p-4">
            <p className="text-sm text-ink"><span className="font-semibold">Додадено во картонот:</span> {result.document.title}</p>
            <details className="mt-2">
              <summary className="cursor-pointer text-sm font-medium text-stamp">Прочитан текст</summary>
              <pre className="mt-2 max-h-60 overflow-auto whitespace-pre-wrap font-serif text-sm leading-relaxed text-ink">{result.extractedText}</pre>
            </details>
            <Button size="sm" className="mt-3" onClick={() => open(result.document.id)}>Отвори го документот</Button>
          </div>
        )}
      </div>
    </div>
  )
}
