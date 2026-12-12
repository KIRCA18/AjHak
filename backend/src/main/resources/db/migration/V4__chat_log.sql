-- backend-ops: questions the patient asked the assistant (doctor's weekly view)

CREATE TABLE IF NOT EXISTS chat_questions (
    id         TEXT PRIMARY KEY,
    ts         TIMESTAMPTZ NOT NULL,
    topic      TEXT        NOT NULL,                  -- drug | record | symptom | lifestyle | general
    text       TEXT        NOT NULL,
    emergency  BOOLEAN     NOT NULL DEFAULT FALSE,    -- the red-flag protocol answered
    seeded     BOOLEAN     NOT NULL DEFAULT FALSE
);

CREATE INDEX IF NOT EXISTS chat_questions_ts_idx ON chat_questions (ts DESC);
