-- 0004_user_features_notifications.sql
-- Phase 8: Users, Sessions, Favorites, Saved Searches, Device Tokens,
-- Notification Preferences, and In-App/Push Notifications.

PRAGMA foreign_keys = ON;

CREATE TABLE IF NOT EXISTS users (
    id TEXT PRIMARY KEY,
    identifier TEXT NOT NULL UNIQUE,
    identifier_type TEXT NOT NULL CHECK (identifier_type IN ('phone', 'email')),
    password_hash TEXT NOT NULL,
    password_salt TEXT NOT NULL,
    display_name TEXT NOT NULL,
    contact_phone TEXT,
    created_at TEXT NOT NULL,
    updated_at TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS user_sessions (
    id TEXT PRIMARY KEY,
    user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    token_hash TEXT NOT NULL UNIQUE,
    refresh_token_hash TEXT NOT NULL UNIQUE,
    expires_at TEXT NOT NULL,
    refresh_expires_at TEXT NOT NULL,
    revoked_at TEXT,
    created_at TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS user_favorites (
    user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    property_id TEXT NOT NULL REFERENCES properties(id) ON DELETE CASCADE,
    created_at TEXT NOT NULL,
    PRIMARY KEY (user_id, property_id)
);

CREATE TABLE IF NOT EXISTS user_saved_searches (
    id TEXT PRIMARY KEY,
    user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    title TEXT NOT NULL,
    original_query TEXT,
    filters_json TEXT NOT NULL,
    filter_signature TEXT NOT NULL,
    is_enabled INTEGER NOT NULL DEFAULT 1 CHECK (is_enabled IN (0, 1)),
    frequency TEXT NOT NULL DEFAULT 'instant' CHECK (frequency IN ('instant', 'daily_digest', 'disabled')),
    last_evaluated_at TEXT,
    created_at TEXT NOT NULL,
    updated_at TEXT NOT NULL,
    UNIQUE (user_id, filter_signature)
);

CREATE TABLE IF NOT EXISTS device_tokens (
    id TEXT PRIMARY KEY,
    user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    fcm_token TEXT NOT NULL UNIQUE,
    platform TEXT NOT NULL DEFAULT 'android',
    last_seen_at TEXT NOT NULL,
    invalidated_at TEXT,
    created_at TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS notification_preferences (
    user_id TEXT PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
    new_matches_enabled INTEGER NOT NULL DEFAULT 1 CHECK (new_matches_enabled IN (0, 1)),
    price_drops_enabled INTEGER NOT NULL DEFAULT 1 CHECK (price_drops_enabled IN (0, 1)),
    status_updates_enabled INTEGER NOT NULL DEFAULT 1 CHECK (status_updates_enabled IN (0, 1)),
    general_enabled INTEGER NOT NULL DEFAULT 1 CHECK (general_enabled IN (0, 1)),
    frequency TEXT NOT NULL DEFAULT 'instant' CHECK (frequency IN ('instant', 'daily_digest', 'disabled')),
    quiet_hours_enabled INTEGER NOT NULL DEFAULT 0 CHECK (quiet_hours_enabled IN (0, 1)),
    quiet_start_hhmm TEXT NOT NULL DEFAULT '23:00',
    quiet_end_hhmm TEXT NOT NULL DEFAULT '08:00',
    timezone TEXT NOT NULL DEFAULT 'Asia/Tehran',
    updated_at TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS notifications (
    id TEXT PRIMARY KEY,
    user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    property_id TEXT REFERENCES properties(id) ON DELETE SET NULL,
    saved_search_id TEXT REFERENCES user_saved_searches(id) ON DELETE SET NULL,
    event_type TEXT NOT NULL CHECK (event_type IN ('new_match', 'price_drop', 'status_change', 'general')),
    dedup_key TEXT NOT NULL,
    title TEXT NOT NULL,
    body TEXT NOT NULL,
    is_read INTEGER NOT NULL DEFAULT 0 CHECK (is_read IN (0, 1)),
    delivery_status TEXT NOT NULL DEFAULT 'created' CHECK (
        delivery_status IN ('created', 'deferred_quiet_hours', 'deferred_digest', 'sent', 'failed', 'token_invalid')
    ),
    attempts INTEGER NOT NULL DEFAULT 0,
    next_attempt_at TEXT,
    last_error TEXT,
    created_at TEXT NOT NULL,
    read_at TEXT,
    UNIQUE (user_id, dedup_key)
);

CREATE INDEX IF NOT EXISTS idx_user_sessions_user ON user_sessions(user_id);
CREATE INDEX IF NOT EXISTS idx_user_sessions_token ON user_sessions(token_hash);
CREATE INDEX IF NOT EXISTS idx_user_favorites_user ON user_favorites(user_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_user_saved_searches_user ON user_saved_searches(user_id, is_enabled);
CREATE INDEX IF NOT EXISTS idx_device_tokens_user ON device_tokens(user_id, invalidated_at);
CREATE INDEX IF NOT EXISTS idx_notifications_user_created ON notifications(user_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_notifications_delivery ON notifications(delivery_status, next_attempt_at);
