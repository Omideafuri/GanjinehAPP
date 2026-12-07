import { runScheduledIngestion } from "./ingestion/scheduling/scheduler.js";
import { buildCorsHeaders, checkEndpointRateLimit, checkRateLimit } from "./middleware/security.js";
import { PropertyRepository } from "./repositories/propertyRepository.js";
import { handleAdminRoutes } from "./routes/admin.js";
import { handleAiRoutes } from "./routes/ai.js";
import { handleAuthRoutes } from "./routes/auth.js";
import { handleUserRoutes } from "./routes/user.js";
import { handleV1Routes } from "./routes/v1.js";
import { PropertyService } from "./services/propertyService.js";
import { Env } from "./types/env.js";
import { jsonError } from "./utils/response.js";

export default {
  async fetch(request: Request, env: Env): Promise<Response> {
    const corsHeaders = buildCorsHeaders(request, env);

    if (request.method === "OPTIONS") {
      return new Response(null, {
        status: 204,
        headers: corsHeaders,
      });
    }

    if (!env?.DB) {
      return jsonError(
        "CONFIGURATION_ERROR",
        "Database binding is not configured",
        500,
        corsHeaders
      );
    }

    const rate = checkRateLimit(request, env);
    const rateHeaders: Record<string, string> = {
      ...corsHeaders,
      "X-RateLimit-Remaining": rate.remaining.toString(),
      "X-RateLimit-Reset": rate.resetEpochSeconds.toString(),
    };

    if (!rate.allowed) {
      return jsonError(
        "RATE_LIMITED",
        "Too many requests. Please try again shortly.",
        429,
        rateHeaders
      );
    }

    const startedAtMs = Date.now();
    try {
      const url = new URL(request.url);
      let response: Response;
      if (url.pathname.startsWith("/api/v1/admin/")) {
        response = await handleAdminRoutes(request, url, env, rateHeaders);
      } else if (url.pathname.startsWith("/api/v1/ai/")) {
        const aiRate = checkEndpointRateLimit(request, "ai", 30, 60);
        if (!aiRate.allowed) {
          response = jsonError(
            "RATE_LIMITED",
            "Too many AI requests. Please try again shortly.",
            429,
            rateHeaders
          );
        } else {
          response = await handleAiRoutes(request, url, env, rateHeaders);
        }
      } else if (url.pathname.startsWith("/api/v1/auth/")) {
        const authRate = checkEndpointRateLimit(request, "auth", 20, 60);
        if (!authRate.allowed) {
          response = jsonError(
            "RATE_LIMITED",
            "Too many authentication attempts. Please try again shortly.",
            429,
            rateHeaders
          );
        } else {
          response = await handleAuthRoutes(request, url, env, rateHeaders);
        }
      } else if (
        url.pathname.startsWith("/api/v1/profile") ||
        url.pathname.startsWith("/api/v1/favorites") ||
        url.pathname.startsWith("/api/v1/saved-searches") ||
        url.pathname.startsWith("/api/v1/notifications") ||
        url.pathname.startsWith("/api/v1/devices") ||
        url.pathname.startsWith("/api/v1/notification-preferences") ||
        url.pathname === "/api/v1/guest/migrate"
      ) {
        response = await handleUserRoutes(request, url, env, rateHeaders);
      } else {
        const repository = new PropertyRepository(env.DB);
        const service = new PropertyService(repository);
        response = await handleV1Routes(
          request,
          url,
          service,
          rateHeaders,
          env.ENVIRONMENT ?? "local"
        );
      }

      if (env.ENVIRONMENT !== "test" && response.status >= 400) {
        console.log(
          JSON.stringify({
            event: "http_response",
            method: request.method,
            path: url.pathname,
            status: response.status,
            durationMs: Date.now() - startedAtMs,
          })
        );
      }
      return response;
    } catch (err: unknown) {
      console.error(
        JSON.stringify({
          event: "unhandled_error",
          method: request.method,
          error: err instanceof Error ? err.message : "Unknown error",
          durationMs: Date.now() - startedAtMs,
        })
      );
      return jsonError(
        "INTERNAL_ERROR",
        "An unexpected error occurred",
        500,
        rateHeaders
      );
    }
  },

  async scheduled(_controller: ScheduledController, env: Env): Promise<void> {
    if (!env?.DB) return;
    await runScheduledIngestion(env);
  },
};
