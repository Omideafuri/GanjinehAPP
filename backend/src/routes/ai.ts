import { AiInterpreterService, AiValidationError } from "../ai/interpreterService.js";
import { AiProviderUnavailableError, CloudflareWorkersAiProvider } from "../ai/provider.js";
import { AiExplainRequestSchema, AiInterpretRequestSchema } from "../ai/schemas.js";
import { PropertyRepository } from "../repositories/propertyRepository.js";
import { Env } from "../types/env.js";
import { jsonError, jsonOk } from "../utils/response.js";

const MAX_AI_REQUEST_BYTES = 16_384; // 16 KB cap

/**
 * The app sometimes sends the previous filters under `filters`
  * instead of `currentFilters`, with only some fields filled in,
   * or with extra fields. The request schema is strict, so any of
    * that fails with 400 before the AI runs. Normalize the body
     * first: keep only the known fields, use `filters` as an alias
      * for `currentFilters`, and fill missing filter fields with null.
       */
function normalizeAiRequestBody(value: unknown): unknown {
    if (value === null || typeof value !== "object" || Array.isArray(value)) return value;
    const body = value as Record<string, unknown>;
    const filters = body.currentFilters ?? body.filters;
    const out: Record<string, unknown> = { query: body.query };
    if (filters !== null && typeof filters === "object" && !Array.isArray(filters)) {
          const f = filters as Record<string, unknown>;
          out.currentFilters = {
                  transactionType: f.transactionType ?? null,
                  propertyType: f.propertyType ?? null,
                  city: f.city ?? null,
                  neighborhood: f.neighborhood ?? null,
                  minPrice: f.minPrice ?? null,
                  maxPrice: f.maxPrice ?? null,
                  minArea: f.minArea ?? null,
                  maxArea: f.maxArea ?? null,
                  bedrooms: f.bedrooms ?? null,
                  sort: f.sort ?? null,
          };
    }
    if (body.history !== undefined) out.history = body.history;
    return out;
}

export async function handleAiRoutes(
  request: Request,
  url: URL,
  env: Env,
  corsHeaders: Record<string, string>,
  overrideProvider?: ConstructorParameters<typeof AiInterpreterService>[0]
): Promise<Response> {
  if (request.method !== "POST") {
    return jsonError("METHOD_NOT_ALLOWED", "Only POST requests are supported for AI endpoints", 405, {
      ...corsHeaders,
      Allow: "POST, OPTIONS",
    });
  }

  const contentLengthHeader = request.headers.get("Content-Length");
  if (contentLengthHeader && Number.parseInt(contentLengthHeader, 10) > MAX_AI_REQUEST_BYTES) {
    return jsonError("PAYLOAD_TOO_LARGE", "Request body exceeds 16 KB limit", 413, corsHeaders);
  }

  const rawBody = await request.text();
  if (rawBody.length > MAX_AI_REQUEST_BYTES) {
    return jsonError("PAYLOAD_TOO_LARGE", "Request body exceeds 16 KB limit", 413, corsHeaders);
  }

  let bodyJson: unknown;
  try {
    bodyJson = JSON.parse(rawBody);
  } catch {
    return jsonError("INVALID_JSON", "Request body must be valid JSON", 400, corsHeaders);
  }

  const timeoutMs = Number.parseInt(env.AI_TIMEOUT_MS ?? "8000", 10) || 8000;
  const provider =
    overrideProvider ??
    new CloudflareWorkersAiProvider(
      env.AI,
      env.AI_MODEL ?? "@cf/meta/llama-3.1-8b-instruct-fp8",
      env.AI_FALLBACK_MODEL ?? "@cf/meta/llama-3.3-70b-instruct-fp8-fast"
    );
  const repository = new PropertyRepository(env.DB);
  const service = new AiInterpreterService(provider, repository, timeoutMs);

  const path = url.pathname;

  try {
    if (path === "/api/v1/ai/interpret" || path === "/api/v1/ai/refine") {
      const parsed = AiInterpretRequestSchema.safeParse(normalizeAiRequestBody(bodyJson));
      if (!parsed.success) {
        return jsonError(
          "VALIDATION_ERROR",
          "Invalid AI request payload",
          400,
          corsHeaders,
          parsed.error.issues.map((i) => `${i.path.join(".")}: ${i.message}`)
        );
      }

      const interpretation = await service.interpretQuery({
        query: parsed.data.query,
        currentFilters: parsed.data.currentFilters,
        history: parsed.data.history,
        isRefine: path === "/api/v1/ai/refine",
      });

      return jsonOk(interpretation, 200, corsHeaders);
    }

    if (path === "/api/v1/ai/explain") {
      const parsed = AiExplainRequestSchema.safeParse(bodyJson);
      if (!parsed.success) {
        return jsonError(
          "VALIDATION_ERROR",
          "Invalid AI explain payload",
          400,
          corsHeaders,
          parsed.error.issues.map((i) => `${i.path.join(".")}: ${i.message}`)
        );
      }

      const explanation = await service.explainProperties({
        propertyIds: parsed.data.propertyIds,
        query: parsed.data.query,
      });

      return jsonOk(explanation, 200, corsHeaders);
    }

    return jsonError("NOT_FOUND", "AI endpoint not found", 404, corsHeaders);
  } catch (err: unknown) {
    if (err instanceof AiProviderUnavailableError) {
      return jsonError(
        "AI_UNAVAILABLE",
        "سرویس جستجوی هوشمند در حال حاضر در دسترس نیست. لطفاً از جستجوی عادی استفاده کنید.",
        503,
        corsHeaders
      );
    }
    if (err instanceof AiValidationError) {
      return jsonError("AI_INTERPRETATION_ERROR", err.message, 422, corsHeaders);
    }
    console.error("[Ganjineh AI] Unexpected error:", err instanceof Error ? err.message : "unknown");
    return jsonError("INTERNAL_ERROR", "خطای غیرمنتظره در پردازش درخواست", 500, corsHeaders);
  }
}
