-- 0003_ingestion_pipeline.sql
-- Phase 5: Property ingestion pipeline, lifecycle tracking, image metadata,
-- duplicate candidates, provider health, and run monitoring.

PRAGMA foreign_keys = ON;

-- 1. Extend properties for lifecycle, subtype, and raw audit payload
ALTER TABLE properties ADD COLUMN transaction_subtype TEXT DEFAULT NULL;
ALTER TABLE properties ADD COLUMN lifecycle_status TEXT NOT NULL DEFAULT 'active';
ALTER TABLE properties ADD COLUMN raw_payload TEXT DEFAULT NULL;
ALTER TABLE properties ADD COLUMN consecutive_missed_runs INTEGER NOT NULL DEFAULT 0;
ALTER TABLE properties ADD COLUMN last_confirmed_at TEXT DEFAULT NULL;

CREATE INDEX IF NOT EXISTS idx_properties_lifecycle ON properties(lifecycle_status);

-- 2. Extend property_images for provenance, processing, and reuse permissions
ALTER TABLE property_images ADD COLUMN source TEXT NOT NULL DEFAULT 'unknown';
ALTER TABLE property_images ADD COLUMN original_url TEXT DEFAULT NULL;
ALTER TABLE property_images ADD COLUMN display_url TEXT DEFAULT NULL;
ALTER TABLE property_images ADD COLUMN retrieved_at TEXT DEFAULT NULL;
ALTER TABLE property_images ADD COLUMN processing_status TEXT NOT NULL DEFAULT 'pending';
ALTER TABLE property_images ADD COLUMN permission_status TEXT NOT NULL DEFAULT 'unverified';

-- 3. Provider operational state & health
CREATE TABLE IF NOT EXISTS provider_states (
    provider_id TEXT PRIMARY KEY,
    enabled INTEGER NOT NULL DEFAULT 0 CHECK (enabled IN (0, 1)),
    last_run_at TEXT,
    last_success_at TEXT,
    consecutive_failures INTEGER NOT NULL DEFAULT 0,
    last_error TEXT,
    updated_at TEXT NOT NULL
);

-- 4. Ingestion run audit log
CREATE TABLE IF NOT EXISTS ingestion_runs (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    provider_id TEXT NOT NULL,
    started_at TEXT NOT NULL,
    completed_at TEXT,
    status TEXT NOT NULL CHECK (status IN ('running', 'completed', 'failed', 'skipped')),
    records_fetched INTEGER NOT NULL DEFAULT 0,
    records_valid INTEGER NOT NULL DEFAULT 0,
    records_rejected INTEGER NOT NULL DEFAULT 0,
    records_inserted INTEGER NOT NULL DEFAULT 0,
    records_updated INTEGER NOT NULL DEFAULT 0,
    suspected_duplicates INTEGER NOT NULL DEFAULT 0,
    errors_count INTEGER NOT NULL DEFAULT 0,
    duration_ms INTEGER NOT NULL DEFAULT 0,
    summary_json TEXT
);

-- 5. Failed record review queue
CREATE TABLE IF NOT EXISTS ingestion_failures (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    run_id INTEGER REFERENCES ingestion_runs(id) ON DELETE CASCADE,
    provider_id TEXT NOT NULL,
    external_id TEXT,
    error_message TEXT NOT NULL,
    raw_payload TEXT,
    created_at TEXT NOT NULL
);

-- 6. Suspected duplicate candidates for review
CREATE TABLE IF NOT EXISTS duplicate_candidates (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    primary_property_id TEXT NOT NULL REFERENCES properties(id) ON DELETE CASCADE,
    candidate_property_id TEXT NOT NULL REFERENCES properties(id) ON DELETE CASCADE,
    confidence_score REAL NOT NULL,
    match_reasons TEXT NOT NULL,
    status TEXT NOT NULL DEFAULT 'pending_review' CHECK (status IN ('pending_review', 'merged', 'dismissed')),
    created_at TEXT NOT NULL,
    UNIQUE(primary_property_id, candidate_property_id)
);

CREATE INDEX IF NOT EXISTS idx_ingestion_runs_provider ON ingestion_runs(provider_id, started_at DESC);
CREATE INDEX IF NOT EXISTS idx_ingestion_failures_run ON ingestion_failures(run_id);
CREATE INDEX IF NOT EXISTS idx_duplicate_candidates_status ON duplicate_candidates(status);
