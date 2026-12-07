import { describe, it, beforeEach } from "node:test";
import assert from "node:assert/strict";
import worker from "../src/index.js";
import { hashPassword, needsPasswordRehash, verifyPassword } from "../src/auth/crypto.js";
import { NotificationEngine } from "../src/notifications/notificationEngine.js";
import { PushDeliveryClient } from "../src/notifications/fcmClient.js";
import { resetRateLimiterForTests } from "../src/middleware/security.js";
import { Env } from "../src/types/env.js";
import { applyMigrations, createSqliteD1Mock } from "./d1-mock.js";

function seedProperty(sqlite: ReturnType<typeof createSqliteD1Mock>["raw"], id = "prop-1", price = 5_000_000_000) {
  const now = "2026-12-07T00:00:00.000Z";
  sqlite
    .prepare(
      `INSERT OR REPLACE INTO properties (
        id, source, external_id, title, description, search_text, category,
        transaction_type, price, area, bedrooms, neighborhood_id, neighborhood_name,
        location_precision, lifecycle_status, published_at, first_seen_at, last_seen_at, created_at, updated_at
      ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)`
    )
    .run(
      id, "partner", id, "آپارتمان ۱۱۰ متری گلسار", "فول امکانات", "اپارتمان ۱۱۰ متری گلسار",
      "APARTMENT", "SALE", price, 110, 2, "golsar", "گلسار",
      "verified", "active", now, now, now, now, now
    );
}

describe("Phase 9 Backend E2E Hardening, Security & D1 Cascades", () => {
  let env: Env;
  let sqlite: ReturnType<typeof createSqliteD1Mock>["raw"];

  beforeEach(() => {
    resetRateLimiterForTests();
    const mock = createSqliteD1Mock();
    sqlite = mock.raw;
    applyMigrations(sqlite);
    seedProperty(sqlite);
    env = {
      DB: mock.db,
      ENVIRONMENT: "test",
      ALLOWED_ORIGINS: "https://ganjineh.ir",
      RATE_LIMIT_MAX_REQUESTS: "120",
      RATE_LIMIT_WINDOW_SECONDS: "60",
    };
  });

  it("uses versioned PBKDF2 hash format and upgrades legacy unprefixed hashes on login", async () => {
    const legacySalt = "00112233445566778899aabbccddeeff";
    const fullHash = await hashPassword("MyPass123!", legacySalt);
    assert.ok(fullHash.startsWith("pbkdf2_sha256:100000:"));
    assert.equal(needsPasswordRehash(fullHash), false);

    const legacyHexOnly = fullHash.split(":")[2];
    assert.equal(needsPasswordRehash(legacyHexOnly), true);
    assert.equal(await verifyPassword("MyPass123!", legacySalt, legacyHexOnly), true);

    const now = "2026-12-07T00:00:00.000Z";
    sqlite
      .prepare(
        `INSERT INTO users (id, identifier, identifier_type, password_hash, password_salt, display_name, contact_phone, created_at, updated_at)
         VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)`
      )
      .run("usr_legacy", "09110000001", "phone", legacyHexOnly, legacySalt, "کاربر قدیمی", "09110000001", now, now);

    const loginRes = await worker.fetch(
      new Request("https://api.test/api/v1/auth/login", {
        method: "POST",
        body: JSON.stringify({ identifier: "09110000001", password: "MyPass123!" }),
      }),
      env
    );
    assert.equal(loginRes.status, 200);

    const upgradedRow = sqlite
      .prepare("SELECT password_hash FROM users WHERE id = ?")
      .get("usr_legacy") as { password_hash: string };
    assert.ok(upgradedRow.password_hash.startsWith("pbkdf2_sha256:100000:"));
  });

  it("detects refresh-token reuse and revokes all user sessions", async () => {
    const regRes = await worker.fetch(
      new Request("https://api.test/api/v1/auth/register", {
        method: "POST",
        body: JSON.stringify({
          identifier: "09112223344",
          password: "StrongPassword123",
          displayName: "سارا",
        }),
      }),
      env
    );
    assert.equal(regRes.status, 201);
    const regBody = (await regRes.json()) as { data: { refreshToken: string } };
    const firstRefresh = regBody.data.refreshToken;

    // Legitimate rotation
    const refreshRes = await worker.fetch(
      new Request("https://api.test/api/v1/auth/refresh", {
        method: "POST",
        body: JSON.stringify({ refreshToken: firstRefresh }),
      }),
      env
    );
    assert.equal(refreshRes.status, 200);
    const rotatedBody = (await refreshRes.json()) as { data: { accessToken: string } };

    // Replay old refresh token -> triggers reuse detection and revokes rotated session too
    const replayRes = await worker.fetch(
      new Request("https://api.test/api/v1/auth/refresh", {
        method: "POST",
        body: JSON.stringify({ refreshToken: firstRefresh }),
      }),
      env
    );
    assert.equal(replayRes.status, 401);

    const meAfterReplay = await worker.fetch(
      new Request("https://api.test/api/v1/auth/me", {
        headers: { Authorization: `Bearer ${rotatedBody.data.accessToken}` },
      }),
      env
    );
    assert.equal(meAfterReplay.status, 401);
  });

  it("cascades account deletion across all 7 tables and invalidates old tokens", async () => {
    const regRes = await worker.fetch(
      new Request("https://api.test/api/v1/auth/register", {
        method: "POST",
        body: JSON.stringify({
          identifier: "09113334455",
          password: "StrongPassword123",
          displayName: "حذف شونده",
        }),
      }),
      env
    );
    const { data: session } = (await regRes.json()) as {
      data: { accessToken: string; user: { id: string } };
    };
    const headers = { Authorization: `Bearer ${session.accessToken}` };

    await worker.fetch(
      new Request("https://api.test/api/v1/favorites", {
        method: "POST",
        headers,
        body: JSON.stringify({ propertyId: "prop-1" }),
      }),
      env
    );
    await worker.fetch(
      new Request("https://api.test/api/v1/saved-searches", {
        method: "POST",
        headers,
        body: JSON.stringify({ title: "گلسار", filters: { neighborhood: "گلسار" } }),
      }),
      env
    );
    await worker.fetch(
      new Request("https://api.test/api/v1/devices/register", {
        method: "POST",
        headers,
        body: JSON.stringify({ fcmToken: "fcm-delete-test-token-1234567890" }),
      }),
      env
    );

    const delRes = await worker.fetch(
      new Request("https://api.test/api/v1/profile", { method: "DELETE", headers }),
      env
    );
    assert.equal(delRes.status, 200);

    for (const table of [
      "user_sessions",
      "user_favorites",
      "user_saved_searches",
      "device_tokens",
      "notification_preferences",
      "notifications",
    ]) {
      const countRow = sqlite
        .prepare(`SELECT COUNT(*) AS cnt FROM ${table} WHERE user_id = ?`)
        .get(session.user.id) as { cnt: number };
      assert.equal(countRow.cnt, 0, `${table} must have 0 rows after account deletion`);
    }

    const meAfterDelete = await worker.fetch(
      new Request("https://api.test/api/v1/auth/me", { headers }),
      env
    );
    assert.equal(meAfterDelete.status, 401);
  });

  it("handles empty datasets, malformed JSON, missing auth, and DB failure safely", async () => {
    // Missing auth
    const unauth = await worker.fetch(new Request("https://api.test/api/v1/favorites"), env);
    assert.equal(unauth.status, 401);

    // Malformed JSON
    const badJson = await worker.fetch(
      new Request("https://api.test/api/v1/auth/login", {
        method: "POST",
        body: "{bad-json",
      }),
      env
    );
    assert.equal(badJson.status, 400);

    // Register and check empty datasets
    const regRes = await worker.fetch(
      new Request("https://api.test/api/v1/auth/register", {
        method: "POST",
        body: JSON.stringify({
          identifier: "09114445566",
          password: "StrongPassword123",
          displayName: "تست",
        }),
      }),
      env
    );
    const { data: session } = (await regRes.json()) as { data: { accessToken: string } };
    const headers = { Authorization: `Bearer ${session.accessToken}` };

    const favEmpty = await worker.fetch(new Request("https://api.test/api/v1/favorites", { headers }), env);
    assert.equal(favEmpty.status, 200);
    const favJson = (await favEmpty.json()) as { data: { items: unknown[] } };
    assert.equal(favJson.data.items.length, 0);

    const notifEmpty = await worker.fetch(new Request("https://api.test/api/v1/notifications", { headers }), env);
    assert.equal(notifEmpty.status, 200);
    const notifJson = (await notifEmpty.json()) as { data: { items: unknown[]; unreadCount: number } };
    assert.equal(notifJson.data.items.length, 0);
    assert.equal(notifJson.data.unreadCount, 0);

    // DB failure returns sanitized 500
    const brokenEnv: Env = {
      ...env,
      DB: {
        prepare() {
          throw new Error("D1 simulated outage with internal path /secret/db");
        },
      } as unknown as D1Database,
    };
    const dbErrRes = await worker.fetch(new Request("https://api.test/api/v1/properties"), brokenEnv);
    assert.equal(dbErrRes.status, 500);
    const errText = await dbErrRes.text();
    assert.equal(errText.includes("/secret/db"), false);
  });

  it("deduplicates concurrent notification evaluations and enforces auth rate limiting", async () => {
    const regRes = await worker.fetch(
      new Request("https://api.test/api/v1/auth/register", {
        method: "POST",
        body: JSON.stringify({
          identifier: "09115556677",
          password: "StrongPassword123",
          displayName: "همزمانی",
        }),
      }),
      env
    );
    const { data: session } = (await regRes.json()) as { data: { accessToken: string; user: { id: string } } };
    const headers = { Authorization: `Bearer ${session.accessToken}` };

    await worker.fetch(
      new Request("https://api.test/api/v1/saved-searches", {
        method: "POST",
        headers,
        body: JSON.stringify({ title: "گلسار", filters: { neighborhood: "گلسار" } }),
      }),
      env
    );

    const engine = new NotificationEngine(env.DB);
    const evalInput = {
      property: {
        id: "prop-1",
        title: "آپارتمان ۱۱۰ متری گلسار",
        description: "فول امکانات",
        category: "APARTMENT",
        transactionType: "SALE",
        priceToman: 5_000_000_000,
        areaSqm: 110,
        bedrooms: 2,
        neighborhoodName: "گلسار",
        lifecycleStatus: "active",
      },
      isNewListing: true,
    };

    await Promise.all([
      engine.evaluatePropertyEvents(evalInput),
      engine.evaluatePropertyEvents(evalInput),
      engine.evaluatePropertyEvents(evalInput),
    ]);

    const notifCount = sqlite
      .prepare("SELECT COUNT(*) AS cnt FROM notifications WHERE user_id = ?")
      .get(session.user.id) as { cnt: number };
    assert.equal(notifCount.cnt, 1);

    // CORS preflight includes Phase 8 write methods
    const preflight = await worker.fetch(
      new Request("https://api.test/api/v1/profile", {
        method: "OPTIONS",
        headers: { Origin: "https://ganjineh.ir" },
      }),
      env
    );
    assert.equal(preflight.status, 204);
    assert.ok(preflight.headers.get("Access-Control-Allow-Methods")?.includes("DELETE"));

    // Auth brute-force throttling triggers 429 before global 120 limit
    let saw429 = false;
    for (let i = 0; i < 25; i++) {
      const res = await worker.fetch(
        new Request("https://api.test/api/v1/auth/login", {
          method: "POST",
          headers: { "CF-Connecting-IP": "198.51.100.42" },
          body: JSON.stringify({ identifier: "09115556677", password: "wrong" }),
        }),
        env
      );
      if (res.status === 429) {
        saw429 = true;
        break;
      }
    }
    assert.equal(saw429, true);
  });
});
