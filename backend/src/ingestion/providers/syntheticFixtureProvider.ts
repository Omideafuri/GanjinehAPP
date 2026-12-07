import { normalizeRawListing } from "../normalizers/persianListingNormalizer.js";
import {
  ListingProvider,
  NormalizedListingRecord,
  ProviderStatusReport,
  RawListingRecord,
} from "../types/ingestion.js";

/**
 * Local synthetic fixture provider for pipeline testing and offline verification.
 * All records are tagged `isSampleData = true` and `source = "synthetic_fixture"`.
 * Must remain disabled in production environments.
 */
export class SyntheticFixtureProvider implements ListingProvider {
  constructor(
    private readonly enabled: boolean,
    private readonly fixtures: RawListingRecord[] = []
  ) {}

  identifySource(): string {
    return "synthetic_fixture";
  }

  isEnabled(): boolean {
    return this.enabled;
  }

  async fetchListings(): Promise<RawListingRecord[]> {
    if (!this.enabled) return [];
    return this.fixtures.map((f) => ({ ...f, isSampleData: true }));
  }

  async fetchListingDetails(externalId: string): Promise<RawListingRecord | null> {
    if (!this.enabled) return null;
    const found = this.fixtures.find((f) => f.externalId === externalId);
    return found ? { ...found, isSampleData: true } : null;
  }

  normalizeListing(raw: RawListingRecord, collectedAtIso: string): NormalizedListingRecord | null {
    return normalizeRawListing({ ...raw, isSampleData: true }, this.identifySource(), collectedAtIso);
  }

  async reportProviderStatus(): Promise<ProviderStatusReport> {
    return {
      providerId: this.identifySource(),
      enabled: this.enabled,
      healthy: true,
      note: "Synthetic test fixture provider (non-production)",
    };
  }
}
