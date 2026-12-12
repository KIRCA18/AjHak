// Mirror of docs/API.md — keep in sync with backend/src/main/java/mk/ajhak/zdravje/api/*

export type FactKind = 'diagnosis' | 'surgery' | 'allergy' | 'therapy' | 'limit' | 'device'
export interface Fact {
  id: string; kind: FactKind; label: string; detail: string; code?: string | null; since?: string | null
  sourceDocId?: string | null; excludes: string[]; excludeTerms: string[]; ingredientId?: string | null
  classId?: string | null; dose?: string | null; schedule?: string | null
}
export interface Lab {
  code: string; name: string; value: number; unit: string; refRange: string
  flag: 'low' | 'normal' | 'high'; date: string; sourceDocId: string
}
export interface PatientProfile {
  id: string; fullName: string; sex: string; dateOfBirth: string; age: number; city: string; heightCm: number
  primaryDoctor: { name: string; practice: string; phone: string }
  facts: Fact[]; labs: Lab[]; limits: Record<string, unknown>
  devices: { id: string; kind: string; label: string; since: string }[]
}

export interface DocumentSummary {
  id: string; type: string; typeLabel: string; title: string; date: string
  institution: string; author: string; origin: 'seed' | 'ocr'
}
export interface ClinicalDocument extends DocumentSummary { content: string }

export interface Citation { docId: string; typeLabel: string; title: string; date: string; snippet: string; score: number }

export type DrugStatus = 'ok' | 'caution' | 'avoid' | 'unknown'
/** External dataset entry behind a finding: DDInter 2.0, an openFDA label, AwareDX, an FDA notice or a cited study. */
export interface Source { dataset: string; ref: string | null; url: string | null; quote: string | null }
export interface DrugFinding {
  ruleId: string; type: 'contraindication' | 'interaction' | 'allergy' | 'lab' | 'sex'
  severity: 'high' | 'moderate' | 'low'; title: string; explanation: string
  patientFact: { factId: string | null; kind: string; label: string; sourceDocId: string | null }
  leafletSection: string | null; leafletQuote: string | null
  source?: Source | null
}
/** How the drug is known to act differently for the patient's sex. Informational: never changes the status. */
export interface SexNote { text: string; source: Source | null }
export interface GraphNode { id: string; label: string; kind: 'product' | 'ingredient' | 'class' | 'diagnosis' | 'therapy' | 'allergy' | 'lab' | 'sex' }
export interface GraphEdge { from: string; to: string; kind: 'contains' | 'is_a' | 'conflicts' | 'caution' | 'ok'; label?: string }
export interface DrugCheckResult {
  query: string
  product: { id: string; brand: string; form: string; ingredients: { id: string; name: string }[] } | null
  status: DrugStatus; findings: DrugFinding[]
  alternatives: { productId: string; brand: string; note: string }[]
  graph: { nodes: GraphNode[]; edges: GraphEdge[] }
  sexNotes?: SexNote[]
}

export interface EmergencyPayload {
  alertId: string; ruleId: string; severity: 'emergency' | 'urgent'; title: string; guidance: string[]
  callNumbers: { number: string; label: string }[]; doctorNotified: boolean; doctorName: string
  triggeredBy: 'chat' | 'journal' | 'telemetry' | 'simulator'; matchedText: string | null; createdAt: string
}

export interface DoctorAlert {
  id: string; createdAt: string; priority: 'critical' | 'high' | 'info'
  kind: 'emergency' | 'glucose' | 'brief' | 'journal'; title: string; summary: string
  triggeredBy: string; matchedText: string | null
  vitals: { glucoseMmol: number | null; glucoseTrend: string | null }
  acknowledged: boolean; acknowledgedAt: string | null; briefId: string | null
}

export type Trend = 'rising_fast' | 'rising' | 'flat' | 'falling' | 'falling_fast'
export interface GlucoseReading { ts: string; mmol: number; trend: Trend }
export interface Insight {
  id: string; kind: 'glucose_high' | 'glucose_low'; createdAt: string; text: string
  reading: GlucoseReading; usedFactIds: string[]; provider: string
}

export type JournalKind = 'meal' | 'symptom' | 'measurement' | 'note'
export interface Measurements {
  systolic: number | null; diastolic: number | null; pulse: number | null; weightKg: number | null; glucoseMmol: number | null
}
export interface JournalEntry {
  id: string; ts: string; kind: JournalKind; text: string; source: 'text' | 'voice' | 'photo'
  attachments: { url: string; kind: 'image' | 'audio'; text?: string | null }[]; measurements: Measurements
}

export interface ValidationReport {
  action: 'ok' | 'regenerated' | 'stripped'
  violations: { term: string; factId: string; sourceDocId: string | null }[]
}

export type ChatMode = 'grounded' | 'baseline'
export interface ChatAnswer {
  messageId: string; conversationId: string; mode: ChatMode; text: string; citations: Citation[]
  usedFactIds: string[]; drugCheck: DrugCheckResult | null; emergency: EmergencyPayload | null
  validation: ValidationReport | null; provider: string; model: string; fallback: boolean; latencyMs: number
}
/** A stored conversation turn (GET /api/conversations/{id}); `answer` is null for turns saved without one. */
export interface ConversationTurn { question: string; text: string; answer: ChatAnswer | null; ts: string }
export interface ConversationSummary { id: string; title: string; updatedAt: string; turns: number }
export interface StoredConversation { id: string; title: string; updatedAt: string; turns: ConversationTurn[] }
export interface ChatMeta {
  conversationId: string; messageId: string; mode: ChatMode; provider: string; model: string
  intent: 'drug' | 'record' | 'symptom' | 'lifestyle' | 'general'
}

export interface Brief {
  id: string; kind: 'previsit' | 'weekly'; generatedAt: string; periodFrom: string; periodTo: string; narrative: string
  stats: {
    glucose: { avg: number; min: number; max: number; timeInRangePct: number; hypoEvents: number; hyperEvents: number }
    bp: { avgSystolic: number | null; avgDiastolic: number | null }
    weight: { first: number | null; last: number | null; deltaKg: number | null }
  }
  symptoms: string[]; questionsForDoctor: string[]; citations: Citation[]; provider: string
}

export interface Scenario { id: string; label: string; prompt: string }

export type RouteKey = 'chat' | 'baseline' | 'intent' | 'brief' | 'insight' | 'ocr' | 'device'
export interface ProviderStatus {
  name: string; kind: 'llm' | 'embedding' | 'stt' | 'tts' | 'ocr'; type: string; model: string
  configured: boolean; lastLatencyMs: number | null; lastError: string | null
}
export interface RoutesConfig { routes: Record<RouteKey, string>; fallbackChain: string[] }
export interface EvalReport {
  results: { provider: string; promptId: string; ok: boolean; checks: Record<string, boolean>; latencyMs: number; answer: string }[]
  summary: { provider: string; passed: number; total: number; avgLatencyMs: number }[]
}

/** Events multiplexed on GET /api/stream */
export interface LiveEventMap {
  glucose: GlucoseReading
  insight: Insight
  emergency: EmergencyPayload
  alert: DoctorAlert
  alert_ack: { id: string }
  journal: JournalEntry
  document: DocumentSummary
  reset: Record<string, never>
  ping: Record<string, never>
}

// ---- doctor: patient list and weekly activity ----
export type QuestionTopic = 'drug' | 'record' | 'symptom' | 'lifestyle' | 'general'
export interface PatientQuestion { id: string; ts: string; topic: QuestionTopic; text: string; emergency: boolean }
export type PanelStatus = 'alert' | 'watch' | 'stable'
export interface PanelPatient {
  id: string; fullName: string; sex: string; age: number; city: string; live: boolean
  diagnoses: { code: string | null; label: string; since: string | null }[]
  allergies: string[]; therapyCount: number
  keyValues: { label: string; value: string; flag: 'high' | 'low' | null }[]
  status: PanelStatus; statusReason: string; lastActivity: string | null
  weekQuestions: number; weekEntries: number; openAlerts: number
}
/** The week's questions to the assistant, summarised for the doctor (no verbatim questions). provider 'rules' = template wording. */
export interface ChatSummary {
  patientId: string; periodFrom: string; periodTo: string; questions: number; emergencies: number
  overview: string
  points: { topic: QuestionTopic; label: string; count: number; summary: string; mentions: string[] }[]
  provider: string
}

export interface WeeklyActivity {
  patientId: string; periodFrom: string; periodTo: string
  counts: { questions: number; entries: number; symptoms: number; measurements: number; meals: number; notes: number; photos: number; voice: number; emergencies: number }
  topics: { topic: QuestionTopic; label: string; count: number }[]
  highlights: string[]
  vitals: {
    avgSystolic: number | null; avgDiastolic: number | null; maxSystolic: number | null; maxDiastolic: number | null
    avgGlucose: number | null; maxGlucose: number | null; minGlucose: number | null
    weightFirst: number | null; weightLast: number | null; readings: number
  }
  questions: PatientQuestion[]; entries: JournalEntry[]
}
