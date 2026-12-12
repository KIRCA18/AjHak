# API contract (backend ⇄ frontend)

Single source of truth. Base path `/api`. JSON uses camelCase. Timestamps are ISO-8601 with offset
(`2026-12-11T10:15:00+01:00`). All user-facing strings are Macedonian. Java records for every type live in
`backend/src/main/java/mk/ajhak/zdravje/api/` — change both together.

Frontend base URL: `import.meta.env.VITE_API_BASE` (e.g. `https://zdravje-api.onrender.com`), empty = same origin
(Vite dev proxy forwards `/api` to `http://localhost:8081`). CORS is open for the configured frontend origin.

## Types

```ts
type FactKind = "diagnosis" | "surgery" | "allergy" | "therapy" | "limit" | "device";
interface Fact { id: string; kind: FactKind; label: string; detail: string; code?: string|null; since?: string|null;
  sourceDocId?: string|null; excludes: string[]; excludeTerms: string[]; ingredientId?: string|null;
  classId?: string|null; dose?: string|null; schedule?: string|null; }
interface Lab { code: string; name: string; value: number; unit: string; refRange: string;
  flag: "low"|"normal"|"high"; date: string; sourceDocId: string; }
interface PatientProfile { id: string; fullName: string; sex: string; dateOfBirth: string; age: number; city: string;
  heightCm: number; primaryDoctor: { name: string; practice: string; phone: string };
  facts: Fact[]; labs: Lab[]; limits: Record<string, unknown>; devices: {id:string;kind:string;label:string;since:string}[]; }

interface DocumentSummary { id: string; type: string; typeLabel: string; title: string; date: string;
  institution: string; author: string; origin: "seed"|"ocr"; }
interface ClinicalDocument extends DocumentSummary { content: string /* markdown body */ }

interface Citation { docId: string; typeLabel: string; title: string; date: string; snippet: string; score: number; }

type DrugStatus = "ok" | "caution" | "avoid" | "unknown";
// Which external dataset decided or backs a finding (DDInter 2.0, openFDA label, AwareDX, FDA notice, cited study).
interface Source { dataset: string; ref: string|null; url: string|null; quote: string|null; }
interface DrugFinding { ruleId: string; type: "contraindication"|"interaction"|"allergy"|"lab"|"sex";
  severity: "high"|"moderate"|"low"; title: string; explanation: string;
  patientFact: { factId: string|null; kind: string /* … | "sex" */; label: string; sourceDocId: string|null };
  leafletSection: string|null; leafletQuote: string|null;
  source?: Source|null; }   // ruleId "DDI-<a>-<b>" = generic DDInter interaction; "S…" = sex rule
// How the drug acts differently for the patient's sex (openFDA label, % women in trials, AwareDX). Never changes status.
interface SexNote { text: string; source: Source|null; }
interface GraphNode { id: string; label: string; kind: "product"|"ingredient"|"class"|"diagnosis"|"therapy"|"allergy"|"lab"|"sex"; }
interface GraphEdge { from: string; to: string; kind: "contains"|"is_a"|"conflicts"|"caution"|"ok"; label?: string; }
interface DrugCheckResult { query: string;
  product: { id: string; brand: string; form: string; ingredients: {id:string;name:string}[] } | null;
  status: DrugStatus; findings: DrugFinding[];
  alternatives: { productId: string; brand: string; note: string }[];
  graph: { nodes: GraphNode[]; edges: GraphEdge[] };
  sexNotes?: SexNote[]; }

interface EmergencyPayload { alertId: string; ruleId: string; severity: "emergency"|"urgent";
  title: string; guidance: string[]; callNumbers: { number: string; label: string }[];  // 194 Брза помош, 112
  doctorNotified: boolean; doctorName: string; triggeredBy: "chat"|"journal"|"telemetry"|"simulator";
  matchedText: string|null; createdAt: string; }

interface DoctorAlert { id: string; createdAt: string; priority: "critical"|"high"|"info";
  kind: "emergency"|"glucose"|"brief"|"journal"; title: string; summary: string /* markdown clinical summary */;
  triggeredBy: string; matchedText: string|null; vitals: { glucoseMmol: number|null; glucoseTrend: string|null };
  acknowledged: boolean; acknowledgedAt: string|null; briefId: string|null; }

interface GlucoseReading { ts: string; mmol: number; trend: "rising_fast"|"rising"|"flat"|"falling"|"falling_fast"; }
interface Insight { id: string; kind: "glucose_high"|"glucose_low"; createdAt: string; text: string /* md */;
  reading: GlucoseReading; usedFactIds: string[]; provider: string; }

interface JournalEntry { id: string; ts: string; kind: "meal"|"symptom"|"measurement"|"note"; text: string;
  source: "text"|"voice"|"photo"; attachments: { url: string; kind: "image"|"audio"; text: string|null /* OCR of an image */ }[];
  measurements: { systolic: number|null; diastolic: number|null; pulse: number|null; weightKg: number|null; glucoseMmol: number|null }; }

interface ValidationReport { action: "ok"|"regenerated"|"stripped";
  violations: { term: string; factId: string; sourceDocId: string|null }[]; }

interface ChatAnswer { messageId: string; conversationId: string; mode: "grounded"|"baseline";
  text: string /* markdown with inline [D3] tags */; citations: Citation[]; usedFactIds: string[];
  drugCheck: DrugCheckResult|null; emergency: EmergencyPayload|null; validation: ValidationReport|null;
  provider: string; model: string; fallback: boolean; latencyMs: number; }

interface Brief { id: string; kind: "previsit"|"weekly"; generatedAt: string; periodFrom: string; periodTo: string;
  narrative: string /* md */; stats: { glucose: { avg: number; min: number; max: number; timeInRangePct: number;
  hypoEvents: number; hyperEvents: number }; bp: { avgSystolic: number|null; avgDiastolic: number|null };
  weight: { first: number|null; last: number|null; deltaKg: number|null } };
  symptoms: string[]; questionsForDoctor: string[]; citations: Citation[]; provider: string; }
```

## Patient record
| Method | Path | Response |
|---|---|---|
| GET | `/api/patient` | `PatientProfile` |
| GET | `/api/documents` | `DocumentSummary[]` (newest first) |
| GET | `/api/documents/{id}` | `ClinicalDocument` |
| POST | `/api/documents/ocr` | multipart `file` (image) → `{ document: ClinicalDocument, extractedText: string, provider: string }` — new doc (`origin:"ocr"`, `type:"scan"`, typeLabel "Скениран наод", id `U1`…) is indexed and becomes citable |

**Identity rule (deterministic):** the OCR text's labelled patient name (`Пациент:`, `Пациентка:`, `Име и презиме:`, `Patient:` …,
Latin or Cyrillic) is compared with the record. Another patient's name → `422 { error: "Документот е на име „…“, а не на ваше име…" }`
and nothing is stored. No name → stored. Stored uploads that name another patient are deleted at startup. The upload's `date` is the
first plausible date written on the document (not a birth date), else today.

## Medications
| Method | Path | Response |
|---|---|---|
| GET | `/api/medications?q=бру` | `{id, brand, form}[]` (autocomplete) |
| POST | `/api/medications/check` | body `{ query: string }` → `DrugCheckResult` |

## Chat — `POST /api/chat` (Server-Sent Events over POST)
Request: `{ message: string, conversationId?: string, mode?: "grounded"|"baseline" }` (default grounded).
Response: `text/event-stream`. Frontend must use `fetch` + stream reader (not `EventSource`). Events (`event:` name, `data:` JSON):

| event | data | when |
|---|---|---|
| `meta` | `{ conversationId, messageId, mode, provider, model, intent: "drug"|"record"|"symptom"|"lifestyle"|"general" }` | first |
| `emergency` | `EmergencyPayload` | red flag detected → no LLM call; then `final` + `done` |
| `drug_check` | `DrugCheckResult` | drug mentioned (grounded only) — before tokens |
| `citations` | `Citation[]` | retrieved candidates (grounded only) |
| `token` | `{ text }` | streamed answer text |
| `validation` | `ValidationReport` | after generation (grounded only) |
| `final` | `ChatAnswer` | authoritative final answer — **replace** streamed text with `final.text` |
| `error` | `{ message }` | recoverable error text in MK |
| `done` | `{}` | stream end |

When the red-flag rules short-circuit, `meta`/`final` carry `provider: "rules"`, `model: "redflags"`. The frontend shows "Безбедносни правила" instead of a model name.

**Context.** The server owns conversations (Postgres `chat_conversations` / `chat_turns`). For every grounded question it loads
the last `app.chat.max-history-turns` (6) turns of `conversationId`, capped at 8000 characters with the oldest dropped first. Record
facts and document excerpts are rebuilt fresh every turn and never come from history. Context survives restarts, redeploys and
replicas. A missing or malformed `conversationId` (not `[A-Za-z0-9_-]{1,64}`) starts a new conversation. Baseline mode has no memory.
If the database is unreachable, an in-process copy is used. Demo reset clears all conversations.

**Which drug (grounded), in order:**
1. A brand, alias or ingredient named in the graph.
2. "Which pills for a headache/fever?": every over-the-counter pain reliever is checked; `drug_check` carries the riskiest
   one and the prompt gets every verdict.
3. A typo within edit distance 1–2 of exactly one brand ("нурофн" → Нурофен).
4. Only then the `intent` route model, given the closed catalogue and the patient's therapy, returns
   `{"id": "<catalogue id>"|"none"}`. An id outside the catalogue is ignored, and colour or shape alone is never enough.

In every case the rules decide the verdict, and for 3–4 the answer starts "Претпоставувам дека мислите на …".

**Retrieval rules (grounded):** questions about the latest results (`последен`, `најнов` …) always cite the record's newest lab
panel first. A photographed scan never counts as a lab panel. An answer may cite only retrieved documents or the patient's own
record documents (seed), never an upload that was not retrieved. Uploads are marked in the prompt as "прикачен од пациентот".

### Conversations
| Method | Path | Response |
|---|---|---|
| GET | `/api/conversations` | `{ id, title, updatedAt, turns: number }[]`, newest first (`[]` without a database) |
| GET | `/api/conversations/{id}` | `{ id, title, updatedAt, turns: { question, text, answer: ChatAnswer \| null, ts }[] }` or 404 |
| DELETE | `/api/conversations/{id}` | `{ ok: true }` |
| DELETE | `/api/conversations` | `{ ok: true }`: "clear history" in the patient app |

The patient app keeps a display copy in `localStorage` (`vz.chat.v1`). It adds server conversations it does not have to the
list, and loads the server transcript when it has more turns than the browser's copy.

Side-by-side comparison: frontend fires two parallel requests, `mode:"baseline"` (same model, no memory, no guardrails,
no triage) and `mode:"grounded"`.

## Live events — `GET /api/stream` (EventSource)
One multiplexed stream for patient + doctor UIs. Events: `glucose` (GlucoseReading, every 5 s in real time; history stored at 5-min resolution),
`insight` (Insight), `emergency` (EmergencyPayload), `alert` (DoctorAlert), `alert_ack` (`{id}`), `journal` (JournalEntry),
`document` (DocumentSummary), `reset` (`{}`), `ping` (`{}` every 20 s).

## Telemetry
| Method | Path | Response |
|---|---|---|
| GET | `/api/telemetry/glucose?hours=24` | `GlucoseReading[]` (oldest first; history is synthetic, 5-min spacing) |
| GET | `/api/telemetry/insights` | `Insight[]` (newest first) |

Thresholds: `< 3.0` or `> 20.0` → emergency (`EmergencyPayload`, alert critical); `3.0–3.9` → `glucose_low` insight
+ alert high; `> 13.9` → `glucose_high` insight (low-GI **and** low-sodium meal advice) + alert info. Cooldown 10 min per kind.

## Journal
| Method | Path | Response |
|---|---|---|
| GET | `/api/journal` | `JournalEntry[]` newest first |
| POST | `/api/journal` | body `{ kind, text, measurements? }` → `{ entry: JournalEntry, emergency: EmergencyPayload|null }` |
| POST | `/api/journal/voice` | multipart `file` (webm/ogg/wav) + `kind` → `{ transcript: string, entry, emergency }` |
| POST | `/api/journal/photo/read` | multipart `file` → `{ text: string|null, measurements }` (OCR only, nothing saved; fills the journal form) |
| POST | `/api/journal/photo` | multipart `file` + `caption` + `kind` + optional `measurements` (JSON, values the patient confirmed; used as is) + optional `ocrText` (from `/photo/read`) → `{ entry, emergency }`; the image is OCR'd into `attachments[0].text`, device values (blood pressure, pulse, glucose) are parsed by rules into `measurements` (then `kind` = `measurement`); if OCR fails the photo is still saved |
| GET | `/api/files/{name}` | uploaded attachment bytes |

## Speech
| Method | Path | Response |
|---|---|---|
| POST | `/api/stt` | multipart `file` → `{ text, provider }` |
| POST | `/api/tts` | `{ text }` → `audio/wav` (or `audio/mpeg`) bytes; **503** `{ fallback: "browser" }` if no TTS provider — frontend then uses `speechSynthesis` |

## Doctor (матичен лекар)
| Method | Path | Response |
|---|---|---|
| GET | `/api/alerts` | `DoctorAlert[]` newest first |
| POST | `/api/alerts/{id}/ack` | `DoctorAlert` |
| GET | `/api/briefs/previsit` | `Brief` (generated & cached; `?refresh=true` regenerates) |
| GET | `/api/briefs/weekly` | `Brief` |
| POST | `/api/briefs/{kind}/send` | creates `DoctorAlert` kind `brief` → `DoctorAlert` |
| GET | `/api/doctor/patients` | `PanelPatient[]` (alert → watch → stable, then by name). The live patient (`live: true`) comes from the record, journal, chat log and alerts; the others are synthetic (`data/panel.json`) |
| GET | `/api/doctor/patients/{id}/weekly?week=0` | `WeeklyActivity`: one 7-day window (`week=0` the last 7 days, `1` the 7 days before, … up to `3`; clamped) of chat questions (grounded only) and journal entries, with counts, topics, vitals and rule-based highlights (no LLM); 404 for an unknown id |
| GET | `/api/doctor/patients/{id}/chat-summary?week=0` | `ChatSummary`: the same week's questions summarised for the doctor, never quoted. Topics, counts and drug mentions are rules; the overview and per-topic sentences are reworded by the LLM (route `brief`) with a rule template as fallback (`provider: "rules"`). Cached per set of questions |

## Demo simulator (open, no auth)
| Method | Path | Body → Response |
|---|---|---|
| GET | `/api/demo/scenarios` | `{ id, label, prompt }[]` canned prompts |
| POST | `/api/demo/glucose-spike` | `{ targetMmol?: 15.8 }` → `{ ok: true }` (ramps over ~4 readings) |
| POST | `/api/demo/hypo` | `{ targetMmol?: 3.6 }` → `{ ok: true }` |
| POST | `/api/demo/chest-pain` | `{}` → `EmergencyPayload` (also broadcast on `/api/stream`) |
| POST | `/api/demo/reset` | `{}` → `{ ok: true }` (clears journal additions, alerts, insights, OCR docs; restarts CGM) |

## Admin (header `X-Admin-Token: <ADMIN_TOKEN>`)
| Method | Path | Response |
|---|---|---|
| GET | `/api/admin/providers` | `{ name, kind: "llm"|"embedding"|"stt"|"tts"|"ocr", type, model, configured, lastLatencyMs, lastError }[]` |
| POST | `/api/admin/providers/{name}/ping` | `{ ok, latencyMs, sample, error }` |
| GET | `/api/admin/routes` | `{ routes: Record<"chat"|"baseline"|"intent"|"brief"|"insight"|"ocr"|"device", string>, fallbackChain: string[] }` |
| PUT | `/api/admin/routes` | partial `{ routes?: {...}, fallbackChain?: string[] }` → same as GET (takes effect immediately) |
| POST | `/api/admin/eval` | `{ providers?: string[], promptIds?: string[] }` → `{ results: { provider, promptId, ok, checks: Record<string,boolean>, latencyMs, answer }[], summary: { provider, passed, total, avgLatencyMs }[] }` |

## Health
`GET /api/health` → `{ status: "ok", time, providers: { chat: "qwen" } }` (keep-alive target).

## Errors
Non-2xx: `{ error: string /* MK user message */, detail?: string }`.
