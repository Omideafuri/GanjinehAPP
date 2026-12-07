import { Env } from "../types/env.js";

interface RateBucket {
  count: number;
  resetAtMs: number;
}

const MAX_RATE_BUCKETS = 10_000;
const rateBuckets = new Map<string, RateBucket>();

export function buildCorsHeaders(request: Request, env: Env): Record<string, string> {
  const origin = request.headers.get("Origin");
  if (!origin) return {};

  const allowedList = (env.ALLOWED_ORIGINS ?? "")
    .split(",")
    .map((o) => o.trim())
    .filter((o) => o.length > 0);

  if (!allowedList.includes(origin)) {
    return {};
  }

  return {
    "Access-Control-Allow-Origin": origin,
    "Access-Control-Allow-Methods": "GET, POST, PATCH, PUT, DELETE, OPTIONS",
    "Access-Control-Allow-Headers": "Content-Type, Authorization",
    "Access-Control-Max-Age": "86400",
    Vary: "Origin",
  };
}

function consumeBucket(
  bucketKey: string,
  maxRequests: number,
  windowSeconds: number,
  nowMs: number
): { allowed: boolean; remaining: number; resetEpochSeconds: number } {
  const windowMs = windowSeconds * 1000;
  const existing = rateBuckets.get(bucketKey);

  if (!existing || nowMs >= existing.resetAtMs) {
    if (rateBuckets.size >= MAX_RATE_BUCKETS) {
      for (const [k, v] of rateBuckets) {
        if (nowMs >= v.resetAtMs) rateBuckets.delete(k);
        if (rateBuckets.size < MAX_RATE_BUCKETS) break;
      }
      if (rateBuckets.size >= MAX_RATE_BUCKETS) {
        const oldestKey = rateBuckets.keys().next().value;
        if (oldestKey !== undefined) rateBuckets.delete(oldestKey);
      }
    }
    const resetAtMs = nowMs + windowMs;
    rateBuckets.set(bucketKey, { count: 1, resetAtMs });
    return {
      allowed: true,
      remaining: Math.max(0, maxRequests - 1),
      resetEpochSeconds: Math.ceil(resetAtMs / 1000),
    };
  }

  existing.count += 1;
  const remaining = Math.max(0, maxRequests - existing.count);
  return {
    allowed: existing.count <= maxRequests,
    remaining,
    resetEpochSeconds: Math.ceil(existing.resetAtMs / 1000),
  };
}

export function checkRateLimit(
  request: Request,
  env: Env,
  nowMs = Date.now()
): { allowed: boolean; remaining: number; resetEpochSeconds: number } {
  const maxRequests = Number.parseInt(env.RATE_LIMIT_MAX_REQUESTS ?? "120", 10) || 120;
  const windowSeconds = Number.parseInt(env.RATE_LIMIT_WINDOW_SECONDS ?? "60", 10) || 60;
  const clientIp =
    request.headers.get("CF-Connecting-IP") ??
    request.headers.get("X-Forwarded-For")?.split(",")[0]?.trim() ??
    "local";

  return consumeBucket(`global:${clientIp}`, maxRequests, windowSeconds, nowMs);
}

export function checkEndpointRateLimit(
  request: Request,
  scope: string,
  maxRequests: number,
  windowSeconds = 60,
  nowMs = Date.now()
): { allowed: boolean; remaining: number; resetEpochSeconds: number } {
  const clientIp =
    request.headers.get("CF-Connecting-IP") ??
    request.headers.get("X-Forwarded-For")?.split(",")[0]?.trim() ??
    "local";

  return consumeBucket(`${scope}:${clientIp}`, maxRequests, windowSeconds, nowMs);
}

export function resetRateLimiterForTests(): void {
  rateBuckets.clear();
}
