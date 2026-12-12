import { useEffect, useRef, useState, type FormEvent } from 'react'
import { useLocation } from 'react-router-dom'
import { api, ApiError } from '../../api/client'
import type { JournalKind, Measurements } from '../../api/types'
import { Button } from '../../components/shared/Button'
import { Spinner } from '../../components/shared/Spinner'
import { MicIcon } from '../chat/Composer'
import { recordingSupported, useRecorder } from '../chat/useRecorder'
import { useJournal } from './JournalContext'
import { KindPicker } from './journalUi'

type Fields = { systolic: string; diastolic: string; pulse: string; weightKg: string; glucoseMmol: string }
const EMPTY: Fields = { systolic: '', diastolic: '', pulse: '', weightKg: '', glucoseMmol: '' }
const num = (s: string) => { const n = parseFloat(s.replace(',', '.')); return Number.isFinite(n) ? n : null }

const PLACEHOLDER: Record<JournalKind, string> = {
  meal: 'Што јадевте? На пример: грав без месо, салата, парче леб',
  symptom: 'Како се чувствувате? На пример: ми отекуваат нозете навечер',
  measurement: 'Белешка за мерењето (по желба)',
  note: 'Што сакате да запишете?',
}

function Field({ id, label, unit, value, onChange, step = '1' }: { id: string; label: string; unit: string; value: string; onChange: (v: string) => void; step?: string }) {
  return (
    <label htmlFor={id} className="block">
      <span className="text-xs text-ink-soft">{label}</span>
      <span className="mt-1 flex items-center rounded-[var(--radius-control)] border border-rule bg-sheet focus-within:border-stamp">
        {/* type="text": a number input drops the Macedonian decimal comma ("89,8" became 898). */}
        <input id={id} inputMode={step === '1' ? 'numeric' : 'decimal'} type="text" autoComplete="off" value={value}
          onChange={e => onChange(e.target.value.replace(/[^\d.,]/g, ''))}
          className="h-10 w-full min-w-0 bg-transparent px-2.5 text-base tabular text-ink focus:outline-none" />
        <span className="shrink-0 whitespace-nowrap pr-2.5 text-xs text-ink-soft">{unit}</span>
      </span>
    </label>
  )
}

const errText = (e: unknown, what: string) =>
  e instanceof ApiError && e.status === 503 ? `${what} моментално не е достапно. Запишете со текст.` : e instanceof ApiError ? e.message : 'Записот не е зачуван. Проверете ја врската и обидете се повторно.'

/** Full journal form: kind, text, optional measurements, photo and voice entry. */
export function JournalForm() {
  const { add, addVoice, addPhoto } = useJournal()
  // "Внесете мерење" on the blood-pressure cuff card links here with #merenje.
  const { hash } = useLocation()
  const [kind, setKind] = useState<JournalKind>(hash === '#merenje' ? 'measurement' : 'meal')
  const [text, setText] = useState('')
  const [f, setF] = useState<Fields>(EMPTY)
  const [showMeas, setShowMeas] = useState(false)
  const [photo, setPhoto] = useState<File | null>(null)
  const [preview, setPreview] = useState<string | null>(null)
  const [busy, setBusy] = useState<null | 'save' | 'voice'>(null)
  const [msg, setMsg] = useState<{ ok: boolean; text: string } | null>(null)
  const fileRef = useRef<HTMLInputElement>(null)
  const [reading, setReading] = useState(false)
  const ocrText = useRef<string | null>(null)
  const filled = useRef<Partial<Fields>>({})   // values taken from the current photo
  const request = useRef(0)                    // ignores a reading that arrives after the photo changed
  const rec = useRecorder()
  const meas = kind === 'measurement' || showMeas

  useEffect(() => {
    if (!photo) { setPreview(null); return }
    const u = URL.createObjectURL(photo); setPreview(u)
    return () => URL.revokeObjectURL(u)
  }, [photo])

  const set = (k: keyof Fields) => (v: string) => setF(p => ({ ...p, [k]: v }))
  const measurements = (): Partial<Measurements> | undefined => {
    if (!meas) return undefined
    const m: Partial<Measurements> = { systolic: num(f.systolic), diastolic: num(f.diastolic), pulse: num(f.pulse), weightKg: num(f.weightKg), glucoseMmol: num(f.glucoseMmol) }
    return Object.values(m).some(v => v != null) ? m : undefined
  }

  /** Selects or removes the photo; its numbers go into the empty fields for the patient to check. */
  const choosePhoto = async (file: File | null) => {
    const id = ++request.current
    const old = filled.current
    filled.current = {}
    ocrText.current = null
    setF(p => {
      const next = { ...p }
      for (const k of Object.keys(old) as (keyof Fields)[]) if (next[k] === old[k]) next[k] = ''
      return next
    })
    setPhoto(file); setMsg(null); setReading(!!file)
    if (!file) return
    try {
      const r = await api.readJournalPhoto(file)
      if (id !== request.current) return
      ocrText.current = r.text
      const found = (Object.keys(EMPTY) as (keyof Fields)[]).filter(k => r.measurements[k] != null)
      if (!found.length) { setMsg({ ok: false, text: 'Не прочитавме мерења од фотографијата. Ако има, внесете ги рачно.' }); return }
      setF(p => {
        const next = { ...p }
        for (const k of found) if (!next[k]) filled.current[k] = next[k] = String(r.measurements[k]).replace('.', ',')
        return next
      })
      setKind('measurement')
      setMsg({ ok: true, text: 'Бројките од фотографијата се внесени во полињата. Проверете ги и притиснете „Запиши“.' })
    } catch (err) {
      if (id === request.current) setMsg({ ok: false, text: err instanceof ApiError ? err.message : 'Фотографијата не можеше да се прочита. Внесете ги бројките рачно.' })
    } finally {
      if (id === request.current) setReading(false)
    }
  }

  const submit = async (e: FormEvent) => {
    e.preventDefault()
    const m = measurements()
    if (!text.trim() && !m && !photo) { setMsg({ ok: false, text: 'Напишете нешто или внесете мерење.' }); return }
    setBusy('save'); setMsg(null)
    try {
      if (photo) await addPhoto(photo, text.trim(), kind, m ?? {}, ocrText.current)
      else await add(kind, text.trim(), m)
      setText(''); setF(EMPTY); setPhoto(null)
      filled.current = {}; ocrText.current = null
      setMsg({ ok: true, text: 'Записот е зачуван во дневникот.' })
    } catch (err) { setMsg({ ok: false, text: errText(err, 'Зачувувањето') }) }
    finally { setBusy(null) }
  }

  const toggleVoice = async () => {
    setMsg(null)
    if (!rec.recording) { await rec.start(); return }
    const blob = await rec.stop()
    if (!blob) return
    setBusy('voice')
    try {
      const r = await addVoice(blob, kind)
      setMsg({ ok: true, text: `Запишано: „${r.transcript}“` })
    } catch (err) { setMsg({ ok: false, text: errText(err, 'Гласовното внесување') }) }
    finally { setBusy(null) }
  }

  return (
    <form onSubmit={submit} className="space-y-3 rounded-[var(--radius-sheet)] border border-rule bg-sheet p-4">
      <KindPicker value={kind} onChange={setKind} />
      <label htmlFor="jr-text" className="sr-only">Текст на записот</label>
      <textarea id="jr-text" rows={3} value={text} onChange={e => setText(e.target.value)} placeholder={PLACEHOLDER[kind]}
        className="w-full resize-y rounded-[var(--radius-control)] border border-rule bg-sheet px-3 py-2.5 text-base text-ink placeholder:text-ink-soft/80 focus:border-stamp focus:outline-none" />

      {kind !== 'measurement' && (
        <button type="button" onClick={() => setShowMeas(s => !s)} aria-expanded={showMeas} className="text-sm font-medium text-stamp underline-offset-4 hover:underline">
          {showMeas ? 'Без мерења' : 'Додајте мерење'}
        </button>
      )}
      {meas && (
        <fieldset className="grid grid-cols-2 gap-3 sm:grid-cols-3">
          <legend className="sr-only">Мерења</legend>
          <Field id="m-sys" label="Притисок, горен" unit="mmHg" value={f.systolic} onChange={set('systolic')} />
          <Field id="m-dia" label="Притисок, долен" unit="mmHg" value={f.diastolic} onChange={set('diastolic')} />
          <Field id="m-pulse" label="Пулс" unit="/мин" value={f.pulse} onChange={set('pulse')} />
          <Field id="m-w" label="Тежина" unit="kg" value={f.weightKg} onChange={set('weightKg')} step="0.1" />
          <Field id="m-g" label="Глукоза" unit="mmol/L" value={f.glucoseMmol} onChange={set('glucoseMmol')} step="0.1" />
        </fieldset>
      )}

      {preview && (
        <div className="flex items-center gap-3">
          <img src={preview} alt="Избрана фотографија" className="size-16 rounded-[var(--radius-control)] border border-rule object-cover" />
          <div className="text-sm text-ink">
            <p>{reading ? <><Spinner /> Ја читам фотографијата…</> : 'Фотографијата ќе се зачува со текстот како опис.'}</p>
            <button type="button" onClick={() => choosePhoto(null)} className="text-stamp underline-offset-4 hover:underline">Отстрани ја</button>
          </div>
        </div>
      )}

      <div className="flex flex-wrap items-center gap-2">
        <Button type="submit" variant="primary" disabled={busy !== null || reading}>{busy === 'save' ? <Spinner /> : null}Запиши</Button>
        <input ref={fileRef} type="file" accept="image/*" className="sr-only" tabIndex={-1} aria-hidden="true"
          onChange={e => { const file = e.target.files?.[0]; e.target.value = ''; if (file) choosePhoto(file) }} />
        <Button onClick={() => fileRef.current?.click()} disabled={busy !== null}>
          <svg viewBox="0 0 20 20" className="size-4" aria-hidden="true"><path d="M3 6.5h3l1.5-2h5L14 6.5h3v9H3z" fill="none" stroke="currentColor" strokeWidth="1.5" strokeLinejoin="round" /><circle cx="10" cy="11" r="2.8" fill="none" stroke="currentColor" strokeWidth="1.5" /></svg>
          Фотографија
        </Button>
        {recordingSupported() && (
          <Button onClick={toggleVoice} disabled={busy === 'save'} aria-pressed={rec.recording}
            className={rec.recording ? '!border-stamp !bg-stamp !text-white' : ''}>
            {busy === 'voice' ? <Spinner /> : <MicIcon active={rec.recording} />}
            {rec.recording ? 'Заврши снимање' : 'Кажете со глас'}
          </Button>
        )}
      </div>
      <p className="min-h-5 text-sm" aria-live="polite">
        {rec.recording && <span className="text-ink-soft">Снимам. Кажете што јадевте или како се чувствувате.</span>}
        {!rec.recording && rec.error && <span className="text-ink">{rec.error}</span>}
        {!rec.recording && msg && <span className={msg.ok ? 'text-ok' : 'text-ink'}>{msg.text}</span>}
      </p>
    </form>
  )
}
