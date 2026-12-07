import { findSuspectedDuplicates } from "../deduplication/duplicateDetector.js";
import { evaluateRashtLocation } from "../location/rashtFilter.js";
import {
  IngestionRunSummary,
  ListingProvider,
  ProviderConfig,
  RawListingRecord,
} from "../types/ingestion.js";
import { validateNormalizedListing } from "../validation/listingValidator.js";
import { IngestionRepository } from "./ingestionRepository.js";

export class IngestionPipeline {
  constructor(private readonly repository: IngestionRepository) {}

  async runProvider(
    provider: ListingProvider,
    config: ProviderConfig,
    nowMs = Date.now()
  ): Promise<IngestionRunSummary> {
    const startedAtIso = new Date(nowMs).toISOString();
    const providerId = provider.identifySource();

    if (!config.enabled || !provider.isEnabled()) {
      const runId = await this.repository.startRun(providerId, startedAtIso);
      const summary: IngestionRunSummary = {
        runId,
        providerId,
        status: "skipped",
        recordsFetched: 0,
        recordsValid: 0,
        recordsRejected: 0,
        recordsInserted: 0,
        recordsUpdated: 0,
        suspectedDuplicates: 0,
        errorsCount: 0,
        durationMs: 0,
      };
      await this.repository.completeRun(runId, summary, startedAtIso);
      await this.repository.updateProviderState(providerId, false, true, null, startedAtIso);
      return summary;
    }

    const runId = await this.repository.startRun(providerId, startedAtIso);
    let rawRecords: RawListingRecord[] = [];
    let fetchError: string | null = null;

    for (let attempt = 0; attempt <= config.maxRetries; attempt++) {
      try {
        rawRecords = await provider.fetchListings();
        fetchError = null;
        break;
      } catch (err: unknown) {
        fetchError = err instanceof Error ? err.message : "Unknown provider fetch error";
      }
    }

    if (fetchError !== null) {
      const completedAtIso = new Date().toISOString();
      await this.repository.recordFailure(runId, providerId, null, fetchError, null, completedAtIso);
      await this.repository.updateProviderState(providerId, true, false, fetchError, completedAtIso);
      const summary: IngestionRunSummary = {
        runId,
        providerId,
        status: "failed",
        recordsFetched: 0,
        recordsValid: 0,
        recordsRejected: 0,
        recordsInserted: 0,
        recordsUpdated: 0,
        suspectedDuplicates: 0,
        errorsCount: 1,
        durationMs: Math.max(0, Date.now() - nowMs),
      };
      await this.repository.completeRun(runId, summary, completedAtIso);
      return summary;
    }

    const neighborhoods = await this.repository.getNeighborhoodRefs();
    const existingFingerprints = await this.repository.getExistingFingerprints();

    let recordsValid = 0;
    let recordsRejected = 0;
    let recordsInserted = 0;
    let recordsUpdated = 0;
    let suspectedDuplicates = 0;
    let errorsCount = 0;
    const seenExternalIds = new Set<string>();

    for (const raw of rawRecords) {
      try {
        const normalized = provider.normalizeListing(raw, startedAtIso);
        if (!normalized) {
          recordsRejected++;
          await this.repository.recordFailure(
            runId,
            providerId,
            raw.externalId ?? null,
            "Normalization failed (missing id, title, or valid area)",
            JSON.stringify(raw),
            startedAtIso
          );
          continue;
        }

        const validation = validateNormalizedListing(normalized);
        if (!validation.valid) {
          recordsRejected++;
          await this.repository.recordFailure(
            runId,
            providerId,
            normalized.externalId,
            validation.errors.join("; "),
            normalized.rawPayload,
            startedAtIso
          );
          continue;
        }

        const geoDecision = evaluateRashtLocation(raw, normalized, neighborhoods);
        if (geoDecision.status === "rejected") {
          recordsRejected++;
          await this.repository.recordFailure(
            runId,
            providerId,
            normalized.externalId,
            geoDecision.reason,
            normalized.rawPayload,
            startedAtIso
          );
          continue;
        }

        const readyListing = {
          ...normalized,
          neighborhoodId: geoDecision.neighborhoodId,
          lifecycleStatus:
            geoDecision.status === "pending_review"
              ? ("pending_review" as const)
              : normalized.lifecycleStatus,
        };

        recordsValid++;
        seenExternalIds.add(readyListing.externalId);

        const duplicates = findSuspectedDuplicates(readyListing, existingFingerprints);
        const upsertResult = await this.repository.upsertListing(readyListing, startedAtIso);

        if (upsertResult.action === "inserted") recordsInserted++;
        if (upsertResult.action === "updated") recordsUpdated++;

        for (const dup of duplicates) {
          suspectedDuplicates++;
          await this.repository.recordDuplicateCandidate(upsertResult.propertyId, dup, startedAtIso);
        }

        existingFingerprints.push({
          id: upsertResult.propertyId,
          source: readyListing.source,
          externalId: readyListing.externalId,
          title: readyListing.title,
          category: readyListing.category,
          priceToman: readyListing.priceToman,
          areaSqm: readyListing.areaSqm,
          bedrooms: readyListing.bedrooms,
          neighborhoodId: readyListing.neighborhoodId,
        });
      } catch (err: unknown) {
        errorsCount++;
        const msg = err instanceof Error ? err.message : "Record processing error";
        await this.repository.recordFailure(
          runId,
          providerId,
          raw.externalId ?? null,
          msg,
          JSON.stringify(raw),
          startedAtIso
        );
      }
    }

    await this.repository.applyLifecyclePolicy(
      providerId,
      seenExternalIds,
      2, // unavailable after 2 consecutive missed runs (never on 1st failure)
      config.expirationAfterMissedRuns,
      startedAtIso
    );

    const completedAtIso = new Date().toISOString();
    await this.repository.updateProviderState(providerId, true, true, null, completedAtIso);

    const summary: IngestionRunSummary = {
      runId,
      providerId,
      status: "completed",
      recordsFetched: rawRecords.length,
      recordsValid,
      recordsRejected,
      recordsInserted,
      recordsUpdated,
      suspectedDuplicates,
      errorsCount,
      durationMs: Math.max(0, Date.now() - nowMs),
    };
    await this.repository.completeRun(runId, summary, completedAtIso);
    return summary;
  }
}
