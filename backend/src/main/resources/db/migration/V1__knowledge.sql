-- Clinical documents + retrieval chunks (backend-knowledge).
-- Runs on pgvector/pgvector:pg16 locally and on Supabase (vector extension available there too).
create extension if not exists vector;

create table if not exists documents (
    id          text primary key,              -- D1..D9 (seed), U1.. (OCR uploads)
    type        text not null,                 -- specialist | discharge | lab | imaging | referral | prescription | er | scan
    type_label  text not null,
    title       text not null,
    date        date,
    institution text,
    author      text,
    origin      text not null default 'seed',  -- seed | ocr
    content     text not null,                 -- markdown body
    created_at  timestamptz not null default now()
);

create table if not exists doc_chunks (
    id              bigserial primary key,
    doc_id          text not null references documents(id) on delete cascade,
    ord             int not null,
    heading         text,
    text            text not null,                                     -- raw chunk text (markdown)
    norm            text not null,                                     -- MkText.normalize(typeLabel + title + heading + text)
    tsv             tsvector generated always as (to_tsvector('simple', norm)) stored,
    embedding       vector,                                            -- no fixed dimension: depends on the embedding model
    embedding_model text                                               -- EmbeddingService.modelId() that produced it
);

create index if not exists doc_chunks_tsv_idx on doc_chunks using gin (tsv);
create index if not exists doc_chunks_doc_idx on doc_chunks (doc_id, ord);
-- no vector index on purpose: tiny corpus, exact scan filtered by embedding_model
