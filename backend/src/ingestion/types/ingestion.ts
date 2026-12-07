import {
  LocationPrecision,
  PropertyCategory,
  TransactionType,
} from "../../types/property.js";

export type LifecycleStatus =
  | "active"
  | "updated"
  | "unavailable"
  | "expired"
  | "pending_review";

export type TransactionSubtype =
  | "SALE"
  | "RENT"
  | "PRE_SALE"
  | "FULL_MORTGAGE"
  | "MORTGAGE_RENT";

export type ImagePermissionStatus =
  | "permitted"
  | "reference_only"
  | "restricted"
  | "unverified";

export type ImageProcessingStatus = "ready" | "pending" | "blocked";

export interface RawListingImage {
  url: string;
  permissionStatus?: ImagePermissionStatus;
}

export interface RawListingRecord {
  externalId: string;
  sourceUrl?: string;
  title: string;
  description?: string;
  categoryText?: string;
  transactionText?: string;
  priceText?: string | number | null;
  depositText?: string | number | null;
  rentText?: string | number | null;
  areaText?: string | number | null;
  bedroomsText?: string | number | null;
  constructionYearText?: string | number | null;
  floorText?: string | null;
  cityText?: string | null;
  neighborhoodText?: string | null;
  address?: string | null;
  latitude?: number | null;
  longitude?: number | null;
  locationPrecision?: LocationPrecision;
  images?: Array<string | RawListingImage>;
  features?: string[];
  publishedAt?: string | null;
  isSampleData?: boolean;
}

export interface NormalizedImageRecord {
  source: string;
  originalUrl: string;
  displayUrl: string | null;
  sortOrder: number;
  retrievedAt: string;
  processingStatus: ImageProcessingStatus;
  permissionStatus: ImagePermissionStatus;
}

export interface NormalizedListingRecord {
  id: string;
  source: string;
  externalId: string;
  title: string;
  description: string;
  searchText: string;
  category: PropertyCategory;
  transactionType: TransactionType;
  transactionSubtype: TransactionSubtype;
  priceToman: number | null;
  depositToman: number | null;
  rentToman: number | null;
  areaSqm: number;
  bedrooms: number;
  constructionYear: number | null;
  floor: number | null;
  totalFloors: number | null;
  neighborhoodId: string | null;
  neighborhoodName: string;
  address: string | null;
  latitude: number | null;
  longitude: number | null;
  locationPrecision: LocationPrecision;
  images: NormalizedImageRecord[];
  features: string[];
  publishedAt: string;
  verificationStatus: string;
  isSampleData: boolean;
  isFeatured: boolean;
  isComparable: boolean;
  lifecycleStatus: LifecycleStatus;
  rawPayload: string;
}

export interface ProviderStatusReport {
  providerId: string;
  enabled: boolean;
  healthy: boolean;
  lastError?: string;
  note?: string;
}

export interface ProviderConfig {
  providerId: string;
  enabled: boolean;
  maxRetries: number;
  expirationAfterMissedRuns: number;
}

export interface ListingProvider {
  identifySource(): string;
  isEnabled(): boolean;
  fetchListings(): Promise<RawListingRecord[]>;
  fetchListingDetails(externalId: string): Promise<RawListingRecord | null>;
  normalizeListing(raw: RawListingRecord, collectedAtIso: string): NormalizedListingRecord | null;
  reportProviderStatus(): Promise<ProviderStatusReport>;
}

export interface IngestionRunSummary {
  runId?: number;
  providerId: string;
  status: "completed" | "failed" | "skipped";
  recordsFetched: number;
  recordsValid: number;
  recordsRejected: number;
  recordsInserted: number;
  recordsUpdated: number;
  suspectedDuplicates: number;
  errorsCount: number;
  durationMs: number;
}
