-- backend-chat: conversations owned by the server. The model's context is built from here on every request,
-- so it survives restarts, redeploys and more than one backend replica. The browser only caches what it shows.

CREATE TABLE IF NOT EXISTS chat_conversations (
    id          TEXT PRIMARY KEY,
    title       TEXT        NOT NULL DEFAULT '',
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS chat_conversations_updated_idx ON chat_conversations (updated_at DESC);

-- one turn = the patient's question + the answer they were shown (after validation), never raw model output
CREATE TABLE IF NOT EXISTS chat_turns (
    id               BIGSERIAL PRIMARY KEY,
    conversation_id  TEXT        NOT NULL REFERENCES chat_conversations (id) ON DELETE CASCADE,
    ts               TIMESTAMPTZ NOT NULL DEFAULT now(),
    question         TEXT        NOT NULL,
    answer           TEXT        NOT NULL,
    payload          TEXT                                -- the full ChatAnswer JSON (citations, drug check, …) for the UI
);

CREATE INDEX IF NOT EXISTS chat_turns_conversation_idx ON chat_turns (conversation_id, id);
