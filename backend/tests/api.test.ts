import { describe, it, beforeEach } from "node:test";
import assert from "node:assert/strict";
import worker from "../src/index.js";
import { Env } from "../src/types/env.js";
import { normalizePersianText } from "../src/utils/persian.js";
import { resetRateLimiterForTests } from "../src/middleware/security.js";
import { applyMigrations, createSqliteD1Mock } from "./d1-mock.js";

function seedTestProperties(sqlite: ReturnType<typeof createSqliteD1Mock>["raw"]): void {
  const now = "2026-12-07T00:00:00.000Z";
  const insertProp = sqlite.prepare(`
    INSERT INTO properties (
      id, source, external_id, title, description, search_text, category,
      transaction_type, price, deposit, rent, area, bedrooms, construction_year,
      floor, total_floors, neighborhood_id, neighborhood_name, address,
      latitude, longitude, location_precision, published_at, first_seen_at,
      last_seen_at, verification_status, is_sample_data, is_featured,
      is_comparable, created_at, updated_at
    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
  `);

  const rows = [
    [
      "test-1", "test_fixture", "ext-1",
      "آپارتمان مدرن در گلسار",
      "آپارتمان دو خوابه نوساز در بلوار سمیه گلسار با پارکینگ و آسانسور",
      normalizePersianText("آپارتمان مدرن در گلسار آپارتمان دو خوابه نوساز در بلوار سمیه گلسار با پارکینگ و آسانسور گلسار"),
      "APARTMENT", "SALE", 8500000000, null, null, 120, 2, 1402, 3, 5,
      "golsar", "گلسار، بلوار سمیه", null, 37.295, 49.575, "verified",
      "2026-12-07T00:00:00.000Z", now, now, "verified", 0, 1, 1, now, now,
    ],
    [
      "test-2", "test_fixture", "ext-2",
      "ویلای معمارانه در دیلمان",
      "ویلای حیاط‌دار سه خوابه در شهرک دیلمان رشت",
      normalizePersianText("ویلای معمارانه در دیلمان ویلای حیاط دار سه خوابه در شهرک دیلمان رشت دیلمان"),
      "HOUSE_VILLA", "SALE", 12400000000, null, null, 240, 3, 1400, null, null,
      "deylaman", "دیلمان، رشت", null, 37.302, 49.589, "approximate",
      "2026-12-05T00:00:00.000Z", now, now, "unverified", 0, 1, 0, now, now,
    ],
    [
      "test-3", "test_fixture", "ext-3",
      "آپارتمان نورگیر در منظریه",
      "واحد دو خوابه نزدیک پارک منظریه رشت",
      normalizePersianText("آپارتمان نورگیر در منظریه واحد دو خوابه نزدیک پارک منظریه رشت منظریه"),
      "APARTMENT", "SALE", 6200000000, null, null, 95, 2, 1399, 2, 4,
      "manzarieh", "منظریه، رشت", null, null, null, "unavailable",
      "2026-12-06T00:00:00.000Z", now, now, "unverified", 0, 0, 1, now, now,
    ],
  ];

  for (const r of rows) {
    insertProp.run(...(r as never[]));
  }

  sqlite
    .prepare("INSERT INTO property_images (property_id, image_url, sort_order, is_primary) VALUES (?, ?, ?, ?)")
    .run("test-1", "https://example.com/1.jpg", 0, 1);
  sqlite
    .prepare("INSERT INTO property_features (property_id, feature_name) VALUES (?, ?)")
    .run("test-1", "آسانسور");
}

describe("Ganjineh Backend API v1", () => {
  let env: Env;
  let sqlite: ReturnType<typeof createSqliteD1Mock>["raw"];

  beforeEach(() => {
    resetRateLimiterForTests();
    const mock = createSqliteD1Mock();
    sqlite = mock.raw;
    applyMigrations(sqlite);
    seedTestProperties(sqlite);
    env = {
      DB: mock.db,
      ENVIRONMENT: "test",
      ALLOWED_ORIGINS: "http://localhost:8787,http://10.0.2.2:8787",
      RATE_LIMIT_MAX_REQUESTS: "120",
      RATE_LIMIT_WINDOW_SECONDS: "60",
    };
  });

  it("GET /api/v1/health returns ok and database status", async () => {
    const res = await worker.fetch(new Request("https://api.test/api/v1/health"), env);
    assert.equal(res.status, 200);
    const body = (await res.json()) as { ok: boolean; data: { status: string; database: boolean } };
    assert.equal(body.ok, true);
    assert.equal(body.data.status, "ok");
    assert.equal(body.data.database, true);
  });

  it("GET /api/v1/neighborhoods returns seeded Rasht neighborhoods with listing counts", async () => {
    const res = await worker.fetch(new Request("https://api.test/api/v1/neighborhoods"), env);
    assert.equal(res.status, 200);
    const body = (await res.json()) as { ok: boolean; data: Array<{ id: string; listingCount: number }> };
    assert.equal(body.ok, true);
    assert.equal(body.data.length, 8);
    const golsar = body.data.find((n) => n.id === "golsar");
    assert.equal(golsar?.listingCount, 1);
  });

  it("GET /api/v1/properties supports pagination, sorting, and combined filters", async () => {
    const res = await worker.fetch(
      new Request("https://api.test/api/v1/properties?category=آپارتمان&sort=CHEAPEST&page=1&limit=1"),
      env
    );
    assert.equal(res.status, 200);
    const body = (await res.json()) as {
      ok: boolean;
      data: { items: Array<{ id: string }>; total: number; hasMore: boolean };
    };
    assert.equal(body.data.total, 2);
    assert.equal(body.data.hasMore, true);
    assert.equal(body.data.items[0].id, "test-3");
  });

  it("GET /api/v1/search normalizes Arabic/Persian characters and Persian digits", async () => {
    const url = new URL("https://api.test/api/v1/search");
    url.searchParams.set("q", "آپارتمان گلسار");
    url.searchParams.set("minPrice", "۸۰۰۰۰۰۰۰۰۰");
    const res = await worker.fetch(new Request(url.toString()), env);
    assert.equal(res.status, 200);
    const body = (await res.json()) as { ok: boolean; data: { items: Array<{ id: string }> } };
    assert.equal(body.data.items.length, 1);
    assert.equal(body.data.items[0].id, "test-1");
  });

  it("GET /api/v1/properties/featured and /latest return expected subsets", async () => {
    const featuredRes = await worker.fetch(new Request("https://api.test/api/v1/properties/featured"), env);
    assert.equal(featuredRes.status, 200);
    const featuredBody = (await featuredRes.json()) as { data: { items: Array<{ isFeatured: boolean }> } };
    assert.equal(featuredBody.data.items.length, 2);
    assert.ok(featuredBody.data.items.every((p) => p.isFeatured));

    const latestRes = await worker.fetch(new Request("https://api.test/api/v1/properties/latest?limit=2"), env);
    assert.equal(latestRes.status, 200);
    const latestBody = (await latestRes.json()) as { data: { items: Array<{ id: string }> } };
    assert.equal(latestBody.data.items[0].id, "test-1");
  });

  it("GET /api/v1/properties/:id returns hydrated property and masks unavailable coordinates", async () => {
    const res1 = await worker.fetch(new Request("https://api.test/api/v1/properties/test-1"), env);
    assert.equal(res1.status, 200);
    const body1 = (await res1.json()) as {
      data: { id: string; images: string[]; features: string[]; locationPrecision: string };
    };
    assert.deepEqual(body1.data.images, ["https://example.com/1.jpg"]);
    assert.deepEqual(body1.data.features, ["آسانسور"]);
    assert.equal(body1.data.locationPrecision, "verified");

    const res3 = await worker.fetch(new Request("https://api.test/api/v1/properties/test-3"), env);
    const body3 = (await res3.json()) as {
      data: { latitude: number | null; longitude: number | null; locationPrecision: string };
    };
    assert.equal(body3.data.locationPrecision, "unavailable");
    assert.equal(body3.data.latitude, null);
    assert.equal(body3.data.longitude, null);
  });

  it("returns 400 for invalid query parameters and 404 for missing properties", async () => {
    const badRange = await worker.fetch(
      new Request("https://api.test/api/v1/properties?minPrice=5000&maxPrice=1000"),
      env
    );
    assert.equal(badRange.status, 400);

    const badId = await worker.fetch(new Request("https://api.test/api/v1/properties/invalid$id!"), env);
    assert.equal(badId.status, 400);

    const missing = await worker.fetch(new Request("https://api.test/api/v1/properties/nonexistent-99"), env);
    assert.equal(missing.status, 404);
  });

  it("enforces explicit CORS origins and rate limiting", async () => {
    const allowedReq = new Request("https://api.test/api/v1/health", {
      headers: { Origin: "http://10.0.2.2:8787" },
    });
    const allowedRes = await worker.fetch(allowedReq, env);
    assert.equal(allowedRes.headers.get("Access-Control-Allow-Origin"), "http://10.0.2.2:8787");

    const disallowedReq = new Request("https://api.test/api/v1/health", {
      headers: { Origin: "https://evil.example.com" },
    });
    const disallowedRes = await worker.fetch(disallowedReq, env);
    assert.equal(disallowedRes.headers.get("Access-Control-Allow-Origin"), null);

    env.RATE_LIMIT_MAX_REQUESTS = "2";
    resetRateLimiterForTests();
    await worker.fetch(new Request("https://api.test/api/v1/health"), env);
    await worker.fetch(new Request("https://api.test/api/v1/health"), env);
    const limited = await worker.fetch(new Request("https://api.test/api/v1/health"), env);
    assert.equal(limited.status, 429);
  });
});
