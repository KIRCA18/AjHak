# Везилка Здравје

A personalized Macedonian health assistant for **АЈ Хак Vezilka**. It connects a Vezilka LLM to the patient's (synthetic) Мое Здравје
record, a knowledge graph of medications sold in North Macedonia, and a live CGM.

> **Vezilka speaks, the rules decide.** Red-flag triage, drug checks and excluded diagnoses are deterministic code.
> The model only explains, in plain Macedonian, with a citation for every claim.

## What it does
- **Clinical memory.** Pinned facts (diagnoses, surgeries, allergies, therapy) plus hybrid search over documents (pgvector + full text).
  Every answer cites `[D4]`-style sources, and the facts it used light up in the "Што знам за вас" panel.
- **Guardrails.** After an appendectomy, the assistant never suggests appendicitis: a validator catches it and regenerates or removes it.
  Missing data → "Нема податок за тоа во вашиот картон."
- **Medication graph.** Бруфен → ибупрофен → НСАИЛ ✕ срцева слабост / еналаприл + фуросемид / спиронолактон, with explanations
  based on the package leaflet and safer alternatives.
- **Live CGM.** High glucose gets low-GI advice that also respects the heart-failure sodium and fluid limits.
- **Red flags.** Chest pain and similar symptoms trigger a full-screen 194 / 112 takeover and an instant alert, with a clinical summary, to the матичен лекар.
- **Health journal.** Entries by text, voice (Whisper MK) or photo. OCR of paper lab results. Answers can be read aloud (TTS).
- **Briefs.** Pre-visit and weekly summaries for the patient and the doctor.
- **Demo Simulator** (`?demo=1` or Ctrl+Shift+D): glucose spike and hypoglycemia, chest pain, a side-by-side comparison of a generic LLM with
  Vezilka plus memory, model switching and a model bake-off.

## Configurable models
All AI calls go through named providers and per-task routes (`backend/src/main/resources/application.yml`, `ai.*`):
- `qwen` and `gemma` (VEZILKA infrastructure, OpenAI-compatible)
- `claude` (Anthropic, default `claude-opus-5-5`)
- a spare `openai-compat` slot
- `scripted` (offline last resort)

Switch with env vars (`AI_ROUTE_CHAT=claude`, `AI_FALLBACK_CHAIN=claude,qwen,scripted`, `CLAUDE_MODEL=…`) or live from the simulator
(`PUT /api/admin/routes` with `X-Admin-Token`).

## Run locally
```bash
docker compose -f docker-compose.dev.yml up -d db   # Postgres 16 + pgvector
cd backend && ./mvnw spring-boot:run    # http://localhost:8080 (works without any model keys)
cd frontend && npm install && npm run dev   # http://localhost:5173
```

## Deploy (Render + Supabase)
1. **Supabase:** create a project, then go to Connect → **Session pooler**. Note the host, user (`postgres.<ref>`) and password. The pgvector extension is
   created by the Flyway migration.
2. **Render:** New → Blueprint → this repo (`render.yaml`). Fill in the secrets:
   - `DATABASE_URL=jdbc:postgresql://<pooler-host>:5432/postgres?sslmode=require`, plus `DATABASE_USER` and `DATABASE_PASSWORD`
   - model URLs and keys
   - `CORS_ORIGINS` = the static site URL
   - `VITE_API_BASE` = the API URL
3. **Keep-alive:** a free cron-job.org job hitting `https://<api>/api/health` every 10 minutes, because the free tier sleeps after 15 minutes.

## Docs
- `docs/API.md`: REST and SSE contract
- `docs/DATA.md`: seed data
- `docs/DESIGN.md`: design system
- `CLAUDE.md` / `AGENTS.md`: team and agent guide

All patient data is synthetic. Мое Здравје is used here only as the name of the target integration.
