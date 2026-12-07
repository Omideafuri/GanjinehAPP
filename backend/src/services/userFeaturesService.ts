import { generateRandomHex, sha256Hex } from "../auth/crypto.js";
import { AuthUserDto } from "../auth/authService.js";
import { PropertyRepository } from "../repositories/propertyRepository.js";
import { PropertyDto } from "../types/property.js";

export interface SavedSearchFiltersInput {
  query?: string;
  category?: string;
  transactionType?: string;
  minPrice?: number | null;
  maxPrice?: number | null;
  minArea?: number | null;
  maxArea?: number | null;
  minBedrooms?: number | null;
  neighborhood?: string | null;
  sort?: string;
}

export interface UserSavedSearchDto {
  id: string;
  title: string;
  originalQuery: string | null;
  filters: SavedSearchFiltersInput;
  isEnabled: boolean;
  frequency: "instant" | "daily_digest" | "disabled";
  lastEvaluatedAt: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface NotificationPreferencesDto {
  newMatchesEnabled: boolean;
  priceDropsEnabled: boolean;
  statusUpdatesEnabled: boolean;
  generalEnabled: boolean;
  frequency: "instant" | "daily_digest" | "disabled";
  quietHoursEnabled: boolean;
  quietStartHhmm: string;
  quietEndHhmm: string;
  timezone: string;
  updatedAt: string;
}

export interface NotificationDto {
  id: string;
  propertyId: string | null;
  savedSearchId: string | null;
  eventType: "new_match" | "price_drop" | "status_change" | "general";
  title: string;
  body: string;
  isRead: boolean;
  deliveryStatus: string;
  createdAt: string;
  readAt: string | null;
}

export class UserFeaturesService {
  constructor(
    private readonly db: D1Database,
    private readonly propertyRepository: PropertyRepository
  ) {}

  // --- Profile ---

  async getProfile(userId: string): Promise<AuthUserDto | null> {
    const row = await this.db
      .prepare(
        "SELECT id, identifier, identifier_type, display_name, contact_phone, created_at FROM users WHERE id = ? LIMIT 1"
      )
      .bind(userId)
      .first<{
        id: string;
        identifier: string;
        identifier_type: "phone" | "email";
        display_name: string;
        contact_phone: string | null;
        created_at: string;
      }>();

    if (!row) return null;
    return {
      id: row.id,
      identifier: row.identifier,
      identifierType: row.identifier_type,
      displayName: row.display_name,
      contactPhone: row.contact_phone,
      createdAt: row.created_at,
    };
  }

  async updateProfile(
    userId: string,
    patch: { displayName?: string; contactPhone?: string | null }
  ): Promise<AuthUserDto | null> {
    const nowIso = new Date().toISOString();
    const existing = await this.getProfile(userId);
    if (!existing) return null;

    const nextName = patch.displayName?.trim() || existing.displayName;
    const nextPhone = patch.contactPhone !== undefined ? patch.contactPhone : existing.contactPhone;

    await this.db
      .prepare("UPDATE users SET display_name = ?, contact_phone = ?, updated_at = ? WHERE id = ?")
      .bind(nextName, nextPhone, nowIso, userId)
      .run();

    return {
      ...existing,
      displayName: nextName,
      contactPhone: nextPhone,
    };
  }

  // --- Favorites ---

  async listFavorites(userId: string): Promise<{ items: PropertyDto[]; missingPropertyIds: string[] }> {
    const favRows = await this.db
      .prepare("SELECT property_id FROM user_favorites WHERE user_id = ? ORDER BY created_at DESC")
      .bind(userId)
      .all<{ property_id: string }>();

    const items: PropertyDto[] = [];
    const missingPropertyIds: string[] = [];

    for (const row of favRows.results ?? []) {
      const prop = await this.propertyRepository.findById(row.property_id);
      if (prop) items.push(prop);
      else missingPropertyIds.push(row.property_id);
    }

    return { items, missingPropertyIds };
  }

  async addFavorite(userId: string, propertyId: string): Promise<boolean> {
    const prop = await this.propertyRepository.findById(propertyId);
    if (!prop) return false;

    const nowIso = new Date().toISOString();
    await this.db
      .prepare(
        "INSERT OR IGNORE INTO user_favorites (user_id, property_id, created_at) VALUES (?, ?, ?)"
      )
      .bind(userId, propertyId, nowIso)
      .run();
    return true;
  }

  async removeFavorite(userId: string, propertyId: string): Promise<void> {
    await this.db
      .prepare("DELETE FROM user_favorites WHERE user_id = ? AND property_id = ?")
      .bind(userId, propertyId)
      .run();
  }

  // --- Saved Searches ---

  async listSavedSearches(userId: string): Promise<UserSavedSearchDto[]> {
    const res = await this.db
      .prepare(
        `SELECT id, title, original_query, filters_json, is_enabled, frequency, last_evaluated_at, created_at, updated_at
         FROM user_saved_searches
         WHERE user_id = ?
         ORDER BY created_at DESC`
      )
      .bind(userId)
      .all<{
        id: string;
        title: string;
        original_query: string | null;
        filters_json: string;
        is_enabled: number;
        frequency: "instant" | "daily_digest" | "disabled";
        last_evaluated_at: string | null;
        created_at: string;
        updated_at: string;
      }>();

    return (res.results ?? []).map((r) => ({
      id: r.id,
      title: r.title,
      originalQuery: r.original_query,
      filters: JSON.parse(r.filters_json) as SavedSearchFiltersInput,
      isEnabled: r.is_enabled === 1,
      frequency: r.frequency,
      lastEvaluatedAt: r.last_evaluated_at,
      createdAt: r.created_at,
      updatedAt: r.updated_at,
    }));
  }

  async createSavedSearch(
    userId: string,
    input: {
      title: string;
      originalQuery?: string | null;
      filters: SavedSearchFiltersInput;
      frequency?: "instant" | "daily_digest" | "disabled";
    }
  ): Promise<{ savedSearch: UserSavedSearchDto; created: boolean }> {
    const normalizedSig = await this.buildFilterSignature(input.filters);
    const existing = await this.db
      .prepare(
        `SELECT id, title, original_query, filters_json, is_enabled, frequency, last_evaluated_at, created_at, updated_at
         FROM user_saved_searches
         WHERE user_id = ? AND filter_signature = ?
         LIMIT 1`
      )
      .bind(userId, normalizedSig)
      .first<{
        id: string;
        title: string;
        original_query: string | null;
        filters_json: string;
        is_enabled: number;
        frequency: "instant" | "daily_digest" | "disabled";
        last_evaluated_at: string | null;
        created_at: string;
        updated_at: string;
      }>();

    if (existing) {
      return {
        created: false,
        savedSearch: {
          id: existing.id,
          title: existing.title,
          originalQuery: existing.original_query,
          filters: JSON.parse(existing.filters_json) as SavedSearchFiltersInput,
          isEnabled: existing.is_enabled === 1,
          frequency: existing.frequency,
          lastEvaluatedAt: existing.last_evaluated_at,
          createdAt: existing.created_at,
          updatedAt: existing.updated_at,
        },
      };
    }

    const id = `ss_${generateRandomHex(10)}`;
    const nowIso = new Date().toISOString();
    const freq = input.frequency ?? "instant";
    const filtersJson = JSON.stringify(input.filters);

    await this.db
      .prepare(
        `INSERT INTO user_saved_searches (
          id, user_id, title, original_query, filters_json, filter_signature,
          is_enabled, frequency, created_at, updated_at
        ) VALUES (?, ?, ?, ?, ?, ?, 1, ?, ?, ?)`
      )
      .bind(
        id,
        userId,
        input.title.trim(),
        input.originalQuery ?? null,
        filtersJson,
        normalizedSig,
        freq,
        nowIso,
        nowIso
      )
      .run();

    return {
      created: true,
      savedSearch: {
        id,
        title: input.title.trim(),
        originalQuery: input.originalQuery ?? null,
        filters: input.filters,
        isEnabled: true,
        frequency: freq,
        lastEvaluatedAt: null,
        createdAt: nowIso,
        updatedAt: nowIso,
      },
    };
  }

  async updateSavedSearch(
    userId: string,
    id: string,
    patch: {
      title?: string;
      isEnabled?: boolean;
      frequency?: "instant" | "daily_digest" | "disabled";
      filters?: SavedSearchFiltersInput;
    }
  ): Promise<UserSavedSearchDto | null> {
    const existing = await this.db
      .prepare(
        `SELECT id, title, original_query, filters_json, is_enabled, frequency, last_evaluated_at, created_at
         FROM user_saved_searches
         WHERE id = ? AND user_id = ?
         LIMIT 1`
      )
      .bind(id, userId)
      .first<{
        id: string;
        title: string;
        original_query: string | null;
        filters_json: string;
        is_enabled: number;
        frequency: "instant" | "daily_digest" | "disabled";
        last_evaluated_at: string | null;
        created_at: string;
      }>();

    if (!existing) return null;

    const nextTitle = patch.title?.trim() || existing.title;
    const nextEnabled = patch.isEnabled !== undefined ? patch.isEnabled : existing.is_enabled === 1;
    const nextFreq = patch.frequency ?? existing.frequency;
    const nextFilters = patch.filters ?? (JSON.parse(existing.filters_json) as SavedSearchFiltersInput);
    const nextSig = await this.buildFilterSignature(nextFilters);
    const nowIso = new Date().toISOString();

    await this.db
      .prepare(
        `UPDATE user_saved_searches
         SET title = ?, is_enabled = ?, frequency = ?, filters_json = ?, filter_signature = ?, updated_at = ?
         WHERE id = ? AND user_id = ?`
      )
      .bind(nextTitle, nextEnabled ? 1 : 0, nextFreq, JSON.stringify(nextFilters), nextSig, nowIso, id, userId)
      .run();

    return {
      id: existing.id,
      title: nextTitle,
      originalQuery: existing.original_query,
      filters: nextFilters,
      isEnabled: nextEnabled,
      frequency: nextFreq,
      lastEvaluatedAt: existing.last_evaluated_at,
      createdAt: existing.created_at,
      updatedAt: nowIso,
    };
  }

  async deleteSavedSearch(userId: string, id: string): Promise<boolean> {
    const res = await this.db
      .prepare("DELETE FROM user_saved_searches WHERE id = ? AND user_id = ?")
      .bind(id, userId)
      .run();
    return Number(res.meta?.changes ?? 0) > 0;
  }

  // --- Guest Migration (Idempotent) ---

  async migrateGuestData(
    userId: string,
    payload: {
      favoritePropertyIds: string[];
      savedSearches: Array<{
        title: string;
        originalQuery?: string | null;
        filters: SavedSearchFiltersInput;
      }>;
    }
  ): Promise<{ favoritesMigrated: number; savedSearchesMigrated: number }> {
    let favoritesMigrated = 0;
    for (const propId of payload.favoritePropertyIds) {
      const added = await this.addFavorite(userId, propId);
      if (added) favoritesMigrated++;
    }

    let savedSearchesMigrated = 0;
    for (const s of payload.savedSearches) {
      const { created } = await this.createSavedSearch(userId, s);
      if (created) savedSearchesMigrated++;
    }

    return { favoritesMigrated, savedSearchesMigrated };
  }

  // --- Device Tokens ---

  async registerDeviceToken(userId: string, fcmToken: string, platform = "android"): Promise<string> {
    const nowIso = new Date().toISOString();
    const id = `dev_${generateRandomHex(10)}`;
    await this.db
      .prepare(
        `INSERT INTO device_tokens (id, user_id, fcm_token, platform, last_seen_at, invalidated_at, created_at)
         VALUES (?, ?, ?, ?, ?, NULL, ?)
         ON CONFLICT(fcm_token) DO UPDATE SET
           user_id = excluded.user_id,
           platform = excluded.platform,
           last_seen_at = excluded.last_seen_at,
           invalidated_at = NULL`
      )
      .bind(id, userId, fcmToken, platform, nowIso, nowIso)
      .run();

    const row = await this.db
      .prepare("SELECT id FROM device_tokens WHERE fcm_token = ? LIMIT 1")
      .bind(fcmToken)
      .first<{ id: string }>();

    return row?.id ?? id;
  }

  async deleteDeviceToken(userId: string, deviceId: string): Promise<boolean> {
    const res = await this.db
      .prepare("DELETE FROM device_tokens WHERE id = ? AND user_id = ?")
      .bind(deviceId, userId)
      .run();
    return Number(res.meta?.changes ?? 0) > 0;
  }

  // --- Notification Preferences ---

  async getNotificationPreferences(userId: string): Promise<NotificationPreferencesDto> {
    const nowIso = new Date().toISOString();
    await this.db
      .prepare("INSERT OR IGNORE INTO notification_preferences (user_id, updated_at) VALUES (?, ?)")
      .bind(userId, nowIso)
      .run();

    const row = await this.db
      .prepare("SELECT * FROM notification_preferences WHERE user_id = ? LIMIT 1")
      .bind(userId)
      .first<{
        new_matches_enabled: number;
        price_drops_enabled: number;
        status_updates_enabled: number;
        general_enabled: number;
        frequency: "instant" | "daily_digest" | "disabled";
        quiet_hours_enabled: number;
        quiet_start_hhmm: string;
        quiet_end_hhmm: string;
        timezone: string;
        updated_at: string;
      }>();

    return {
      newMatchesEnabled: (row?.new_matches_enabled ?? 1) === 1,
      priceDropsEnabled: (row?.price_drops_enabled ?? 1) === 1,
      statusUpdatesEnabled: (row?.status_updates_enabled ?? 1) === 1,
      generalEnabled: (row?.general_enabled ?? 1) === 1,
      frequency: row?.frequency ?? "instant",
      quietHoursEnabled: (row?.quiet_hours_enabled ?? 0) === 1,
      quietStartHhmm: row?.quiet_start_hhmm ?? "23:00",
      quietEndHhmm: row?.quiet_end_hhmm ?? "08:00",
      timezone: row?.timezone ?? "Asia/Tehran",
      updatedAt: row?.updated_at ?? nowIso,
    };
  }

  async updateNotificationPreferences(
    userId: string,
    prefs: Omit<NotificationPreferencesDto, "updatedAt">
  ): Promise<NotificationPreferencesDto> {
    const nowIso = new Date().toISOString();
    await this.db
      .prepare(
        `INSERT INTO notification_preferences (
          user_id, new_matches_enabled, price_drops_enabled, status_updates_enabled,
          general_enabled, frequency, quiet_hours_enabled, quiet_start_hhmm, quiet_end_hhmm,
          timezone, updated_at
        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
        ON CONFLICT(user_id) DO UPDATE SET
          new_matches_enabled = excluded.new_matches_enabled,
          price_drops_enabled = excluded.price_drops_enabled,
          status_updates_enabled = excluded.status_updates_enabled,
          general_enabled = excluded.general_enabled,
          frequency = excluded.frequency,
          quiet_hours_enabled = excluded.quiet_hours_enabled,
          quiet_start_hhmm = excluded.quiet_start_hhmm,
          quiet_end_hhmm = excluded.quiet_end_hhmm,
          timezone = excluded.timezone,
          updated_at = excluded.updated_at`
      )
      .bind(
        userId,
        prefs.newMatchesEnabled ? 1 : 0,
        prefs.priceDropsEnabled ? 1 : 0,
        prefs.statusUpdatesEnabled ? 1 : 0,
        prefs.generalEnabled ? 1 : 0,
        prefs.frequency,
        prefs.quietHoursEnabled ? 1 : 0,
        prefs.quietStartHhmm,
        prefs.quietEndHhmm,
        prefs.timezone,
        nowIso
      )
      .run();

    return { ...prefs, updatedAt: nowIso };
  }

  // --- Notifications Center ---

  async listNotifications(
    userId: string,
    page = 1,
    limit = 20
  ): Promise<{ items: NotificationDto[]; unreadCount: number; hasMore: boolean }> {
    const offset = (Math.max(1, page) - 1) * limit;

    const unreadRow = await this.db
      .prepare("SELECT COUNT(*) AS cnt FROM notifications WHERE user_id = ? AND is_read = 0")
      .bind(userId)
      .first<{ cnt: number }>();

    const totalRow = await this.db
      .prepare("SELECT COUNT(*) AS cnt FROM notifications WHERE user_id = ?")
      .bind(userId)
      .first<{ cnt: number }>();

    const rows = await this.db
      .prepare(
        `SELECT id, property_id, saved_search_id, event_type, title, body, is_read, delivery_status, created_at, read_at
         FROM notifications
         WHERE user_id = ?
         ORDER BY created_at DESC
         LIMIT ? OFFSET ?`
      )
      .bind(userId, limit, offset)
      .all<{
        id: string;
        property_id: string | null;
        saved_search_id: string | null;
        event_type: "new_match" | "price_drop" | "status_change" | "general";
        title: string;
        body: string;
        is_read: number;
        delivery_status: string;
        created_at: string;
        read_at: string | null;
      }>();

    const items: NotificationDto[] = (rows.results ?? []).map((r) => ({
      id: r.id,
      propertyId: r.property_id,
      savedSearchId: r.saved_search_id,
      eventType: r.event_type,
      title: r.title,
      body: r.body,
      isRead: r.is_read === 1,
      deliveryStatus: r.delivery_status,
      createdAt: r.created_at,
      readAt: r.read_at,
    }));

    const total = totalRow?.cnt ?? 0;
    return {
      items,
      unreadCount: unreadRow?.cnt ?? 0,
      hasMore: offset + items.length < total,
    };
  }

  async markNotificationRead(userId: string, notificationId: string): Promise<boolean> {
    const nowIso = new Date().toISOString();
    const res = await this.db
      .prepare("UPDATE notifications SET is_read = 1, read_at = COALESCE(read_at, ?) WHERE id = ? AND user_id = ?")
      .bind(nowIso, notificationId, userId)
      .run();
    return Number(res.meta?.changes ?? 0) > 0;
  }

  async markAllNotificationsRead(userId: string): Promise<void> {
    const nowIso = new Date().toISOString();
    await this.db
      .prepare("UPDATE notifications SET is_read = 1, read_at = COALESCE(read_at, ?) WHERE user_id = ? AND is_read = 0")
      .bind(nowIso, userId)
      .run();
  }

  async deleteNotification(userId: string, notificationId: string): Promise<boolean> {
    const res = await this.db
      .prepare("DELETE FROM notifications WHERE id = ? AND user_id = ?")
      .bind(notificationId, userId)
      .run();
    return Number(res.meta?.changes ?? 0) > 0;
  }

  private async buildFilterSignature(filters: SavedSearchFiltersInput): Promise<string> {
    const canonical = JSON.stringify({
      q: filters.query?.trim() ?? "",
      c: filters.category ?? "ALL",
      t: filters.transactionType ?? "ALL",
      minP: filters.minPrice ?? null,
      maxP: filters.maxPrice ?? null,
      minA: filters.minArea ?? null,
      maxA: filters.maxArea ?? null,
      b: filters.minBedrooms ?? null,
      n: filters.neighborhood ?? null,
    });
    return sha256Hex(canonical);
  }
}
