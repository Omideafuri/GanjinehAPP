import { z } from "zod";

export const AiIntentSchema = z.enum([
  "property_search",
  "refine_search",
  "remove_filter",
  "explain_results",
  "compare_properties",
  "general_question",
  "clarification",
]);

export const AiTransactionTypeSchema = z.enum(["SALE", "RENT", "PRE_SALE"]).nullable();

export const AiPropertyCategorySchema = z
  .enum(["APARTMENT", "HOUSE_VILLA", "LAND", "SHOP_COMMERCIAL", "OFFICE", "OTHER"])
  .nullable();

export const AiSortSchema = z
  .enum(["NEWEST", "CHEAPEST", "MOST_EXPENSIVE", "LARGEST_AREA"])
  .nullable();

const nonPositiveToNull = (val: unknown): unknown =>
  typeof val === "number" && Number.isFinite(val) && val <= 0 ? null : val;

export const AiStructuredFiltersSchema = z
  .object({
    transactionType: AiTransactionTypeSchema,
    propertyType: AiPropertyCategorySchema,
    city: z.enum(["رشت"]).nullable(),
    neighborhood: z.string().trim().max(64).nullable(),
    minPrice: z.preprocess(nonPositiveToNull, z.number().int().min(1).max(10_000_000_000_000).nullable()),
    maxPrice: z.preprocess(nonPositiveToNull, z.number().int().min(1).max(10_000_000_000_000).nullable()),
    minArea: z.preprocess(nonPositiveToNull, z.number().int().min(1).max(1_000_000).nullable()),
    maxArea: z.preprocess(nonPositiveToNull, z.number().int().min(1).max(1_000_000).nullable()),
    bedrooms: z.number().int().min(0).max(20).nullable(),
    sort: AiSortSchema,
  })
  .strict()
  .superRefine((val, ctx) => {
    if (val.minPrice !== null && val.maxPrice !== null && val.minPrice > val.maxPrice) {
      ctx.addIssue({
        code: z.ZodIssueCode.custom,
        path: ["minPrice"],
        message: "minPrice cannot exceed maxPrice",
      });
    }
    if (val.minArea !== null && val.maxArea !== null && val.minArea > val.maxArea) {
      ctx.addIssue({
        code: z.ZodIssueCode.custom,
        path: ["minArea"],
        message: "minArea cannot exceed maxArea",
      });
    }
  });

export const AiModelOutputSchema = z
  .object({
    schemaVersion: z.literal(1),
    intent: AiIntentSchema,
    filters: AiStructuredFiltersSchema,
    removedFilters: z.array(z.string().max(40)).max(10),
    missingInformation: z.array(z.string().max(120)).max(10),
    unsupportedRequirements: z.array(z.string().max(120)).max(10),
    clarificationNeeded: z.boolean(),
    clarificationQuestion: z.string().max(300).nullable(),
    assistantMessage: z.string().min(1).max(400),
  })
  .strict();

export const AiConversationTurnSchema = z
  .object({
    role: z.enum(["user", "assistant"]),
    content: z.string().trim().min(1).max(500),
  })
  .strict();

export const AiInterpretRequestSchema = z
  .object({
    query: z.string().trim().min(1).max(500),
    currentFilters: AiStructuredFiltersSchema.optional(),
    history: z.array(AiConversationTurnSchema).max(6).optional(),
  })
  .strict();

export const AiExplainRequestSchema = z
  .object({
    query: z.string().trim().min(1).max(500).optional(),
    propertyIds: z.array(z.string().trim().min(1).max(128)).min(1).max(5),
  })
  .strict();

export const AI_OUTPUT_JSON_SCHEMA: Record<string, unknown> = {
  type: "object",
  additionalProperties: false,
  required: [
    "schemaVersion",
    "intent",
    "filters",
    "removedFilters",
    "missingInformation",
    "unsupportedRequirements",
    "clarificationNeeded",
    "clarificationQuestion",
    "assistantMessage",
  ],
  properties: {
    schemaVersion: { type: "integer", enum: [1] },
    intent: {
      type: "string",
      enum: [
        "property_search",
        "refine_search",
        "remove_filter",
        "explain_results",
        "compare_properties",
        "general_question",
        "clarification",
      ],
    },
    filters: {
      type: "object",
      additionalProperties: false,
      required: [
        "transactionType",
        "propertyType",
        "city",
        "neighborhood",
        "minPrice",
        "maxPrice",
        "minArea",
        "maxArea",
        "bedrooms",
        "sort",
      ],
      properties: {
        transactionType: { type: ["string", "null"], enum: ["SALE", "RENT", "PRE_SALE", null] },
        propertyType: {
          type: ["string", "null"],
          enum: ["APARTMENT", "HOUSE_VILLA", "LAND", "SHOP_COMMERCIAL", "OFFICE", "OTHER", null],
        },
        city: { type: ["string", "null"], enum: ["رشت", null] },
        neighborhood: { type: ["string", "null"] },
        minPrice: { type: ["integer", "null"] },
        maxPrice: { type: ["integer", "null"] },
        minArea: { type: ["integer", "null"] },
        maxArea: { type: ["integer", "null"] },
        bedrooms: { type: ["integer", "null"] },
        sort: {
          type: ["string", "null"],
          enum: ["NEWEST", "CHEAPEST", "MOST_EXPENSIVE", "LARGEST_AREA", null],
        },
      },
    },
    removedFilters: { type: "array", items: { type: "string" } },
    missingInformation: { type: "array", items: { type: "string" } },
    unsupportedRequirements: { type: "array", items: { type: "string" } },
    clarificationNeeded: { type: "boolean" },
    clarificationQuestion: { type: ["string", "null"] },
    assistantMessage: { type: "string" },
  },
};
