# Vezilka Здравје: team and agent guide (AGENTS.md mirrors CLAUDE.md; keep them identical)

A personalized Macedonian health assistant for the АЈ Хак Vezilka hackathon.
- **Live deploy deadline:** Sat 2026-12-12 22:00
- **Pitch:** Sun 2026-12-13
- **Contracts (read before coding):**
  - `docs/API.md`: REST + SSE
  - `docs/DATA.md`: seed data
  - `docs/DESIGN.md`: UI tokens and voice

## Non-negotiables
- **"Vezilka speaks, the rules decide."** Red-flag triage, drug checks and excluded-diagnosis validation are deterministic code. The LLM only explains.
  - Triage runs **before** any LLM call.
  - The assistant never diagnoses or prescribes.
  - When the record lacks data, it says "Нема податок за тоа во вашиот картон."
- **Models are configurable. Never hardcode a model or URL.** All LLM, embedding, STT, TTS and OCR calls go through `mk.ajhak.zdravje.ai`
  interfaces (`ModelRouter` + `Route`, `EmbeddingService`, …), configured in `application.yml` under `ai.*`, overridable by env, and
  switchable at runtime (`PUT /api/admin/routes`).
- **The demo must never die.** Every external call has a fallback: the provider chain, then scripted answers (`data/demo-fallbacks.json`),
  then a full-text-only retrieval and browser TTS.
- **UI copy** is Macedonian Cyrillic, polite "вие", sentence case. Use only the design tokens in `frontend/src/index.css`.
- **Data** is synthetic only. Present it as a "connector for Мое Здравје (synthetic data)". Do not copy official logos or branding.
- **Secrets** stay in env vars only. Never commit keys.

## Layout and ownership
| Path | Owner |
|---|---|
| `data/` | data author |
| `backend/.../api/` (DTO records) and contract interfaces: `ai/{Route,LlmMessage,LlmRequest,LlmResult,LlmProvider,ModelRouter,EmbeddingService,SpeechToTextService,TextToSpeechService,OcrService}`, `knowledge/{PatientRecordService,DocumentService,Retriever,DrugCheckService,RedFlagDetector,ExclusionValidator}`, `realtime/EventBus`, `chat/ChatEngine`, `alerts/AlertService`, `telemetry/GlucoseService` | orchestrator (contract; change only together with `docs/API.md`) |
| `backend/.../ai/**` implementations, `web/AdminController`, `web/SpeechController` | backend-ai |
| `backend/.../knowledge/**` implementations, `web/PatientController`, `web/DocumentController`, `web/MedicationController`, `db/migration/V1__knowledge.sql` | backend-knowledge |
| `backend/.../chat/` impl, `realtime/` impl (SSE hub, `/api/stream`), `alerts/` impl + `web/AlertController`, `web/` cross-cutting (CORS, errors, `/api/health`, `/api/files`), `resources/prompts/`, `db/migration/V2__alerts.sql` | backend-chat |
| `backend/.../telemetry/` impl + insights, `journal/`, `brief/`, `demo/` (+ their controllers), `db/migration/V3__journal.sql` | backend-ops |
| `frontend/src/api/`, `components/shared/`, `index.css` | orchestrator (extend, don't break) |
| `frontend/src/pages/patient/`, `frontend/src/features/{chat,memory,drug,glucose,journal,records,emergency}/` | frontend-patient |
| `frontend/src/pages/doctor/`, `frontend/src/features/{simulator,compare,admin}/` | frontend-doctor |
| `Dockerfile`, `render.yaml`, `docker-compose.yml` | orchestrator |

## Stack notes
- **Backend:** Spring Boot **4.2**, Java 21, Maven wrapper (`backend/mvnw`).
  - Jackson **3** is the default JSON library: `tools.jackson.databind.*`, e.g. inject `tools.jackson.databind.json.JsonMapper`.
    The Anthropic SDK brings its own Jackson 2 internally. Don't mix them in our code.
  - Data access is plain `JdbcTemplate`/`NamedParameterJdbcTemplate`, not JPA. pgvector values are passed as the string `'[0.1,0.2,…]'::vector`.
  - Seed data is on the classpath under `data/` (copied from the repo root `/data` by the pom).
  - Keep it simple: constructor injection, records, no Lombok.
- **Frontend:** React 19 + Vite 8 + Tailwind 4 (`@theme` tokens in `src/index.css`), react-router 7, recharts, react-force-graph-2d,
  react-markdown. The API client and SSE helpers are in `src/api/client.ts`; render answers with `components/shared/AnswerMarkdown`.

## Run locally
```bash
docker compose -f docker-compose.dev.yml up -d db   # Postgres 16 + pgvector on :5432
cd backend && ./mvnw spring-boot:run          # :8080 (works with no model keys → scripted fallbacks)
cd frontend && npm run dev                    # :5173, proxies /api → :8080
```
Model env vars (all optional): `VEZILKA_LLM_URL`, `VEZILKA_API_KEY`, `VEZILKA_EMBED_URL`, `VEZILKA_STT_URL`, `VEZILKA_TTS_URL`,
`VEZILKA_OCR_URL`, `ANTHROPIC_API_KEY`, `CLAUDE_MODEL`, `AI_ROUTE_CHAT=claude`, `AI_FALLBACK_CHAIN=...`. See `backend/src/main/resources/application.yml`.

## Tests
- Backend: `cd backend && ./mvnw test`. Unit tests use plain objects, with no Spring context and no DB.
- Frontend: `cd frontend && npm run build` must pass, because the type check is part of the build.
