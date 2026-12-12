import type {
  Brief, ChatAnswer, ChatMeta, ConversationSummary, StoredConversation, ChatSummary, ChatMode, Citation, ClinicalDocument, DoctorAlert, DocumentSummary, DrugCheckResult,
  EmergencyPayload, EvalReport, GlucoseReading, Insight, JournalEntry, JournalKind, LiveEventMap, Measurements,
  PanelPatient, PatientProfile, ProviderStatus, RoutesConfig, Scenario, ValidationReport, WeeklyActivity,
} from './types'

export const API_BASE: string = (import.meta.env.VITE_API_BASE as string | undefined)?.replace(/\/$/, '') ?? ''
export const url = (path: string) => `${API_BASE}${path}`

export class ApiError extends Error {
  status: number
  constructor(status: number, message: string) { super(message); this.status = status }
}

async function req<T>(path: string, init?: RequestInit): Promise<T> {
  const res = await fetch(url(path), init)
  if (!res.ok) {
    let msg = `Грешка ${res.status}`
    try { const j = await res.json(); if (j?.error) msg = j.error } catch { /* not json */ }
    throw new ApiError(res.status, msg)
  }
  const ct = res.headers.get('content-type') ?? ''
  return (ct.includes('application/json') ? res.json() : (res as unknown)) as Promise<T>
}
const json = (method: string, body?: unknown, headers: Record<string, string> = {}): RequestInit => ({
  method, headers: { 'Content-Type': 'application/json', ...headers }, body: body === undefined ? undefined : JSON.stringify(body),
})

// ---- admin token (stored by the simulator panel) ----
export const adminToken = {
  get: () => localStorage.getItem('adminToken') ?? '',
  set: (t: string) => localStorage.setItem('adminToken', t),
}
const adminHeaders = () => ({ 'X-Admin-Token': adminToken.get() })

export const api = {
  health: () => req<{ status: string; time: string; providers: Record<string, string> }>('/api/health'),

  patient: () => req<PatientProfile>('/api/patient'),
  documents: () => req<DocumentSummary[]>('/api/documents'),
  document: (id: string) => req<ClinicalDocument>(`/api/documents/${encodeURIComponent(id)}`),
  ocr: (file: File) => {
    const fd = new FormData(); fd.append('file', file)
    return req<{ document: ClinicalDocument; extractedText: string; provider: string }>('/api/documents/ocr', { method: 'POST', body: fd })
  },

  conversations: () => req<ConversationSummary[]>('/api/conversations'),
  conversation: (id: string) => req<StoredConversation>(`/api/conversations/${encodeURIComponent(id)}`),
  deleteConversation: (id: string) => req<{ ok: boolean }>(`/api/conversations/${encodeURIComponent(id)}`, { method: 'DELETE' }),
  clearConversations: () => req<{ ok: boolean }>('/api/conversations', { method: 'DELETE' }),

  searchMedications: (q: string) => req<{ id: string; brand: string; form: string }[]>(`/api/medications?q=${encodeURIComponent(q)}`),
  checkMedication: (query: string) => req<DrugCheckResult>('/api/medications/check', json('POST', { query })),

  glucose: (hours = 24) => req<GlucoseReading[]>(`/api/telemetry/glucose?hours=${hours}`),
  insights: () => req<Insight[]>('/api/telemetry/insights'),

  journal: () => req<JournalEntry[]>('/api/journal'),
  addJournal: (kind: JournalKind, text: string, measurements?: Partial<Measurements>) =>
    req<{ entry: JournalEntry; emergency: EmergencyPayload | null }>('/api/journal', json('POST', { kind, text, measurements })),
  addJournalVoice: (audio: Blob, kind: JournalKind) => {
    const fd = new FormData(); fd.append('file', audio, 'voice.webm'); fd.append('kind', kind)
    return req<{ transcript: string; entry: JournalEntry; emergency: EmergencyPayload | null }>('/api/journal/voice', { method: 'POST', body: fd })
  },
  readJournalPhoto: (file: File) => {
    const fd = new FormData(); fd.append('file', file)
    return req<{ text: string | null; measurements: Measurements }>('/api/journal/photo/read', { method: 'POST', body: fd })
  },
  addJournalPhoto: (file: File, caption: string, kind: JournalKind, m: Partial<Measurements>, ocrText?: string | null) => {
    const fd = new FormData(); fd.append('file', file); fd.append('caption', caption); fd.append('kind', kind)
    fd.append('measurements', JSON.stringify(m))
    if (ocrText) fd.append('ocrText', ocrText)
    return req<{ entry: JournalEntry; emergency: EmergencyPayload | null }>('/api/journal/photo', { method: 'POST', body: fd })
  },

  stt: (audio: Blob) => {
    const fd = new FormData(); fd.append('file', audio, 'voice.webm')
    return req<{ text: string; provider: string }>('/api/stt', { method: 'POST', body: fd })
  },
  /** Returns an audio Blob, or null when the server says to use the browser's speechSynthesis (503). */
  tts: async (text: string): Promise<Blob | null> => {
    const res = await fetch(url('/api/tts'), json('POST', { text }))
    if (res.status === 503) return null
    if (!res.ok) throw new ApiError(res.status, 'Гласот не е достапен')
    return res.blob()
  },

  doctorPatients: () => req<PanelPatient[]>('/api/doctor/patients'),
  doctorWeekly: (id: string, week = 0) => req<WeeklyActivity>(`/api/doctor/patients/${encodeURIComponent(id)}/weekly?week=${week}`),
  doctorChatSummary: (id: string, week = 0) => req<ChatSummary>(`/api/doctor/patients/${encodeURIComponent(id)}/chat-summary?week=${week}`),
  alerts: () => req<DoctorAlert[]>('/api/alerts'),
  ackAlert: (id: string) => req<DoctorAlert>(`/api/alerts/${encodeURIComponent(id)}/ack`, json('POST')),
  brief: (kind: 'previsit' | 'weekly', refresh = false) => req<Brief>(`/api/briefs/${kind}${refresh ? '?refresh=true' : ''}`),
  sendBrief: (kind: 'previsit' | 'weekly') => req<DoctorAlert>(`/api/briefs/${kind}/send`, json('POST')),

  scenarios: () => req<Scenario[]>('/api/demo/scenarios'),
  demoGlucoseSpike: (targetMmol = 15.8) => req<{ ok: boolean }>('/api/demo/glucose-spike', json('POST', { targetMmol })),
  demoHypo: (targetMmol = 3.6) => req<{ ok: boolean }>('/api/demo/hypo', json('POST', { targetMmol })),
  demoChestPain: () => req<EmergencyPayload>('/api/demo/chest-pain', json('POST', {})),
  demoReset: () => req<{ ok: boolean }>('/api/demo/reset', json('POST', {})),

  admin: {
    providers: () => req<ProviderStatus[]>('/api/admin/providers', { headers: adminHeaders() }),
    ping: (name: string) => req<{ ok: boolean; latencyMs: number; sample: string; error: string | null }>(
      `/api/admin/providers/${encodeURIComponent(name)}/ping`, json('POST', undefined, adminHeaders())),
    routes: () => req<RoutesConfig>('/api/admin/routes', { headers: adminHeaders() }),
    setRoutes: (patch: { routes?: Partial<RoutesConfig['routes']>; fallbackChain?: string[] }) =>
      req<RoutesConfig>('/api/admin/routes', json('PUT', patch, adminHeaders())),
    evaluate: (providers?: string[]) => req<EvalReport>('/api/admin/eval', json('POST', { providers }, adminHeaders())),
  },
}

// ---- Chat over SSE-on-POST ----
export interface ChatHandlers {
  onMeta?: (m: ChatMeta) => void
  onEmergency?: (e: EmergencyPayload) => void
  onDrugCheck?: (d: DrugCheckResult) => void
  onCitations?: (c: Citation[]) => void
  onToken?: (text: string) => void
  onValidation?: (v: ValidationReport) => void
  onFinal?: (a: ChatAnswer) => void
  onError?: (message: string) => void
}

/** Streams POST /api/chat. Resolves with the final answer (or null). Abort with the signal. */
export async function streamChat(
  body: { message: string; conversationId?: string; mode?: ChatMode },
  h: ChatHandlers,
  signal?: AbortSignal,
): Promise<ChatAnswer | null> {
  const res = await fetch(url('/api/chat'), { ...json('POST', body), headers: { 'Content-Type': 'application/json', Accept: 'text/event-stream' }, signal })
  if (!res.ok || !res.body) { h.onError?.(`Асистентот не одговара (${res.status}). Обидете се повторно.`); return null }
  const reader = res.body.pipeThrough(new TextDecoderStream()).getReader()
  let buf = ''
  let final: ChatAnswer | null = null
  for (;;) {
    const { value, done } = await reader.read()
    if (done) break
    buf += value.replace(/\r\n/g, '\n')
    let idx: number
    while ((idx = buf.indexOf('\n\n')) >= 0) {
      const raw = buf.slice(0, idx); buf = buf.slice(idx + 2)
      let event = 'message'; const data: string[] = []
      for (const line of raw.split('\n')) {
        if (line.startsWith('event:')) event = line.slice(6).trim()
        else if (line.startsWith('data:')) data.push(line.slice(5).replace(/^ /, ''))
      }
      if (!data.length) continue
      let payload: unknown
      try { payload = JSON.parse(data.join('\n')) } catch { continue }
      switch (event) {
        case 'meta': h.onMeta?.(payload as ChatMeta); break
        case 'emergency': h.onEmergency?.(payload as EmergencyPayload); break
        case 'drug_check': h.onDrugCheck?.(payload as DrugCheckResult); break
        case 'citations': h.onCitations?.(payload as Citation[]); break
        case 'token': h.onToken?.((payload as { text: string }).text); break
        case 'validation': h.onValidation?.(payload as ValidationReport); break
        case 'final': final = payload as ChatAnswer; h.onFinal?.(final); break
        case 'error': h.onError?.((payload as { message: string }).message); break
      }
    }
  }
  return final
}

// ---- Live multiplexed stream ----
type Listener<K extends keyof LiveEventMap> = (data: LiveEventMap[K]) => void
const listeners = new Map<string, Set<(d: unknown) => void>>()
let source: EventSource | null = null
let connected = false
const statusListeners = new Set<(ok: boolean) => void>()

// The server sends `ping` every 20 s and `glucose` every 5 s. A connection silent for longer is stale (e.g. a proxy kept the
// socket open across a backend restart): EventSource never errors then, so we reconnect ourselves.
const STALE_MS = 35_000
let lastEventAt = 0
let watchdog: ReturnType<typeof setInterval> | null = null
const setConnected = (ok: boolean) => { connected = ok; statusListeners.forEach(f => f(ok)) }

function ensureSource() {
  if (source) return
  const es = new EventSource(url('/api/stream'))
  source = es
  lastEventAt = Date.now()
  es.onopen = () => { lastEventAt = Date.now(); setConnected(true) }
  es.onerror = () => setConnected(false) // EventSource auto-reconnects
  watchdog ??= setInterval(() => {
    if (!source || Date.now() - lastEventAt < STALE_MS) return
    source.close(); source = null
    setConnected(false)
    ensureSource()
  }, 5_000)
  const events: (keyof LiveEventMap)[] = ['glucose', 'insight', 'emergency', 'alert', 'alert_ack', 'journal', 'document', 'reset', 'ping']
  for (const ev of events) {
    es.addEventListener(ev, (e) => {
      lastEventAt = Date.now()
      let d: unknown = {}
      try { d = JSON.parse((e as MessageEvent).data) } catch { /* ignore */ }
      listeners.get(ev)?.forEach(fn => fn(d))
    })
  }
}

/** Subscribe to a live event; returns an unsubscribe function. */
export function onLive<K extends keyof LiveEventMap>(event: K, fn: Listener<K>): () => void {
  ensureSource()
  if (!listeners.has(event)) listeners.set(event, new Set())
  const set = listeners.get(event)!
  const wrapped = fn as (d: unknown) => void
  set.add(wrapped)
  return () => { set.delete(wrapped) }
}
export function onLiveStatus(fn: (ok: boolean) => void): () => void {
  ensureSource(); statusListeners.add(fn); fn(connected)
  return () => { statusListeners.delete(fn) }
}
