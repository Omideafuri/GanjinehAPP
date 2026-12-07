import { z } from "zod";
import { AuthError, AuthService } from "../auth/authService.js";
import { requireUserAuth } from "../middleware/auth.js";
import { Env } from "../types/env.js";
import { jsonError, jsonOk } from "../utils/response.js";

const registerSchema = z
  .object({
    identifier: z.string().trim().min(5).max(120),
    password: z.string().min(8).max(128),
    displayName: z.string().trim().min(2).max(80),
  })
  .strict();

const loginSchema = z
  .object({
    identifier: z.string().trim().min(5).max(120),
    password: z.string().min(1).max(128),
  })
  .strict();

const refreshSchema = z
  .object({
    refreshToken: z.string().trim().min(16).max(256),
  })
  .strict();

export async function handleAuthRoutes(
  request: Request,
  url: URL,
  env: Env,
  corsHeaders: Record<string, string>
): Promise<Response> {
  const path = url.pathname;
  const service = new AuthService(env.DB);

  try {
    if (path === "/api/v1/auth/me" && request.method === "GET") {
      const authCheck = await requireUserAuth(request, env, corsHeaders);
      if (!authCheck.ok) return authCheck.response;
      return jsonOk(authCheck.auth.user, 200, corsHeaders);
    }

    if (path === "/api/v1/auth/logout" && request.method === "POST") {
      const authCheck = await requireUserAuth(request, env, corsHeaders);
      if (!authCheck.ok) return authCheck.response;
      await service.logoutSession(authCheck.auth.sessionId);
      return jsonOk({ loggedOut: true }, 200, corsHeaders);
    }

    if (request.method !== "POST") {
      return jsonError("METHOD_NOT_ALLOWED", "Method not allowed", 405, corsHeaders);
    }

    const body = await request.json().catch(() => null);
    if (!body) {
      return jsonError("INVALID_JSON", "Invalid JSON body", 400, corsHeaders);
    }

    if (path === "/api/v1/auth/register") {
      const parsed = registerSchema.safeParse(body);
      if (!parsed.success) {
        return jsonError(
          "VALIDATION_ERROR",
          "اطلاعات ثبت‌نام نامعتبر است (رمز عبور حداقل ۸ کاراکتر).",
          400,
          corsHeaders
        );
      }
      const session = await service.register(parsed.data);
      return jsonOk(session, 201, corsHeaders);
    }

    if (path === "/api/v1/auth/login") {
      const parsed = loginSchema.safeParse(body);
      if (!parsed.success) {
        return jsonError("VALIDATION_ERROR", "اطلاعات ورود نامعتبر است.", 400, corsHeaders);
      }
      const session = await service.login(parsed.data);
      return jsonOk(session, 200, corsHeaders);
    }

    if (path === "/api/v1/auth/refresh") {
      const parsed = refreshSchema.safeParse(body);
      if (!parsed.success) {
        return jsonError("VALIDATION_ERROR", "توکن بازیابی نامعتبر است.", 400, corsHeaders);
      }
      const session = await service.refreshSession(parsed.data.refreshToken);
      return jsonOk(session, 200, corsHeaders);
    }

    return jsonError("NOT_FOUND", "Auth endpoint not found", 404, corsHeaders);
  } catch (err: unknown) {
    if (err instanceof AuthError) {
      return jsonError(err.code, err.message, err.status, corsHeaders);
    }
    return jsonError("INTERNAL_ERROR", "خطای غیرمنتظره در احراز هویت", 500, corsHeaders);
  }
}
