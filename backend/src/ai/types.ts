import { PropertyCategory, PropertySort, TransactionType } from "../types/property.js";

export type AiIntent =
  | "property_search"
  | "refine_search"
  | "remove_filter"
  | "explain_results"
  | "compare_properties"
  | "general_question"
  | "clarification";

export interface AiStructuredFilters {
  transactionType: TransactionType | null;
  propertyType: PropertyCategory | null;
  city: "رشت" | null;
  neighborhood: string | null;
  minPrice: number | null;
  maxPrice: number | null;
  minArea: number | null;
  maxArea: number | null;
  bedrooms: number | null;
  sort: PropertySort | null;
}

export interface AiInterpretationResult {
  schemaVersion: 1;
  intent: AiIntent;
  filters: AiStructuredFilters;
  removedFilters: string[];
  missingInformation: string[];
  unsupportedRequirements: string[];
  clarificationNeeded: boolean;
  clarificationQuestion: string | null;
  assistantMessage: string;
  aiGenerated: true;
  modelUsed: string;
}

export interface AiConversationTurn {
  role: "user" | "assistant";
  content: string;
}

export interface AiInferenceProvider {
  readonly providerName: string;
  generateStructuredJson(params: {
    systemPrompt: string;
    userPrompt: string;
    history?: AiConversationTurn[];
    jsonSchema: Record<string, unknown>;
    timeoutMs: number;
  }): Promise<{ rawText: string; modelUsed: string }>;
}
