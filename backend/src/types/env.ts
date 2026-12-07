export interface Env {
  DB: D1Database;
  AI?: Ai;
  ENVIRONMENT?: string;
  ALLOWED_ORIGINS?: string;
  RATE_LIMIT_MAX_REQUESTS?: string;
  RATE_LIMIT_WINDOW_SECONDS?: string;
  ADMIN_API_KEY?: string;
  ENABLE_SYNTHETIC_PROVIDER?: string;
  ENABLE_PARTNER_PROVIDER?: string;
  PARTNER_FEED_URL?: string;
  PARTNER_FEED_TOKEN?: string;
  AI_MODEL?: string;
  AI_FALLBACK_MODEL?: string;
  AI_TIMEOUT_MS?: string;
  FCM_PROJECT_ID?: string;
  FCM_ACCESS_TOKEN?: string;
}
