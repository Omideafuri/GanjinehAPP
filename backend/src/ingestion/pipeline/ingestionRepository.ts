import {
  DuplicateMatch,
  ExistingListingFingerprint,
} from "../deduplication/duplicateDetector.js";
import { NeighborhoodRef } from "../location/rashtFilter.js";
import {
  IngestionRunSummary,
  NormalizedListingRecord,
} from "../types/ingestion.js";

interface ExistingPropertyRow {
  id: string;
  title: string;
  price: number | null;
  area: number;
  latitude: number | null;
  longitude: number | null;
  location_precision: string;
  verification_status: string;
  first_seen_at: string;
}

export class IngestionRepository {
  constructor(private readonly db: D1Database) {}

  async getNeighborhoodRefs(): Promise<NeighborhoodRef[]> {
    const res = await this.db
      .prepare("SELECT id, name_fa, name_normalized FROM neighborhoods")
      .all<{ id: string; name_fa: string; name_normalized: string }>();

    return (res.results ?? []).map((r) => ({
      id: r.id,
      nameFa: r.name_fa,
      nameNormalized: r.name_normalized,
    }));
  }

  async getExistingFingerprints(): Promise<ExistingListingFingerprint[]> {
    const res = await this.db
      .prepare(
        `SELECT id, source, external_id, title, category, price, area, bedrooms, neighborhood_id
         FROM properties
         WHERE lifecycle_status IN ('active', 'updated', 'pending_review')`
      )
      .all<{
        id: string;
        source: string;
        external_id: string | null;
        title: string;
        category: string;
        price: number | null;
        area: number;
        bedrooms: number;
        neighborhood_id: string | null;
      }>();

    return (res.results ?? []).map((r) => ({
      id: r.id,
      source: r.source,
      externalId: r.external_id,
      title: r.title,
      category: r.category,
      priceToman: r.price,
      areaSqm: r.area,
      bedrooms: r.bedrooms,
      neighborhoodId: r.neighborhood_id,
    }));
  }

  async upsertListing(
    listing: NormalizedListingRecord,
    nowIso: string
  ): Promise<{ action: "inserted" | "updated" | "unchanged"; propertyId: string }> {
    const existing = await this.db
      .prepare(
        `SELECT id, title, price, area, latitude, longitude, location_precision, verification_status, first_seen_at
         FROM properties
         WHERE source = ? AND external_id = ?
         LIMIT 1`
      )
      .bind(listing.source, listing.externalId)
      .first<ExistingPropertyRow>();

    if (!existing) {
      await this.db
        .prepare(
          `INSERT INTO properties (
            id, source, external_id, title, description, search_text, category,
            transaction_type, transaction_subtype, price, deposit, rent, area, bedrooms,
            construction_year, floor, total_floors, neighborhood_id, neighborhood_name,
            address, latitude, longitude, location_precision, published_at, first_seen_at,
            last_seen_at, last_confirmed_at, verification_status, is_sample_data,
            is_featured, is_comparable, lifecycle_status, raw_payload,
            consecutive_missed_runs, created_at, updated_at
          ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0, ?, ?)`
        )
        .bind(
          listing.id,
          listing.source,
          listing.externalId,
          listing.title,
          listing.description,
          listing.searchText,
          listing.category,
          listing.transactionType,
          listing.transactionSubtype,
          listing.priceToman,
          listing.depositToman,
          listing.rentToman,
          listing.areaSqm,
          listing.bedrooms,
          listing.constructionYear,
          listing.floor,
          listing.totalFloors,
          listing.neighborhoodId,
          listing.neighborhoodName,
          listing.address,
          listing.latitude,
          listing.longitude,
          listing.locationPrecision,
          listing.publishedAt,
          nowIso,
          nowIso,
          nowIso,
          listing.verificationStatus,
          listing.isSampleData ? 1 : 0,
          listing.isFeatured ? 1 : 0,
          listing.isComparable ? 1 : 0,
          listing.lifecycleStatus,
          listing.rawPayload,
          nowIso,
          nowIso
        )
        .run();

      await this.replaceImagesAndFeatures(listing);
      return { action: "inserted", propertyId: listing.id };
    }

    // Preserve verified coordinates: never overwrite verified with approximate/unavailable
    const preserveExistingCoords =
      existing.location_precision === "verified" && listing.locationPrecision !== "verified";
    const finalLat = preserveExistingCoords ? existing.latitude : listing.latitude;
    const finalLng = preserveExistingCoords ? existing.longitude : listing.longitude;
    const finalPrecision = preserveExistingCoords
      ? existing.location_precision
      : listing.locationPrecision;

    // Preserve existing price if incoming price is null
    const finalPrice = listing.priceToman ?? existing.price;

    const hasMaterialChange =
      existing.title !== listing.title ||
      existing.price !== finalPrice ||
      existing.area !== listing.areaSqm;

    const nextLifecycle =
      listing.lifecycleStatus === "pending_review"
        ? "pending_review"
        : hasMaterialChange
        ? "updated"
        : "active";

    await this.db
      .prepare(
        `UPDATE properties
         SET title = ?, description = ?, search_text = ?, category = ?,
             transaction_type = ?, transaction_subtype = ?, price = ?,
             deposit = COALESCE(?, deposit), rent = COALESCE(?, rent),
             area = ?, bedrooms = ?,
             construction_year = COALESCE(?, construction_year),
             floor = COALESCE(?, floor),
             total_floors = COALESCE(?, total_floors),
             neighborhood_id = COALESCE(?, neighborhood_id),
             neighborhood_name = CASE WHEN ? != '' THEN ? ELSE neighborhood_name END,
             address = COALESCE(?, address),
             latitude = ?, longitude = ?, location_precision = ?,
             last_seen_at = ?, last_confirmed_at = ?,
             consecutive_missed_runs = 0,
             lifecycle_status = ?, raw_payload = ?, updated_at = ?
         WHERE id = ?`
      )
      .bind(
        listing.title,
        listing.description,
        listing.searchText,
        listing.category,
        listing.transactionType,
        listing.transactionSubtype,
        finalPrice,
        listing.depositToman,
        listing.rentToman,
        listing.areaSqm,
        listing.bedrooms,
        listing.constructionYear,
        listing.floor,
        listing.totalFloors,
        listing.neighborhoodId,
        listing.neighborhoodName,
        listing.neighborhoodName,
        listing.address,
        finalLat,
        finalLng,
        finalPrecision,
        nowIso,
        nowIso,
        nextLifecycle,
        listing.rawPayload,
        nowIso,
        existing.id
      )
      .run();

    await this.replaceImagesAndFeatures({ ...listing, id: existing.id });
    return {
      action: hasMaterialChange ? "updated" : "unchanged",
      propertyId: existing.id,
    };
  }

  private async replaceImagesAndFeatures(listing: NormalizedListingRecord): Promise<void> {
    await this.db.prepare("DELETE FROM property_images WHERE property_id = ?").bind(listing.id).run();
    for (const img of listing.images) {
      if (!img.displayUrl) continue; // Do not store restricted/unpermitted display URLs as active images
      await this.db
        .prepare(
          `INSERT INTO property_images (
            property_id, image_url, sort_order, is_primary,
            source, original_url, display_url, retrieved_at, processing_status, permission_status
          ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)`
        )
        .bind(
          listing.id,
          img.displayUrl,
          img.sortOrder,
          img.sortOrder === 0 ? 1 : 0,
          img.source,
          img.originalUrl,
          img.displayUrl,
          img.retrievedAt,
          img.processingStatus,
          img.permissionStatus
        )
        .run();
    }

    await this.db.prepare("DELETE FROM property_features WHERE property_id = ?").bind(listing.id).run();
    for (const feature of listing.features) {
      await this.db
        .prepare("INSERT OR IGNORE INTO property_features (property_id, feature_name) VALUES (?, ?)")
        .bind(listing.id, feature)
        .run();
    }
  }

  async applyLifecyclePolicy(
    source: string,
    seenExternalIds: Set<string>,
    unavailableThreshold: number,
    expiredThreshold: number,
    nowIso: string
  ): Promise<void> {
    const activeRows = await this.db
      .prepare(
        `SELECT id, external_id, consecutive_missed_runs
         FROM properties
         WHERE source = ? AND lifecycle_status IN ('active', 'updated', 'unavailable')`
      )
      .bind(source)
      .all<{ id: string; external_id: string | null; consecutive_missed_runs: number }>();

    for (const row of activeRows.results ?? []) {
      if (row.external_id && seenExternalIds.has(row.external_id)) {
        continue;
      }
      const nextMissed = (row.consecutive_missed_runs ?? 0) + 1;
      const nextStatus =
        nextMissed >= expiredThreshold
          ? "expired"
          : nextMissed >= unavailableThreshold
          ? "unavailable"
          : "active";

      await this.db
        .prepare(
          `UPDATE properties
           SET consecutive_missed_runs = ?, lifecycle_status = ?, updated_at = ?
           WHERE id = ?`
        )
        .bind(nextMissed, nextStatus, nowIso, row.id)
        .run();
    }
  }

  async recordDuplicateCandidate(
    candidatePropertyId: string,
    match: DuplicateMatch,
    nowIso: string
  ): Promise<void> {
    await this.db
      .prepare(
        `INSERT OR IGNORE INTO duplicate_candidates (
          primary_property_id, candidate_property_id, confidence_score, match_reasons, status, created_at
        ) VALUES (?, ?, ?, ?, 'pending_review', ?)`
      )
      .bind(
        match.primaryPropertyId,
        candidatePropertyId,
        match.confidenceScore,
        JSON.stringify(match.matchReasons),
        nowIso
      )
      .run();
  }

  async startRun(providerId: string, startedAtIso: string): Promise<number> {
    const res = await this.db
      .prepare(
        `INSERT INTO ingestion_runs (provider_id, started_at, status)
         VALUES (?, ?, 'running')`
      )
      .bind(providerId, startedAtIso)
      .run();
    return Number(res.meta?.last_row_id ?? 0);
  }

  async completeRun(runId: number, summary: IngestionRunSummary, completedAtIso: string): Promise<void> {
    await this.db
      .prepare(
        `UPDATE ingestion_runs
         SET completed_at = ?, status = ?, records_fetched = ?, records_valid = ?,
             records_rejected = ?, records_inserted = ?, records_updated = ?,
             suspected_duplicates = ?, errors_count = ?, duration_ms = ?, summary_json = ?
         WHERE id = ?`
      )
      .bind(
        completedAtIso,
        summary.status,
        summary.recordsFetched,
        summary.recordsValid,
        summary.recordsRejected,
        summary.recordsInserted,
        summary.recordsUpdated,
        summary.suspectedDuplicates,
        summary.errorsCount,
        summary.durationMs,
        JSON.stringify(summary),
        runId
      )
      .run();
  }

  async recordFailure(
    runId: number,
    providerId: string,
    externalId: string | null,
    errorMessage: string,
    rawPayload: string | null,
    nowIso: string
  ): Promise<void> {
    await this.db
      .prepare(
        `INSERT INTO ingestion_failures (run_id, provider_id, external_id, error_message, raw_payload, created_at)
         VALUES (?, ?, ?, ?, ?, ?)`
      )
      .bind(runId, providerId, externalId, errorMessage, rawPayload, nowIso)
      .run();
  }

  async updateProviderState(
    providerId: string,
    enabled: boolean,
    success: boolean,
    errorMessage: string | null,
    nowIso: string
  ): Promise<void> {
    const existing = await this.db
      .prepare("SELECT consecutive_failures, last_success_at FROM provider_states WHERE provider_id = ?")
      .bind(providerId)
      .first<{ consecutive_failures: number; last_success_at: string | null }>();

    const consecutiveFailures = success ? 0 : (existing?.consecutive_failures ?? 0) + 1;
    const lastSuccessAt = success ? nowIso : (existing?.last_success_at ?? null);

    await this.db
      .prepare(
        `INSERT INTO provider_states (provider_id, enabled, last_run_at, last_success_at, consecutive_failures, last_error, updated_at)
         VALUES (?, ?, ?, ?, ?, ?, ?)
         ON CONFLICT(provider_id) DO UPDATE SET
           enabled = excluded.enabled,
           last_run_at = excluded.last_run_at,
           last_success_at = excluded.last_success_at,
           consecutive_failures = excluded.consecutive_failures,
           last_error = excluded.last_error,
           updated_at = excluded.updated_at`
      )
      .bind(providerId, enabled ? 1 : 0, nowIso, lastSuccessAt, consecutiveFailures, errorMessage, nowIso)
      .run();
  }

  async listRuns(limit = 20): Promise<unknown[]> {
    const res = await this.db
      .prepare("SELECT * FROM ingestion_runs ORDER BY id DESC LIMIT ?")
      .bind(limit)
      .all();
    return res.results ?? [];
  }

  async listFailures(limit = 50): Promise<unknown[]> {
    const res = await this.db
      .prepare("SELECT * FROM ingestion_failures ORDER BY id DESC LIMIT ?")
      .bind(limit)
      .all();
    return res.results ?? [];
  }

  async listDuplicateCandidates(limit = 50): Promise<unknown[]> {
    const res = await this.db
      .prepare("SELECT * FROM duplicate_candidates ORDER BY id DESC LIMIT ?")
      .bind(limit)
      .all();
    return res.results ?? [];
  }

  async listProviderStates(): Promise<unknown[]> {
    const res = await this.db
      .prepare("SELECT * FROM provider_states ORDER BY provider_id ASC")
      .all();
    return res.results ?? [];
  }
}
