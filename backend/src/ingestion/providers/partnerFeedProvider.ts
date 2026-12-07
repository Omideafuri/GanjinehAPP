import { normalizeRawListing } from "../normalizers/persianListingNormalizer.js";
import {
  ListingProvider,
  NormalizedListingRecord,
  ProviderStatusReport,
  RawListingRecord,
} from "../types/ingestion.js";

/**
 * Config-driven provider for future approved partner agency JSON feeds or
 * official platform APIs (e.g., Divar Kenar). Disabled by default until credentials
 * and an explicit agreement are configured via Worker secrets.
 */
export class PartnerFeedProvider implements ListingProvider {
  constructor(
    private readonly providerId: string,
    private readonly enabled: boolean,
    private readonly feedUrl?: string,
    private readonly apiToken?: string
  ) {}

  identifySource(): string {
    return this.providerId;
  }

  isEnabled(): boolean {
    return this.enabled && Boolean(this.feedUrl) && Boolean(this.apiToken);
  }

  async fetchListings(): Promise<RawListingRecord[]> {
    if (!this.isEnabled() || !this.feedUrl || !this.apiToken) {
      return [];
    }
    const response = await fetch(this.feedUrl, {
      method: "GET",
      headers: {
        Authorization: `Bearer ${this.apiToken}`,
        Accept: "application/json",
      },
    });
    if (!response.ok) {
      throw new Error(`Partner feed HTTP ${response.status}`);
    }
    const data = (await response.json()) as { items?: RawListingRecord[] };
    return Array.isArray(data.items) ? data.items : [];
  }

  async fetchListingDetails(externalId: string): Promise<RawListingRecord | null> {
    if (!this.isEnabled() || !this.feedUrl || !this.apiToken) {
      return null;
    }
    const response = await fetch(`${this.feedUrl}/${encodeURIComponent(externalId)}`, {
      method: "GET",
      headers: {
        Authorization: `Bearer ${this.apiToken}`,
        Accept: "application/json",
      },
    });
    if (response.status === 404) return null;
    if (!response.ok) {
      throw new Error(`Partner detail HTTP ${response.status}`);
    }
    return (await response.json()) as RawListingRecord;
  }

  normalizeListing(raw: RawListingRecord, collectedAtIso: string): NormalizedListingRecord | null {
    return normalizeRawListing(raw, this.providerId, collectedAtIso);
  }

  async reportProviderStatus(): Promise<ProviderStatusReport> {
    return {
      providerId: this.providerId,
      enabled: this.isEnabled(),
      healthy: this.isEnabled(),
      note: this.isEnabled()
        ? "Partner feed configured"
        : "Disabled: awaiting approved partner feed URL and secret token",
    };
  }
}
