-- Doctor (матичен лекар) alerts. Owner: backend-chat. Mirrors api.DoctorAlert; vitals stored as columns.
CREATE TABLE IF NOT EXISTS doctor_alerts (
    id               TEXT PRIMARY KEY,
    seq              BIGSERIAL NOT NULL,
    created_at       TIMESTAMPTZ NOT NULL DEFAULT now(),
    priority         TEXT NOT NULL,              -- critical | high | info
    kind             TEXT NOT NULL,              -- emergency | glucose | brief | journal
    title            TEXT NOT NULL,
    summary          TEXT NOT NULL DEFAULT '',   -- markdown clinical summary
    triggered_by     TEXT,
    matched_text     TEXT,
    glucose_mmol     DOUBLE PRECISION,
    glucose_trend    TEXT,
    acknowledged     BOOLEAN NOT NULL DEFAULT FALSE,
    acknowledged_at  TIMESTAMPTZ,
    brief_id         TEXT
);

CREATE INDEX IF NOT EXISTS doctor_alerts_created_idx ON doctor_alerts (created_at DESC, seq DESC);
