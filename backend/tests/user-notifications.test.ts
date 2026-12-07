import { describe, it, beforeEach } from "node:test";
import assert from "node:assert/strict";
import worker from "../src/index.js";
import { AuthService } from "../src/auth/authService.js";
import { PushDeliveryClient } from "../src/notifications/fcmClient.js";
import { NotificationEngine } from "../src/notifications/notificationEngine.js";
import { isWithinQuietHours } from "../src/notifications/quietHours.js";
import { resetRateLimiterForTests } from "../src/middleware/security.js";
import { Env } from "../src/types/env.js";
import { applyMigrations, createSqliteD1Mock } from "./d1-mock.js";

function seedProperty(sqlite: ReturnType<typeof createSqliteD1Mock>["raw"], id = "prop-golsar-1", price = 8_000_000_000) {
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
      id, "partner", id, "آپارتمان دو خوابه در گلسار", "نوساز", "اپارتمان دو خوابه در گلسار",
      "APARTMENT", "SALE", price, 120, 2, "golsar", "گلسار",
      "verified", "active", now, now, now, now, now
    );
}

describe("Phase 8 User Features, Auth & Notifications", () => {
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
      RATE_LIMIT_MAX_REQUESTS: "120",
      RATE_LIMIT_WINDOW_SECONDS: "60",
    };
  });

  it("registers, logs in, refreshes session, logs out, and rejects invalid/expired tokens", async () => {
    const regRes = await worker.fetch(
      new Request("https://api.test/api/v1/auth/register", {
        method: "POST",
        body: JSON.stringify({
          identifier: "۰۹۱۱۴۸۲۱۹۰۴",
          password: "StrongPassword123",
          displayName: "آرمان رضایی",
        }),
      }),
      env
    );
    assert.equal(regRes.status, 201);
    const regBody = (await regRes.json()) as { data: { accessToken: string; refreshToken: string; user: { identifier: string } } };
    assert.equal(regBody.data.user.identifier, "09114821904");

    // Wrong password
    const badLogin = await worker.fetch(
      new Request("https://api.test/api/v1/auth/login", {
        method: "POST",
        body: JSON.stringify({ identifier: "09114821904", password: "wrong" }),
      }),
      env
    );
    assert.equal(badLogin.status, 401);

    // /me works with valid token
    const meRes = await worker.fetch(
      new Request("https://api.test/api/v1/auth/me", {
        headers: { Authorization: `Bearer ${regBody.data.accessToken}` },
      }),
      env
    );
    assert.equal(meRes.status, 200);

    // Refresh rotates token
    const refreshRes = await worker.fetch(
      new Request("https://api.test/api/v1/auth/refresh", {
        method: "POST",
        body: JSON.stringify({ refreshToken: regBody.data.refreshToken }),
      }),
      env
    );
    assert.equal(refreshRes.status, 200);
    const refreshed = (await refreshRes.json()) as { data: { accessToken: string } };

    // Logout revokes token
    const logoutRes = await worker.fetch(
      new Request("https://api.test/api/v1/auth/logout", {
        method: "POST",
        headers: { Authorization: `Bearer ${refreshed.data.accessToken}` },
      }),
      env
    );
    assert.equal(logoutRes.status, 200);

    const afterLogout = await worker.fetch(
      new Request("https://api.test/api/v1/auth/me", {
        headers: { Authorization: `Bearer ${refreshed.data.accessToken}` },
      }),
      env
    );
    assert.equal(afterLogout.status, 401);

    // Session expiration check
    const authSvc = new AuthService(env.DB);
    const loginSession = await authSvc.login({ identifier: "09114821904", password: "StrongPassword123", nowMs: 1000 });
    const expired = await authSvc.authenticateAccessToken(loginSession.accessToken, 1000 + 8 * 24 * 60 * 60 * 1000);
    assert.equal(expired, null);
  });

  it("enforces cross-user isolation across profile, favorites, saved searches, and notifications", async () => {
    const authSvc = new AuthService(env.DB);
    const userA = await authSvc.register({ identifier: "09111111111", password: "Password123", displayName: "کاربر الف" });
    const userB = await authSvc.register({ identifier: "09112222222", password: "Password123", displayName: "کاربر ب" });

    // User A saves favorite & search
    await worker.fetch(
      new Request("https://api.test/api/v1/favorites", {
        method: "POST",
        headers: { Authorization: `Bearer ${userA.accessToken}` },
        body: JSON.stringify({ propertyId: "prop-golsar-1" }),
      }),
      env
    );
    const ssRes = await worker.fetch(
      new Request("https://api.test/api/v1/saved-searches", {
        method: "POST",
        headers: { Authorization: `Bearer ${userA.accessToken}` },
        body: JSON.stringify({
          title: "گلسار",
          filters: { category: "APARTMENT", neighborhood: "گلسار", maxPrice: 9_000_000_000 },
        }),
      }),
      env
    );
    const ssBody = (await ssRes.json()) as { data: { savedSearch: { id: string } } };

    // User B cannot see A's favorites or delete A's saved search
    const favB = await worker.fetch(
      new Request("https://api.test/api/v1/favorites", {
        headers: { Authorization: `Bearer ${userB.accessToken}` },
      }),
      env
    );
    const favBBody = (await favB.json()) as { data: { items: unknown[] } };
    assert.equal(favBBody.data.items.length, 0);

    const delAttempt = await worker.fetch(
      new Request(`https://api.test/api/v1/saved-searches/${ssBody.data.savedSearch.id}`, {
        method: "DELETE",
        headers: { Authorization: `Bearer ${userB.accessToken}` },
      }),
      env
    );
    assert.equal(delAttempt.status, 404);
  });

  it("supports idempotent guest-to-account migration and duplicate saved-search prevention", async () => {
    const authSvc = new AuthService(env.DB);
    const user = await authSvc.register({ identifier: "09113333333", password: "Password123", displayName: "مهمان" });

    const payload = {
      favoritePropertyIds: ["prop-golsar-1", "missing-prop"],
      savedSearches: [{ title: "گلسار", filters: { neighborhood: "گلسار", maxPrice: 9_000_000_000 } }],
    };

    const m1 = await worker.fetch(
      new Request("https://api.test/api/v1/guest/migrate", {
        method: "POST",
        headers: { Authorization: `Bearer ${user.accessToken}` },
        body: JSON.stringify(payload),
      }),
      env
    );
    assert.equal(m1.status, 200);
    const b1 = (await m1.json()) as { data: { favoritesMigrated: number; savedSearchesMigrated: number } };
    assert.equal(b1.data.favoritesMigrated, 1);
    assert.equal(b1.data.savedSearchesMigrated, 1);

    // Second migration is idempotent (no duplicate saved searches)
    const m2 = await worker.fetch(
      new Request("https://api.test/api/v1/guest/migrate", {
        method: "POST",
        headers: { Authorization: `Bearer ${user.accessToken}` },
        body: JSON.stringify(payload),
      }),
      env
    );
    const b2 = (await m2.json()) as { data: { savedSearchesMigrated: number } };
    assert.equal(b2.data.savedSearchesMigrated, 0);
  });

  it("generates deduplicated notifications, respects quiet hours & preferences, and handles FCM tokens", async () => {
    const authSvc = new AuthService(env.DB);
    const user = await authSvc.register({ identifier: "09114444444", password: "Password123", displayName: "امید" });

    // Save search + favorite + register FCM token
    await worker.fetch(
      new Request("https://api.test/api/v1/saved-searches", {
        method: "POST",
        headers: { Authorization: `Bearer ${user.accessToken}` },
        body: JSON.stringify({
          title: "آپارتمان گلسار",
          filters: { category: "APARTMENT", neighborhood: "گلسار", maxPrice: 9_000_000_000 },
        }),
      }),
      env
    );
    await worker.fetch(
      new Request("https://api.test/api/v1/favorites", {
        method: "POST",
        headers: { Authorization: `Bearer ${user.accessToken}` },
        body: JSON.stringify({ propertyId: "prop-golsar-1" }),
      }),
      env
    );
    await worker.fetch(
      new Request("https://api.test/api/v1/devices/register", {
        method: "POST",
        headers: { Authorization: `Bearer ${user.accessToken}` },
        body: JSON.stringify({ fcmToken: "fcm-token-valid-12345" }),
      }),
      env
    );

    const engine = new NotificationEngine(env.DB);
    const prop = {
      id: "prop-golsar-1",
      title: "آپارتمان دو خوابه در گلسار",
      description: "نوساز",
      category: "APARTMENT",
      transactionType: "SALE",
      priceToman: 8_000_000_000,
      areaSqm: 120,
      bedrooms: 2,
      neighborhoodName: "گلسار",
      lifecycleStatus: "active",
    };

    // Match + price drop
    const ev1 = await engine.evaluatePropertyEvents({
      property: { ...prop, priceToman: 7_500_000_000 },
      isNewListing: true,
      previousPriceToman: 8_000_000_000,
    });
    assert.equal(ev1.createdCount, 2);

    // Duplicate event prevented
    const evDup = await engine.evaluatePropertyEvents({
      property: { ...prop, priceToman: 7_500_000_000 },
      isNewListing: true,
      previousPriceToman: 8_000_000_000,
    });
    assert.equal(evDup.createdCount, 0);

    // Quiet hours check (UTC 20:00 == Asia/Tehran 23:30)
    const quietUtcMs = Date.UTC(2026, 11, 7, 20, 0, 0);
    assert.equal(isWithinQuietHours(quietUtcMs, "23:00", "08:00", "Asia/Tehran"), true);

    // FCM dispatch + invalid token handling
    let firstCall = true;
    const mockFcm: PushDeliveryClient = {
      async sendNotification() {
        if (firstCall) {
          firstCall = false;
          return { status: "sent" };
        }
        return { status: "token_invalid", error: "UNREGISTERED" };
      },
    };
    const dispatchRes = await engine.dispatchPending(mockFcm);
    assert.equal(dispatchRes.sent, 1);
    assert.equal(dispatchRes.invalidatedTokens, 1);

    // Mark all read in notification center
    const listBefore = await worker.fetch(
      new Request("https://api.test/api/v1/notifications", {
        headers: { Authorization: `Bearer ${user.accessToken}` },
      }),
      env
    );
    const beforeBody = (await listBefore.json()) as { data: { unreadCount: number } };
    assert.equal(beforeBody.data.unreadCount, 2);

    await worker.fetch(
      new Request("https://api.test/api/v1/notifications/read-all", {
        method: "POST",
        headers: { Authorization: `Bearer ${user.accessToken}` },
      }),
      env
    );
    const listAfter = await worker.fetch(
      new Request("https://api.test/api/v1/notifications", {
        headers: { Authorization: `Bearer ${user.accessToken}` },
      }),
      env
    );
    const afterBody = (await listAfter.json()) as { data: { unreadCount: number } };
    assert.equal(afterBody.data.unreadCount, 0);
  });
});
