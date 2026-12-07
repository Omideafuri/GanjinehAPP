export type PropertyCategory =
  | "APARTMENT"
  | "HOUSE_VILLA"
  | "LAND"
  | "SHOP_COMMERCIAL"
  | "OFFICE"
  | "OTHER";

export type TransactionType = "SALE" | "RENT" | "PRE_SALE";

export type LocationPrecision = "verified" | "approximate" | "unavailable";

export type PropertySort = "NEWEST" | "CHEAPEST" | "MOST_EXPENSIVE" | "LARGEST_AREA";

export interface PropertyDto {
  id: string;
  source: string;
  externalId: string | null;
  title: string;
  description: string;
  category: PropertyCategory;
  transactionType: TransactionType;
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
  images: string[];
  features: string[];
  publishedAt: string;
  firstSeenAt: string;
  lastSeenAt: string;
  verificationStatus: string;
  isSampleData: boolean;
  isFeatured: boolean;
  isComparable: boolean;
}

export interface NeighborhoodDto {
  id: string;
  city: string;
  nameFa: string;
  latitude: number | null;
  longitude: number | null;
  imageUrl: string | null;
  listingCount: number;
}

export interface PropertyQueryFilters {
  page: number;
  limit: number;
  query?: string;
  category?: PropertyCategory;
  transactionType?: TransactionType;
  minPrice?: number;
  maxPrice?: number;
  minArea?: number;
  maxArea?: number;
  minBedrooms?: number;
  neighborhood?: string;
  sort: PropertySort;
  featuredOnly?: boolean;
}

export interface PaginatedPropertiesResult {
  items: PropertyDto[];
  page: number;
  limit: number;
  total: number;
  hasMore: boolean;
}
