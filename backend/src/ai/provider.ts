import { AiConversationTurn, AiInferenceProvider } from "./types.js";

export class AiProviderUnavailableError extends Error {
  constructor(message: string) {
    super(message);
    this.name = "AiProviderUnavailableError";
  }
}

export class CloudflareWorkersAiProvider implements AiInferenceProvider {
  readonly providerName = "cloudflare-workers-ai";

  constructor(
    private readonly ai: Ai | undefined,
    private readonly primaryModel = "@cf/meta/llama-3.1-8b-instruct-fp8",
    private readonly fallbackModel = "@cf/meta/llama-3.3-70b-instruct-fp8-fast"
  ) {}

  async generateStructuredJson(params: {
    systemPrompt: string;
    userPrompt: string;
    history?: AiConversationTurn[];
    jsonSchema: Record<string, unknown>;
    timeoutMs: number;
  }): Promise<{ rawText: string; modelUsed: string }> {
    if (!this.ai) {
      throw new AiProviderUnavailableError("Cloudflare Workers AI binding is not configured");
    }

    const messages: Array<{ role: "system" | "user" | "assistant"; content: string }> = [
      { role: "system", content: params.systemPrompt },
      ...(params.history ?? []).slice(-6),
      { role: "user", content: params.userPrompt },
    ];

    const modelsToTry =
      this.fallbackModel && this.fallbackModel !== this.primaryModel
        ? [this.primaryModel, this.fallbackModel]
        : [this.primaryModel];

    let lastError: unknown = null;
    for (const model of modelsToTry) {
      try {
        const rawText = await this.runWithTimeout(model, messages, params.jsonSchema, params.timeoutMs);
        return { rawText, modelUsed: model };
      } catch (err: unknown) {
        lastError = err;
      }
    }

    const msg = lastError instanceof Error ? lastError.message : "Workers AI inference failed";
    throw new AiProviderUnavailableError(msg);
  }

  private async runWithTimeout(
    model: string,
    messages: Array<{ role: "system" | "user" | "assistant"; content: string }>,
    jsonSchema: Record<string, unknown>,
    timeoutMs: number
  ): Promise<string> {
    const aiCall = this.ai!.run(model as keyof AiModels, {
      messages,
      max_tokens: 450,
      temperature: 0.1,
      response_format: {
        type: "json_schema",
        json_schema: jsonSchema,
      },
    } as never);

    let timer: ReturnType<typeof setTimeout> | undefined;
    const timeoutPromise = new Promise<never>((_, reject) => {
      timer = setTimeout(() => reject(new Error(`AI timeout after ${timeoutMs}ms`)), timeoutMs);
    });

    try {
      const output = (await Promise.race([aiCall, timeoutPromise])) as
        | { response?: unknown }
        | string;
      if (typeof output === "string") return output;
      if (output && typeof output === "object" && "response" in output) {
        const resp = output.response;
        return typeof resp === "string" ? resp : JSON.stringify(resp);
      }
      return JSON.stringify(output);
    } finally {
      if (timer !== undefined) clearTimeout(timer);
    }
  }
}
