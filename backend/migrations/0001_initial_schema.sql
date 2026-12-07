-- 0001_initial_schema.sql
-- Normalized Cloudflare D1 schema for Ganjineh (Rasht Real Estate)

PRAGMA foreign_keys = ON;

CREATE TABLE IF NOT EXISTS neighborhoods (
    id TEXT PRIMARY KEY,
    city TEXT NOT NULL DEFAULT 'rasht',
    name_fa TEXT NOT NULL,
    name_normalized TEXT NOT NULL,
    latitude REAL,
    longitude REAL,
    image_url TEXT,
    created_at TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS properties (
    id TEXT PRIMARY KEY,
    source TEXT NOT NULL,
    external_id TEXT,
    title TEXT NOT NULL,
    description TEXT NOT NULL DEFAULT '',
    search_text TEXT NOT NULL DEFAULT '',
    category TEXT NOT NULL CHECK (category IN ('APARTMENT', 'HOUSE_VILLA', 'LAND', 'SHOP_COMMERCIAL', 'OFFICE', 'OTHER')),
    transaction_type TEXT NOT NULL CHECK (transaction_type IN ('SALE', 'RENT', 'PRE_SALE')),
    price INTEGER,
    deposit INTEGER,
    rent INTEGER,
    area INTEGER NOT NULL CHECK (area >= 0),
    bedrooms INTEGER NOT NULL DEFAULT 0 CHECK (bedrooms >= 0),
    construction_year INTEGER,
    floor INTEGER,
    total_floors INTEGER,
    neighborhood_id TEXT REFERENCES neighborhoods(id) ON DELETE SET NULL,
    neighborhood_name TEXT NOT NULL DEFAULT '',
    address TEXT,
    latitude REAL,
    longitude REAL,
    location_precision TEXT NOT NULL DEFAULT 'unavailable' CHECK (location_precision IN ('verified', 'approximate', 'unavailable')),
    published_at TEXT NOT NULL,
    first_seen_at TEXT NOT NULL,
    last_seen_at TEXT NOT NULL,
    verification_status TEXT NOT NULL DEFAULT 'unverified',
    is_sample_data INTEGER NOT NULL DEFAULT 0 CHECK (is_sample_data IN (0, 1)),
    is_featured INTEGER NOT NULL DEFAULT 0 CHECK (is_featured IN (0, 1)),
    is_comparable INTEGER NOT NULL DEFAULT 0 CHECK (is_comparable IN (0, 1)),
    created_at TEXT NOT NULL,
    updated_at TEXT NOT NULL,
    UNIQUE(source, external_id)
);

CREATE TABLE IF NOT EXISTS property_images (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    property_id TEXT NOT NULL REFERENCES properties(id) ON DELETE CASCADE,
    image_url TEXT NOT NULL,
    sort_order INTEGER NOT NULL DEFAULT 0,
    is_primary INTEGER NOT NULL DEFAULT 0 CHECK (is_primary IN (0, 1))
);

CREATE TABLE IF NOT EXISTS property_features (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    property_id TEXT NOT NULL REFERENCES properties(id) ON DELETE CASCADE,
    feature_name TEXT NOT NULL,
    UNIQUE(property_id, feature_name)
);

-- Prepared schema for Phase 8 saved searches (no auth required in Phase 4)
CREATE TABLE IF NOT EXISTS saved_searches (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    client_key TEXT NOT NULL,
    title TEXT NOT NULL,
    query TEXT NOT NULL DEFAULT '',
    category TEXT NOT NULL DEFAULT 'ALL',
    transaction_type TEXT NOT NULL DEFAULT 'ALL',
    min_price INTEGER,
    max_price INTEGER,
    min_area INTEGER,
    max_area INTEGER,
    min_bedrooms INTEGER,
    neighborhood_id TEXT REFERENCES neighborhoods(id) ON DELETE SET NULL,
    sort_option TEXT NOT NULL DEFAULT 'NEWEST',
    created_at TEXT NOT NULL
);

-- Performance indexes
CREATE INDEX IF NOT EXISTS idx_neighborhoods_city ON neighborhoods(city);
CREATE INDEX IF NOT EXISTS idx_neighborhoods_norm ON neighborhoods(name_normalized);
CREATE INDEX IF NOT EXISTS idx_properties_category ON properties(category);
CREATE INDEX IF NOT EXISTS idx_properties_transaction ON properties(transaction_type);
CREATE INDEX IF NOT EXISTS idx_properties_neighborhood ON properties(neighborhood_id);
CREATE INDEX IF NOT EXISTS idx_properties_price ON properties(price);
CREATE INDEX IF NOT EXISTS idx_properties_area ON properties(area);
CREATE INDEX IF NOT EXISTS idx_properties_bedrooms ON properties(bedrooms);
CREATE INDEX IF NOT EXISTS idx_properties_published_at ON properties(published_at DESC);
CREATE INDEX IF NOT EXISTS idx_properties_featured ON properties(is_featured, published_at DESC);
CREATE INDEX IF NOT EXISTS idx_property_images_prop ON property_images(property_id, sort_order);
CREATE INDEX IF NOT EXISTS idx_property_features_prop ON property_features(property_id);
CREATE INDEX IF NOT EXISTS idx_saved_searches_client ON saved_searches(client_key);
