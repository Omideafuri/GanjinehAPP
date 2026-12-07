import { generateRandomHex } from "../auth/crypto.js";
import { SavedSearchFiltersInput } from "../services/userFeaturesService.js";
import { normalizePersianText } from "../utils/persian.js";
import { PushDeliveryClient } from "./fcmClient.js";
import { computeNextAttemptAfterQuietHours, isWithinQuietHours } from "./quietHours.js";

export interface EvaluableProperty {
  id: string;
  title: string;
  description: string;
  category: string;
  transactionType: string;
  priceToman: number | null;
  areaSqm: number;
  bedrooms: number;
  neighborhoodName: string;
  lifecycleStatus: string;
}

interface SavedSearchRow {
  id: string;
  user_id: string;
  title: string;
  filters_json: string;
  frequency: "instant" | "daily_digest" | "disabled";
}

interface PrefRow {
  new_matches_enabled: number;
  price_drops_enabled: number;
  status_updates_enabled: number;
  general_enabled: number;
  frequency: "instant" | "daily_digest" | "disabled";
  quiet_hours_enabled: number;
  quiet_start_hhmm: string;
  quiet_end_hhmm: string;
  timezone: string;
}

export function matchesSavedSearchFilters(
  property: EvaluableProperty,
  filters: SavedSearchFiltersInput
): boolean {
  if (filters.category && filters.category !== "ALL" && property.category !== filters.category) {
    return false;
  }
  if (
    filters.transactionType &&
    filters.transactionType !== "ALL" &&
    property.transactionType !== filters.transactionType
  ) {
    return false;
  }
  if (filters.minPrice != null && (property.priceToman === null || property.priceToman < filters.minPrice)) {
    return false;
  }
  if (filters.maxPrice != null && (property.priceToman === null || property.priceToman > filters.maxPrice)) {
    return false;
  }
  if (filters.minArea != null && property.areaSqm < filters.minArea) {
    return false;
  }
  if (filters.maxArea != null && property.areaSqm > filters.maxArea) {
    return false;
  }
  if (filters.minBedrooms != null && property.bedrooms < filters.minBedrooms) {
    return false;
  }
  if (filters.neighborhood && filters.neighborhood.trim().length > 0) {
    const normHood = normalizePersianText(property.neighborhoodName);
    const normTarget = normalizePersianText(filters.neighborhood);
    if (!normHood.includes(normTarget)) return false;
  }
  if (filters.query && filters.query.trim().length > 0) {
    const tokens = normalizePersianText(filters.query).split(" ").filter(Boolean);
    const hay = normalizePersianText(`${property.title} ${property.description} ${property.neighborhoodName}`);
    if (!tokens.every((t) => hay.includes(t))) return false;
  }
  return true;
}

export class NotificationEngine {
  constructor(private readonly db: D1Database) {}

  async evaluatePropertyEvents(params: {
    property: EvaluableProperty;
    isNewListing: boolean;
    previousPriceToman?: number | null;
    previousLifecycleStatus?: string | null;
    nowMs?: number;
  }): Promise<{ createdCount: number }> {
    const nowMs = params.nowMs ?? Date.now();
    const nowIso = new Date(nowMs).toISOString();
    let createdCount = 0;

    // 1. New property matching enabled saved searches
    if (params.isNewListing && params.property.lifecycleStatus === "active") {
      const searches = await this.db
        .prepare(
          `SELECT id, user_id, title, filters_json, frequency
           FROM user_saved_searches
           WHERE is_enabled = 1 AND frequency != 'disabled'`
        )
        .all<SavedSearchRow>();

      for (const s of searches.results ?? []) {
        const filters = JSON.parse(s.filters_json) as SavedSearchFiltersInput;
        if (!matchesSavedSearchFilters(params.property, filters)) continue;

        const inserted = await this.createNotificationForUser({
          userId: s.user_id,
          propertyId: params.property.id,
          savedSearchId: s.id,
          eventType: "new_match",
          dedupKey: `match:${s.id}:${params.property.id}`,
          title: "ملک جدید مطابق جستجوی شما",
          body: `ملک جدید مطابق جستجوی شما در ${params.property.neighborhoodName || "رشت"} پیدا شد.`,
          searchFrequency: s.frequency,
          nowMs,
          nowIso,
        });
        if (inserted) createdCount++;

        await this.db
          .prepare("UPDATE user_saved_searches SET last_evaluated_at = ? WHERE id = ?")
          .bind(nowIso, s.id)
          .run();
      }
    }

    // 2. Price reduction on favorited property
    if (
      params.previousPriceToman != null &&
      params.property.priceToman != null &&
      params.property.priceToman < params.previousPriceToman
    ) {
      const favUsers = await this.db
        .prepare("SELECT user_id FROM user_favorites WHERE property_id = ?")
        .bind(params.property.id)
        .all<{ user_id: string }>();

      for (const u of favUsers.results ?? []) {
        const inserted = await this.createNotificationForUser({
          userId: u.user_id,
          propertyId: params.property.id,
          savedSearchId: null,
          eventType: "price_drop",
          dedupKey: `price_drop:${params.property.id}:${params.property.priceToman}`,
          title: "کاهش قیمت ملک موردعلاقه",
          body: "قیمت یکی از ملک‌های موردعلاقه شما کاهش یافت.",
          nowMs,
          nowIso,
        });
        if (inserted) createdCount++;
      }
    }

    // 3. Verified status change to unavailable on favorited property
    if (
      params.previousLifecycleStatus &&
      params.previousLifecycleStatus !== "unavailable" &&
      params.property.lifecycleStatus === "unavailable"
    ) {
      const favUsers = await this.db
        .prepare("SELECT user_id FROM user_favorites WHERE property_id = ?")
        .bind(params.property.id)
        .all<{ user_id: string }>();

      for (const u of favUsers.results ?? []) {
        const inserted = await this.createNotificationForUser({
          userId: u.user_id,
          propertyId: params.property.id,
          savedSearchId: null,
          eventType: "status_change",
          dedupKey: `status:${params.property.id}:unavailable`,
          title: "تغییر وضعیت آگهی",
          body: "آگهی ذخیره‌شده دیگر در دسترس نیست.",
          nowMs,
          nowIso,
        });
        if (inserted) createdCount++;
      }
    }

    return { createdCount };
  }

  private async createNotificationForUser(params: {
    userId: string;
    propertyId: string | null;
    savedSearchId: string | null;
    eventType: "new_match" | "price_drop" | "status_change" | "general";
    dedupKey: string;
    title: string;
    body: string;
    searchFrequency?: "instant" | "daily_digest" | "disabled";
    nowMs: number;
    nowIso: string;
  }): Promise<boolean> {
    const prefs = await this.db
      .prepare("SELECT * FROM notification_preferences WHERE user_id = ? LIMIT 1")
      .bind(params.userId)
      .first<PrefRow>();

    if (prefs) {
      if (prefs.frequency === "disabled") return false;
      if (params.eventType === "new_match" && prefs.new_matches_enabled !== 1) return false;
      if (params.eventType === "price_drop" && prefs.price_drops_enabled !== 1) return false;
      if (params.eventType === "status_change" && prefs.status_updates_enabled !== 1) return false;
      if (params.eventType === "general" && prefs.general_enabled !== 1) return false;
    }

    const effectiveFreq = params.searchFrequency ?? prefs?.frequency ?? "instant";
    if (effectiveFreq === "disabled") return false;

    let deliveryStatus = "created";
    let nextAttemptAt: string | null = params.nowIso;

    if (effectiveFreq === "daily_digest") {
      deliveryStatus = "deferred_digest";
      nextAttemptAt = new Date(params.nowMs + 24 * 60 * 60 * 1000).toISOString();
    } else if (
      prefs?.quiet_hours_enabled === 1 &&
      isWithinQuietHours(params.nowMs, prefs.quiet_start_hhmm, prefs.quiet_end_hhmm, prefs.timezone)
    ) {
      deliveryStatus = "deferred_quiet_hours";
      nextAttemptAt = computeNextAttemptAfterQuietHours(
        params.nowMs,
        prefs.quiet_end_hhmm,
        prefs.timezone
      );
    }

    const id = `ntf_${generateRandomHex(10)}`;
    const res = await this.db
      .prepare(
        `INSERT OR IGNORE INTO notifications (
          id, user_id, property_id, saved_search_id, event_type, dedup_key,
          title, body, is_read, delivery_status, attempts, next_attempt_at, created_at
        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, 0, ?, 0, ?, ?)`
      )
      .bind(
        id,
        params.userId,
        params.propertyId,
        params.savedSearchId,
        params.eventType,
        params.dedupKey,
        params.title,
        params.body,
        deliveryStatus,
        nextAttemptAt,
        params.nowIso
      )
      .run();

    return Number(res.meta?.changes ?? 0) > 0;
  }

  async dispatchPending(
    pushClient: PushDeliveryClient,
    nowMs = Date.now(),
    batchSize = 25
  ): Promise<{ sent: number; failed: number; invalidatedTokens: number }> {
    const nowIso = new Date(nowMs).toISOString();
    const pending = await this.db
      .prepare(
        `SELECT id, user_id, property_id, title, body, attempts
         FROM notifications
         WHERE delivery_status IN ('created', 'deferred_quiet_hours', 'failed')
           AND attempts < 3
           AND (next_attempt_at IS NULL OR next_attempt_at <= ?)
         ORDER BY created_at ASC
         LIMIT ?`
      )
      .bind(nowIso, batchSize)
      .all<{
        id: string;
        user_id: string;
        property_id: string | null;
        title: string;
        body: string;
        attempts: number;
      }>();

    let sent = 0;
    let failed = 0;
    let invalidatedTokens = 0;

    for (const notif of pending.results ?? []) {
      const tokens = await this.db
        .prepare(
          "SELECT id, fcm_token FROM device_tokens WHERE user_id = ? AND invalidated_at IS NULL"
        )
        .bind(notif.user_id)
        .all<{ id: string; fcm_token: string }>();

      const activeTokens = tokens.results ?? [];
      if (activeTokens.length === 0) {
        await this.db
          .prepare("UPDATE notifications SET delivery_status = 'failed', last_error = 'No active device tokens', attempts = attempts + 1 WHERE id = ?")
          .bind(notif.id)
          .run();
        failed++;
        continue;
      }

      let anySent = false;
      let lastError: string | null = null;

      for (const dev of activeTokens) {
        const res = await pushClient.sendNotification({
          fcmToken: dev.fcm_token,
          title: notif.title,
          body: notif.body,
          data: {
            notificationId: notif.id,
            propertyId: notif.property_id ?? "",
          },
        });

        if (res.status === "sent") {
          anySent = true;
        } else if (res.status === "token_invalid") {
          invalidatedTokens++;
          await this.db
            .prepare("UPDATE device_tokens SET invalidated_at = ? WHERE id = ?")
            .bind(nowIso, dev.id)
            .run();
          lastError = res.error;
        } else {
          lastError = res.error;
        }
      }

      if (anySent) {
        sent++;
        await this.db
          .prepare("UPDATE notifications SET delivery_status = 'sent', attempts = attempts + 1, last_error = NULL WHERE id = ?")
          .bind(notif.id)
          .run();
      } else {
        failed++;
        const nextAttempts = notif.attempts + 1;
        const backoffMs = nextAttempts * 5 * 60_000;
        const nextAt = new Date(nowMs + backoffMs).toISOString();
        await this.db
          .prepare("UPDATE notifications SET delivery_status = 'failed', attempts = ?, next_attempt_at = ?, last_error = ? WHERE id = ?")
          .bind(nextAttempts, nextAt, lastError, notif.id)
          .run();
      }
    }

    return { sent, failed, invalidatedTokens };
  }
}
