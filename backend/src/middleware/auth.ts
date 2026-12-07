import { AuthService, AuthUserDto } from "../auth/authService.js";
import { Env } from "../types/env.js";
import { jsonError } from "../utils/response.js";

export interface AuthenticatedContext {
  userId: string;
  sessionId: string;
  user: AuthUserDto;
}

export async function requireUserAuth(
  request: Request,
  env: Env,
  corsHeaders: Record<string, string>,
  nowMs = Date.now()
): Promise<{ ok: true; auth: AuthenticatedContext } | { ok: false; response: Response }> {
  const header = request.headers.get("Authorization");
  const token = header?.startsWith("Bearer ") ? header.slice(7).trim() : null;
  if (!token) {
    return {
      ok: false,
      response: jsonError("UNAUTHORIZED", "احراز هویت برای این عملیات الزامی است.", 401, corsHeaders),
    };
  }

  const service = new AuthService(env.DB);
  const verified = await service.authenticateAccessToken(token, nowMs);
  if (!verified) {
    return {
      ok: false,
      response: jsonError("INVALID_SESSION", "نشست کاربری معتبر نیست یا منقضی شده است.", 401, corsHeaders),
    };
  }

  return { ok: true, auth: verified };
}
