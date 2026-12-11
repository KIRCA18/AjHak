-- backend-ops: patient journal + glucose insights

CREATE TABLE IF NOT EXISTS journal_entries (
    id            TEXT PRIMARY KEY,
    ts            TIMESTAMPTZ      NOT NULL,
    kind          TEXT             NOT NULL,            -- meal | symptom | measurement | note
    text          TEXT             NOT NULL,
    source        TEXT             NOT NULL DEFAULT 'text', -- text | voice | photo
    attachments   TEXT             NOT NULL DEFAULT '[]',   -- JSON [{url, kind}]
    systolic      INTEGER,
    diastolic     INTEGER,
    pulse         INTEGER,
    weight_kg     DOUBLE PRECISION,
    glucose_mmol  DOUBLE PRECISION,
    seeded        BOOLEAN          NOT NULL DEFAULT FALSE,
    created_at    TIMESTAMPTZ      NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS journal_entries_ts_idx ON journal_entries (ts DESC);

CREATE TABLE IF NOT EXISTS insights (
    id             TEXT PRIMARY KEY,
    kind           TEXT             NOT NULL,           -- glucose_high | glucose_low
    created_at     TIMESTAMPTZ      NOT NULL DEFAULT now(),
    text           TEXT             NOT NULL,
    reading_ts     TEXT             NOT NULL,
    reading_mmol   DOUBLE PRECISION NOT NULL,
    reading_trend  TEXT             NOT NULL,
    used_fact_ids  TEXT             NOT NULL DEFAULT '[]', -- JSON string array
    provider       TEXT             NOT NULL
);

CREATE INDEX IF NOT EXISTS insights_created_idx ON insights (created_at DESC);
