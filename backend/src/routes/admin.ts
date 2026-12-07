import { IngestionRepository } from "../ingestion/pipeline/ingestionRepository.js";
import { buildConfiguredProviders, runScheduledIngestion } from "../ingestion/scheduling/scheduler.js";
import { Env } from "../types/env.js";
import { jsonError, jsonOk } from "../utils/response.js";

function timingSafeEqualStrings(a: string, b: string): boolean {
  const encoder = new TextEncoder();
  const bufA = encoder.encode(a);
  const bufB = encoder.encode(b);
  const maxLen = Math.max(bufA.length, bufB.length);
  let diff = bufA.length ^ bufB.length;
  for (let i = 0; i < maxLen; i++) {
    diff |= (bufA[i] ?? 0) ^ (bufB[i] ?? 0);
  }
  return diff === 0;
}

export function isAdminAuthorized(request: Request, env: Env): boolean {
  if (!env.ADMIN_API_KEY) {
    return false; // Fail-closed when ADMIN_API_KEY is not configured
  }
  const authHeader = request.headers.get("Authorization");
  const bearer = authHeader?.startsWith("Bearer ") ? authHeader.slice(7) : null;
  const adminKeyHeader = request.headers.get("X-Admin-Key");
  const provided = bearer || adminKeyHeader;
  if (!provided) return false;
  return timingSafeEqualStrings(provided, env.ADMIN_API_KEY);
}

export async function handleAdminRoutes(
  request: Request,
  url: URL,
  env: Env,
  corsHeaders: Record<string, string>
): Promise<Response> {
  if (!isAdminAuthorized(request, env)) {
    return jsonError("UNAUTHORIZED", "Valid admin credentials required", 401, corsHeaders);
  }

  const repo = new IngestionRepository(env.DB);
  const path = url.pathname;

  if (path === "/api/v1/admin/ingestion/run" && request.method === "POST") {
    const summaries = await runScheduledIngestion(env);
    return jsonOk({ runs: summaries }, 200, corsHeaders);
  }

  if (request.method !== "GET") {
    return jsonError("METHOD_NOT_ALLOWED", "Method not allowed", 405, corsHeaders);
  }

  if (path === "/api/v1/admin/ingestion/health") {
    const configured = buildConfiguredProviders(env);
    const statuses = await Promise.all(configured.map((e) => e.provider.reportProviderStatus()));
    const dbStates = await repo.listProviderStates();
    return jsonOk({ providers: statuses, persistedStates: dbStates }, 200, corsHeaders);
  }

  if (path === "/api/v1/admin/ingestion/stats") {
    const runs = await repo.listRuns(20);
    return jsonOk({ runs }, 200, corsHeaders);
  }

  if (path === "/api/v1/admin/ingestion/failures") {
    const failures = await repo.listFailures(50);
    return jsonOk({ failures }, 200, corsHeaders);
  }

  if (path === "/api/v1/admin/ingestion/duplicates") {
    const candidates = await repo.listDuplicateCandidates(50);
    return jsonOk({ duplicateCandidates: candidates }, 200, corsHeaders);
  }

  return jsonError("NOT_FOUND", "Admin endpoint not found", 404, corsHeaders);
}
