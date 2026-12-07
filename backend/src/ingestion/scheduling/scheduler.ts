import { Env } from "../../types/env.js";
import { IngestionPipeline } from "../pipeline/ingestionPipeline.js";
import { IngestionRepository } from "../pipeline/ingestionRepository.js";
import { PartnerFeedProvider } from "../providers/partnerFeedProvider.js";
import { SyntheticFixtureProvider } from "../providers/syntheticFixtureProvider.js";
import { IngestionRunSummary, ListingProvider, ProviderConfig } from "../types/ingestion.js";

export interface ScheduledProviderEntry {
  provider: ListingProvider;
  config: ProviderConfig;
}

export function buildConfiguredProviders(env: Env): ScheduledProviderEntry[] {
  const isProd = env.ENVIRONMENT === "production";
  const enableSynthetic = !isProd && env.ENABLE_SYNTHETIC_PROVIDER === "true";
  const enablePartner = env.ENABLE_PARTNER_PROVIDER === "true";

  return [
    {
      provider: new SyntheticFixtureProvider(enableSynthetic),
      config: {
        providerId: "synthetic_fixture",
        enabled: enableSynthetic,
        maxRetries: 0,
        expirationAfterMissedRuns: 5,
      },
    },
    {
      provider: new PartnerFeedProvider(
        "partner_feed",
        enablePartner,
        env.PARTNER_FEED_URL,
        env.PARTNER_FEED_TOKEN
      ),
      config: {
        providerId: "partner_feed",
        enabled: enablePartner,
        maxRetries: 2,
        expirationAfterMissedRuns: 6,
      },
    },
  ];
}

export async function runScheduledIngestion(
  env: Env,
  entries: ScheduledProviderEntry[] = buildConfiguredProviders(env)
): Promise<IngestionRunSummary[]> {
  const repo = new IngestionRepository(env.DB);
  const pipeline = new IngestionPipeline(repo);
  const summaries: IngestionRunSummary[] = [];

  for (const entry of entries) {
    const summary = await pipeline.runProvider(entry.provider, entry.config);
    summaries.push(summary);
  }
  return summaries;
}
