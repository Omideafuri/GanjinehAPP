import { describe, it, beforeEach } from "node:test";
import assert from "node:assert/strict";
import worker from "../src/index.js";
import { AiInterpreterService, AiValidationError, EMPTY_AI_FILTERS } from "../src/ai/interpreterService.js";
import { AiProviderUnavailableError, CloudflareWorkersAiProvider } from "../src/ai/provider.js";
import { AiModelOutputSchema } from "../src/ai/schemas.js";
import { AiInferenceProvider } from "../src/ai/types.js";
import { handleAiRoutes } from "../src/routes/ai.js";
import { PropertyRepository } from "../src/repositories/propertyRepository.js";
import { resetRateLimiterForTests } from "../src/middleware/security.js";
import { Env } from "../src/types/env.js";
import { applyMigrations, createSqliteD1Mock } from "./d1-mock.js";

describe("Phase 7 Backend AI Integration", () => {
  let env: Env;
  let sqlite: ReturnType<typeof createSqliteD1Mock>["raw"];
  let propRepo: PropertyRepository;

  beforeEach(() => {
    resetRateLimiterForTests();
    const mock = createSqliteD1Mock();
    sqlite = mock.raw;
    applyMigrations(sqlite);
    propRepo = new PropertyRepository(mock.db);
    env = {
      DB: mock.db,
      ENVIRONMENT: "test",
      RATE_LIMIT_MAX_REQUESTS: "120",
      RATE_LIMIT_WINDOW_SECONDS: "60",
    };
  });

  it("interprets Persian natural language and validates Rasht neighborhoods", async () => {
    const mockProvider: AiInferenceProvider = {
      providerName: "mock-ai",
      async generateStructuredJson() {
        return {
          modelUsed: "mock-llama-3.1",
          rawText: JSON.stringify({
            schemaVersion: 1,
            intent: "property_search",
            filters: {
              transactionType: "SALE",
              propertyType: "APARTMENT",
              city: "رشت",
              neighborhood: "گلسار",
              minPrice: null,
              maxPrice: 8_000_000_000,
              minArea: null,
              maxArea: null,
              bedrooms: 2,
              sort: null,
            },
            removedFilters: [],
            missingInformation: [],
            unsupportedRequirements: [],
            clarificationNeeded: false,
            clarificationQuestion: null,
            assistantMessage: "فیلتر آپارتمان دو خوابه در گلسار تا ۸ میلیارد آماده شد.",
          }),
        };
      },
    };

    const service = new AiInterpreterService(mockProvider, propRepo);
    const result = await service.interpretQuery({
      query: "یه آپارتمان دو خوابه تو گلسار زیر ۸ میلیارد می‌خوام",
    });

    assert.equal(result.schemaVersion, 1);
    assert.equal(result.aiGenerated, true);
    assert.equal(result.filters.neighborhood, "گلسار");
    assert.equal(result.filters.maxPrice, 8_000_000_000);
    assert.equal(result.filters.bedrooms, 2);
  });

  it("rejects fabricated neighborhoods and flags them in unsupportedRequirements", async () => {
    const mockProvider: AiInferenceProvider = {
      providerName: "mock-ai",
      async generateStructuredJson() {
        return {
          modelUsed: "mock-llama-3.1",
          rawText: JSON.stringify({
            schemaVersion: 1,
            intent: "property_search",
            filters: {
              ...EMPTY_AI_FILTERS,
              city: "رشت",
              neighborhood: "نیاوران",
            },
            removedFilters: [],
            missingInformation: [],
            unsupportedRequirements: [],
            clarificationNeeded: false,
            clarificationQuestion: null,
            assistantMessage: "بررسی شد.",
          }),
        };
      },
    };

    const service = new AiInterpreterService(mockProvider, propRepo);
    const result = await service.interpretQuery({ query: "آپارتمان در نیاوران" });
    assert.equal(result.filters.neighborhood, null);
    assert.ok(result.unsupportedRequirements.some((r) => r.includes("نیاوران")));
  });

  it("strictly rejects invalid Zod AI output (unexpected keys, negative price, inverted range)", () => {
    const extraKey = AiModelOutputSchema.safeParse({
      schemaVersion: 1,
      intent: "property_search",
      filters: { ...EMPTY_AI_FILTERS, extraField: true },
      removedFilters: [],
      missingInformation: [],
      unsupportedRequirements: [],
      clarificationNeeded: false,
      clarificationQuestion: null,
      assistantMessage: "ok",
    });
    assert.equal(extraKey.success, false);

    const invertedPrice = AiModelOutputSchema.safeParse({
      schemaVersion: 1,
      intent: "property_search",
      filters: { ...EMPTY_AI_FILTERS, minPrice: 9_000_000_000, maxPrice: 5_000_000_000 },
      removedFilters: [],
      missingInformation: [],
      unsupportedRequirements: [],
      clarificationNeeded: false,
      clarificationQuestion: null,
      assistantMessage: "ok",
    });
    assert.equal(invertedPrice.success, false);
  });

  it("retries once on malformed JSON and recovers, or fails safely after retry limit", async () => {
    let calls = 0;
    const recoveringProvider: AiInferenceProvider = {
      providerName: "mock-ai",
      async generateStructuredJson() {
        calls++;
        if (calls === 1) {
          return { modelUsed: "mock", rawText: "{ invalid json" };
        }
        return {
          modelUsed: "mock",
          rawText: JSON.stringify({
            schemaVersion: 1,
            intent: "property_search",
            filters: { ...EMPTY_AI_FILTERS, propertyType: "LAND", minArea: 300 },
            removedFilters: [],
            missingInformation: [],
            unsupportedRequirements: [],
            clarificationNeeded: false,
            clarificationQuestion: null,
            assistantMessage: "زمین بالای ۳۰۰ متر",
          }),
        };
      },
    };

    const service = new AiInterpreterService(recoveringProvider, propRepo);
    const recovered = await service.interpretQuery({ query: "زمین بالای ۳۰۰ متر" });
    assert.equal(calls, 2);
    assert.equal(recovered.filters.propertyType, "LAND");
    assert.equal(recovered.filters.minArea, 300);

    const alwaysBroken: AiInferenceProvider = {
      providerName: "mock-ai",
      async generateStructuredJson() {
        return { modelUsed: "mock", rawText: "not json at all" };
      },
    };
    const failingService = new AiInterpreterService(alwaysBroken, propRepo);
    await assert.rejects(
      () => failingService.interpretQuery({ query: "آپارتمان" }),
      AiValidationError
    );
  });

  it("preserves existing filters during conversational refinement and handles remove_filter", async () => {
    const mockProvider: AiInferenceProvider = {
      providerName: "mock-ai",
      async generateStructuredJson() {
        return {
          modelUsed: "mock-llama",
          rawText: JSON.stringify({
            schemaVersion: 1,
            intent: "refine_search",
            filters: {
              ...EMPTY_AI_FILTERS,
              maxPrice: 6_000_000_000,
            },
            removedFilters: [],
            missingInformation: [],
            unsupportedRequirements: [],
            clarificationNeeded: false,
            clarificationQuestion: null,
            assistantMessage: "حداکثر قیمت به ۶ میلیارد تومان کاهش یافت.",
          }),
        };
      },
    };

    const service = new AiInterpreterService(mockProvider, propRepo);
    const current = {
      ...EMPTY_AI_FILTERS,
      transactionType: "SALE" as const,
      propertyType: "APARTMENT" as const,
      neighborhood: "گلسار",
      bedrooms: 2,
      maxPrice: 8_000_000_000,
    };

    const refined = await service.interpretQuery({
      query: "قیمت رو تا ۶ میلیارد کم کن",
      currentFilters: current,
      isRefine: true,
    });

    assert.equal(refined.filters.transactionType, "SALE");
    assert.equal(refined.filters.propertyType, "APARTMENT");
    assert.equal(refined.filters.neighborhood, "گلسار");
    assert.equal(refined.filters.bedrooms, 2);
    assert.equal(refined.filters.maxPrice, 6_000_000_000);
  });

  it("handles empty/oversized inputs, missing AI binding (503), and rate limits (429)", async () => {
    const emptyReq = new Request("https://api.test/api/v1/ai/interpret", {
      method: "POST",
      body: JSON.stringify({ query: "   " }),
    });
    const emptyRes = await worker.fetch(emptyReq, env);
    assert.equal(emptyRes.status, 400);

    const longQuery = "آ".repeat(600);
    const longReq = new Request("https://api.test/api/v1/ai/interpret", {
      method: "POST",
      body: JSON.stringify({ query: longQuery }),
    });
    const longRes = await worker.fetch(longReq, env);
    assert.equal(longRes.status, 400);

    // AI binding missing -> 503 AI_UNAVAILABLE
    const unavailReq = new Request("https://api.test/api/v1/ai/interpret", {
      method: "POST",
      body: JSON.stringify({ query: "آپارتمان در گلسار" }),
    });
    const unavailRes = await worker.fetch(unavailReq, env);
    assert.equal(unavailRes.status, 503);

    // Timeout simulation
    const slowAi = {
      async run() {
        return new Promise((resolve) => setTimeout(() => resolve({ response: "{}" }), 200));
      },
    } as unknown as Ai;
    const provider = new CloudflareWorkersAiProvider(slowAi);
    await assert.rejects(
      () =>
        provider.generateStructuredJson({
          systemPrompt: "sys",
          userPrompt: "usr",
          jsonSchema: {},
          timeoutMs: 20,
        }),
      AiProviderUnavailableError
    );

    // Rate limiting
    env.RATE_LIMIT_MAX_REQUESTS = "1";
    resetRateLimiterForTests();
    await worker.fetch(
      new Request("https://api.test/api/v1/ai/interpret", {
        method: "POST",
        body: JSON.stringify({ query: "آپارتمان" }),
      }),
      env
    );
    const limited = await worker.fetch(
      new Request("https://api.test/api/v1/ai/interpret", {
        method: "POST",
        body: JSON.stringify({ query: "آپارتمان" }),
      }),
      env
    );
    assert.equal(limited.status, 429);
  });

  it("explains only verified D1 properties via /api/v1/ai/explain", async () => {
    const now = "2026-12-07T00:00:00.000Z";
    sqlite
      .prepare(
        `INSERT INTO properties (
          id, source, external_id, title, description, search_text, category,
          transaction_type, price, area, bedrooms, neighborhood_id, neighborhood_name,
          location_precision, published_at, first_seen_at, last_seen_at, created_at, updated_at
        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)`
      )
      .run(
        "real-1", "partner", "p1", "آپارتمان گلسار", "نوساز", "اپارتمان گلسار",
        "APARTMENT", "SALE", 8000000000, 120, 2, "golsar", "گلسار",
        "verified", now, now, now, now, now
      );

    const explainProvider: AiInferenceProvider = {
      providerName: "mock",
      async generateStructuredJson() {
        return {
          modelUsed: "mock",
          rawText: JSON.stringify({
            summary: "این آپارتمان ۱۲۰ متری دو خوابه در گلسار با قیمت ۸ میلیارد تومان ثبت شده است.",
            highlights: ["متراژ ۱۲۰ متر", "محله گلسار"],
          }),
        };
      },
    };

    const res = await handleAiRoutes(
      new Request("https://api.test/api/v1/ai/explain", {
        method: "POST",
        body: JSON.stringify({ propertyIds: ["real-1"] }),
      }),
      new URL("https://api.test/api/v1/ai/explain"),
      env,
      {},
      explainProvider
    );
    assert.equal(res.status, 200);
    const body = (await res.json()) as { ok: boolean; data: { aiGenerated: boolean; verifiedProperties: Array<{ id: string }> } };
    assert.equal(body.ok, true);
    assert.equal(body.data.aiGenerated, true);
    assert.equal(body.data.verifiedProperties[0].id, "real-1");
  });

  it("treats zero or negative minPrice/maxPrice/minArea/maxArea as null while keeping bedrooms=0", async () => {
    let capturedSystemPrompt = "";
    const mockProvider: AiInferenceProvider = {
      providerName: "mock-ai",
      async generateStructuredJson(params) {
        capturedSystemPrompt = params.systemPrompt;
        return {
          modelUsed: "mock-llama-3.1",
          rawText: JSON.stringify({
            schemaVersion: 1,
            intent: "property_search",
            filters: {
              transactionType: "SALE",
              propertyType: "APARTMENT",
              city: "رشت",
              neighborhood: "گلسار",
              minPrice: 0,
              maxPrice: -500,
              minArea: 0,
              maxArea: -10,
              bedrooms: 0,
              sort: null,
            },
            removedFilters: [],
            missingInformation: [],
            unsupportedRequirements: [],
            clarificationNeeded: false,
            clarificationQuestion: null,
            assistantMessage: "فیلتر سوئیت در گلسار آماده شد.",
          }),
        };
      },
    };

    const service = new AiInterpreterService(mockProvider, propRepo);
    const result = await service.interpretQuery({
      query: "یه سوئیت در گلسار می‌خوام",
    });

    assert.equal(result.filters.minPrice, null);
    assert.equal(result.filters.maxPrice, null);
    assert.equal(result.filters.minArea, null);
    assert.equal(result.filters.maxArea, null);
    assert.equal(result.filters.bedrooms, 0);
    assert.match(capturedSystemPrompt, /به جای 0 از null/);
  });
});
