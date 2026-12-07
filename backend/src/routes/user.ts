import { z } from "zod";
import { AuthService } from "../auth/authService.js";
import { requireUserAuth } from "../middleware/auth.js";
import { PropertyRepository } from "../repositories/propertyRepository.js";
import { UserFeaturesService } from "../services/userFeaturesService.js";
import { Env } from "../types/env.js";
import { jsonError, jsonOk } from "../utils/response.js";

const updateProfileSchema = z
  .object({
    displayName: z.string().trim().min(2).max(80).optional(),
    contactPhone: z.string().trim().max(20).nullable().optional(),
  })
  .strict();

const addFavoriteSchema = z
  .object({
    propertyId: z.string().trim().min(1).max(128),
  })
  .strict();

const savedSearchFiltersSchema = z
  .object({
    query: z.string().max(200).optional(),
    category: z.string().max(40).optional(),
    transactionType: z.string().max(40).optional(),
    minPrice: z.number().int().min(0).nullable().optional(),
    maxPrice: z.number().int().min(0).nullable().optional(),
    minArea: z.number().int().min(0).nullable().optional(),
    maxArea: z.number().int().min(0).nullable().optional(),
    minBedrooms: z.number().int().min(0).nullable().optional(),
    neighborhood: z.string().max(80).nullable().optional(),
    sort: z.string().max(40).optional(),
  })
  .strict();

const createSavedSearchSchema = z
  .object({
    title: z.string().trim().min(1).max(120),
    originalQuery: z.string().max(500).nullable().optional(),
    filters: savedSearchFiltersSchema,
    frequency: z.enum(["instant", "daily_digest", "disabled"]).optional(),
  })
  .strict();

const updateSavedSearchSchema = z
  .object({
    title: z.string().trim().min(1).max(120).optional(),
    isEnabled: z.boolean().optional(),
    frequency: z.enum(["instant", "daily_digest", "disabled"]).optional(),
    filters: savedSearchFiltersSchema.optional(),
  })
  .strict();

const guestMigrateSchema = z
  .object({
    favoritePropertyIds: z.array(z.string().trim().min(1).max(128)).max(100),
    savedSearches: z
      .array(
        z.object({
          title: z.string().trim().min(1).max(120),
          originalQuery: z.string().max(500).nullable().optional(),
          filters: savedSearchFiltersSchema,
        })
      )
      .max(50),
  })
  .strict();

const registerDeviceSchema = z
  .object({
    fcmToken: z.string().trim().min(10).max(512),
    platform: z.enum(["android"]).optional(),
  })
  .strict();

const notificationPrefsSchema = z
  .object({
    newMatchesEnabled: z.boolean(),
    priceDropsEnabled: z.boolean(),
    statusUpdatesEnabled: z.boolean(),
    generalEnabled: z.boolean(),
    frequency: z.enum(["instant", "daily_digest", "disabled"]),
    quietHoursEnabled: z.boolean(),
    quietStartHhmm: z.string().regex(/^([01]\d|2[0-3]):[0-5]\d$/),
    quietEndHhmm: z.string().regex(/^([01]\d|2[0-3]):[0-5]\d$/),
    timezone: z.string().min(1).max(64),
  })
  .strict();

export async function handleUserRoutes(
  request: Request,
  url: URL,
  env: Env,
  corsHeaders: Record<string, string>
): Promise<Response> {
  const authCheck = await requireUserAuth(request, env, corsHeaders);
  if (!authCheck.ok) return authCheck.response;

  const userId = authCheck.auth.userId;
  const service = new UserFeaturesService(env.DB, new PropertyRepository(env.DB));
  const path = url.pathname;

  // --- Profile ---
  if (path === "/api/v1/profile") {
    if (request.method === "GET") {
      const profile = await service.getProfile(userId);
      return profile ? jsonOk(profile, 200, corsHeaders) : jsonError("NOT_FOUND", "User not found", 404, corsHeaders);
    }
    if (request.method === "PATCH") {
      const body = await request.json().catch(() => null);
      const parsed = updateProfileSchema.safeParse(body);
      if (!parsed.success) return jsonError("VALIDATION_ERROR", "اطلاعات پروفایل نامعتبر است", 400, corsHeaders);
      const updated = await service.updateProfile(userId, parsed.data);
      return updated ? jsonOk(updated, 200, corsHeaders) : jsonError("NOT_FOUND", "User not found", 404, corsHeaders);
    }
    if (request.method === "DELETE") {
      await new AuthService(env.DB).deleteAccount(userId);
      return jsonOk({ deleted: true }, 200, corsHeaders);
    }
  }

  // --- Guest Migration ---
  if (path === "/api/v1/guest/migrate" && request.method === "POST") {
    const body = await request.json().catch(() => null);
    const parsed = guestMigrateSchema.safeParse(body);
    if (!parsed.success) return jsonError("VALIDATION_ERROR", "داده مهاجرت مهمان نامعتبر است", 400, corsHeaders);
    const summary = await service.migrateGuestData(userId, parsed.data);
    return jsonOk(summary, 200, corsHeaders);
  }

  // --- Favorites ---
  if (path === "/api/v1/favorites") {
    if (request.method === "GET") {
      const favs = await service.listFavorites(userId);
      return jsonOk(favs, 200, corsHeaders);
    }
    if (request.method === "POST") {
      const body = await request.json().catch(() => null);
      const parsed = addFavoriteSchema.safeParse(body);
      if (!parsed.success) return jsonError("VALIDATION_ERROR", "شناسه ملک نامعتبر است", 400, corsHeaders);
      const added = await service.addFavorite(userId, parsed.data.propertyId);
      if (!added) return jsonError("NOT_FOUND", "ملک مورد نظر یافت نشد", 404, corsHeaders);
      return jsonOk({ propertyId: parsed.data.propertyId, saved: true }, 201, corsHeaders);
    }
  }

  if (path.startsWith("/api/v1/favorites/") && request.method === "DELETE") {
    const propertyId = decodeURIComponent(path.slice("/api/v1/favorites/".length));
    await service.removeFavorite(userId, propertyId);
    return jsonOk({ propertyId, saved: false }, 200, corsHeaders);
  }

  // --- Saved Searches ---
  if (path === "/api/v1/saved-searches") {
    if (request.method === "GET") {
      const list = await service.listSavedSearches(userId);
      return jsonOk(list, 200, corsHeaders);
    }
    if (request.method === "POST") {
      const body = await request.json().catch(() => null);
      const parsed = createSavedSearchSchema.safeParse(body);
      if (!parsed.success) return jsonError("VALIDATION_ERROR", "اطلاعات جستجوی ذخیره‌شده نامعتبر است", 400, corsHeaders);
      const res = await service.createSavedSearch(userId, parsed.data);
      return jsonOk(res, res.created ? 201 : 200, corsHeaders);
    }
  }

  if (path.startsWith("/api/v1/saved-searches/")) {
    const id = decodeURIComponent(path.slice("/api/v1/saved-searches/".length));
    if (request.method === "PATCH") {
      const body = await request.json().catch(() => null);
      const parsed = updateSavedSearchSchema.safeParse(body);
      if (!parsed.success) return jsonError("VALIDATION_ERROR", "اطلاعات بروزرسانی نامعتبر است", 400, corsHeaders);
      const updated = await service.updateSavedSearch(userId, id, parsed.data);
      return updated ? jsonOk(updated, 200, corsHeaders) : jsonError("NOT_FOUND", "Saved search not found", 404, corsHeaders);
    }
    if (request.method === "DELETE") {
      const deleted = await service.deleteSavedSearch(userId, id);
      return deleted ? jsonOk({ deleted: true }, 200, corsHeaders) : jsonError("NOT_FOUND", "Saved search not found", 404, corsHeaders);
    }
  }

  // --- Device Tokens ---
  if (path === "/api/v1/devices/register" && request.method === "POST") {
    const body = await request.json().catch(() => null);
    const parsed = registerDeviceSchema.safeParse(body);
    if (!parsed.success) return jsonError("VALIDATION_ERROR", "توکن دستگاه نامعتبر است", 400, corsHeaders);
    const deviceId = await service.registerDeviceToken(userId, parsed.data.fcmToken, parsed.data.platform);
    return jsonOk({ deviceId, registered: true }, 201, corsHeaders);
  }

  if (path.startsWith("/api/v1/devices/") && request.method === "DELETE") {
    const deviceId = decodeURIComponent(path.slice("/api/v1/devices/".length));
    const deleted = await service.deleteDeviceToken(userId, deviceId);
    return deleted ? jsonOk({ deleted: true }, 200, corsHeaders) : jsonError("NOT_FOUND", "Device not found", 404, corsHeaders);
  }

  // --- Notification Preferences ---
  if (path === "/api/v1/notification-preferences") {
    if (request.method === "GET") {
      const prefs = await service.getNotificationPreferences(userId);
      return jsonOk(prefs, 200, corsHeaders);
    }
    if (request.method === "PUT") {
      const body = await request.json().catch(() => null);
      const parsed = notificationPrefsSchema.safeParse(body);
      if (!parsed.success) return jsonError("VALIDATION_ERROR", "تنظیمات اعلان نامعتبر است", 400, corsHeaders);
      const updated = await service.updateNotificationPreferences(userId, parsed.data);
      return jsonOk(updated, 200, corsHeaders);
    }
  }

  // --- Notifications Center ---
  if (path === "/api/v1/notifications" && request.method === "GET") {
    const page = Number.parseInt(url.searchParams.get("page") ?? "1", 10) || 1;
    const limit = Math.min(50, Number.parseInt(url.searchParams.get("limit") ?? "20", 10) || 20);
    const result = await service.listNotifications(userId, page, limit);
    return jsonOk(result, 200, corsHeaders);
  }

  if (path === "/api/v1/notifications/read-all" && request.method === "POST") {
    await service.markAllNotificationsRead(userId);
    return jsonOk({ markedAllRead: true }, 200, corsHeaders);
  }

  if (path.startsWith("/api/v1/notifications/") && path.endsWith("/read") && request.method === "PATCH") {
    const id = decodeURIComponent(path.slice("/api/v1/notifications/".length, -"/read".length));
    const ok = await service.markNotificationRead(userId, id);
    return ok ? jsonOk({ id, isRead: true }, 200, corsHeaders) : jsonError("NOT_FOUND", "Notification not found", 404, corsHeaders);
  }

  if (path.startsWith("/api/v1/notifications/") && request.method === "DELETE") {
    const id = decodeURIComponent(path.slice("/api/v1/notifications/".length));
    const deleted = await service.deleteNotification(userId, id);
    return deleted ? jsonOk({ deleted: true }, 200, corsHeaders) : jsonError("NOT_FOUND", "Notification not found", 404, corsHeaders);
  }

  return jsonError("NOT_FOUND", "User endpoint not found", 404, corsHeaders);
}
