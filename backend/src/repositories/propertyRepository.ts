import {
  LocationPrecision,
  NeighborhoodDto,
  PaginatedPropertiesResult,
  PropertyCategory,
  PropertyDto,
  PropertyQueryFilters,
  TransactionType,
} from "../types/property.js";
import { buildSearchTokens, escapeLikePattern, normalizePersianText } from "../utils/persian.js";

interface PropertyRow {
  id: string;
  source: string;
  external_id: string | null;
  title: string;
  description: string;
  category: string;
  transaction_type: string;
  price: number | null;
  deposit: number | null;
  rent: number | null;
  area: number;
  bedrooms: number;
  construction_year: number | null;
  floor: number | null;
  total_floors: number | null;
  neighborhood_id: string | null;
  neighborhood_name: string;
  address: string | null;
  latitude: number | null;
  longitude: number | null;
  location_precision: string;
  published_at: string;
  first_seen_at: string;
  last_seen_at: string;
  verification_status: string;
  is_sample_data: number;
  is_featured: number;
  is_comparable: number;
}

interface ImageRow {
  property_id: string;
  image_url: string;
}

interface FeatureRow {
  property_id: string;
  feature_name: string;
}

interface NeighborhoodRow {
  id: string;
  city: string;
  name_fa: string;
  latitude: number | null;
  longitude: number | null;
  image_url: string | null;
  listing_count: number;
}

export class PropertyRepository {
  constructor(private readonly db: D1Database) {}

  async checkHealth(): Promise<boolean> {
    const row = await this.db.prepare("SELECT 1 AS ok").first<{ ok: number }>();
    return row?.ok === 1;
  }

  async findProperties(filters: PropertyQueryFilters): Promise<PaginatedPropertiesResult> {
    const whereClauses: string[] = [];
    const params: unknown[] = [];

    if (filters.featuredOnly) {
      whereClauses.push("p.is_featured = 1");
    }

    if (filters.category) {
      whereClauses.push("p.category = ?");
      params.push(filters.category);
    }

    if (filters.transactionType) {
      whereClauses.push("p.transaction_type = ?");
      params.push(filters.transactionType);
    }

    if (filters.minPrice !== undefined) {
      whereClauses.push("p.price IS NOT NULL AND p.price >= ?");
      params.push(filters.minPrice);
    }

    if (filters.maxPrice !== undefined) {
      whereClauses.push("p.price IS NOT NULL AND p.price <= ?");
      params.push(filters.maxPrice);
    }

    if (filters.minArea !== undefined) {
      whereClauses.push("p.area >= ?");
      params.push(filters.minArea);
    }

    if (filters.maxArea !== undefined) {
      whereClauses.push("p.area <= ?");
      params.push(filters.maxArea);
    }

    if (filters.minBedrooms !== undefined) {
      whereClauses.push("p.bedrooms >= ?");
      params.push(filters.minBedrooms);
    }

    if (filters.neighborhood) {
      const normNeighborhood = escapeLikePattern(normalizePersianText(filters.neighborhood));
      if (normNeighborhood.length > 0) {
        whereClauses.push(
          "(p.neighborhood_id = ? OR LOWER(p.neighborhood_name) LIKE ? ESCAPE '\\' OR COALESCE(n.name_normalized, '') LIKE ? ESCAPE '\\')"
        );
        params.push(normNeighborhood, `%${normNeighborhood}%`, `%${normNeighborhood}%`);
      }
    }

    if (filters.query) {
      const tokens = buildSearchTokens(filters.query);
      for (const token of tokens) {
        const escaped = escapeLikePattern(token);
        whereClauses.push(
          "(p.search_text LIKE ? ESCAPE '\\' OR LOWER(p.title) LIKE ? ESCAPE '\\' OR LOWER(p.description) LIKE ? ESCAPE '\\' OR LOWER(p.neighborhood_name) LIKE ? ESCAPE '\\')"
        );
        const pattern = `%${escaped}%`;
        params.push(pattern, pattern, pattern, pattern);
      }
    }

    const whereSql = whereClauses.length > 0 ? `WHERE ${whereClauses.join(" AND ")}` : "";

    const orderBySql = (() => {
      switch (filters.sort) {
        case "CHEAPEST":
          return "ORDER BY (p.price IS NULL) ASC, p.price ASC, p.published_at DESC";
        case "MOST_EXPENSIVE":
          return "ORDER BY (p.price IS NULL) ASC, p.price DESC, p.published_at DESC";
        case "LARGEST_AREA":
          return "ORDER BY p.area DESC, p.published_at DESC";
        case "NEWEST":
        default:
          return "ORDER BY p.published_at DESC";
      }
    })();

    const countSql = `
      SELECT COUNT(*) AS total
      FROM properties p
      LEFT JOIN neighborhoods n ON p.neighborhood_id = n.id
      ${whereSql}
    `;
    const countRow = await this.db
      .prepare(countSql)
      .bind(...params)
      .first<{ total: number }>();
    const total = countRow?.total ?? 0;

    const offset = (filters.page - 1) * filters.limit;
    const dataSql = `
      SELECT
        p.id, p.source, p.external_id, p.title, p.description, p.category,
        p.transaction_type, p.price, p.deposit, p.rent, p.area, p.bedrooms,
        p.construction_year, p.floor, p.total_floors, p.neighborhood_id,
        p.neighborhood_name, p.address, p.latitude, p.longitude,
        p.location_precision, p.published_at, p.first_seen_at, p.last_seen_at,
        p.verification_status, p.is_sample_data, p.is_featured, p.is_comparable
      FROM properties p
      LEFT JOIN neighborhoods n ON p.neighborhood_id = n.id
      ${whereSql}
      ${orderBySql}
      LIMIT ? OFFSET ?
    `;

    const rowsResult = await this.db
      .prepare(dataSql)
      .bind(...params, filters.limit, offset)
      .all<PropertyRow>();
    const rows = rowsResult.results ?? [];

    const items = await this.hydrateProperties(rows);
    return {
      items,
      page: filters.page,
      limit: filters.limit,
      total,
      hasMore: offset + items.length < total,
    };
  }

  async findById(id: string): Promise<PropertyDto | null> {
    const row = await this.db
      .prepare(
        `
        SELECT
          id, source, external_id, title, description, category,
          transaction_type, price, deposit, rent, area, bedrooms,
          construction_year, floor, total_floors, neighborhood_id,
          neighborhood_name, address, latitude, longitude,
          location_precision, published_at, first_seen_at, last_seen_at,
          verification_status, is_sample_data, is_featured, is_comparable
        FROM properties
        WHERE id = ?
        LIMIT 1
        `
      )
      .bind(id)
      .first<PropertyRow>();

    if (!row) return null;
    const hydrated = await this.hydrateProperties([row]);
    return hydrated[0] ?? null;
  }

  async listNeighborhoods(): Promise<NeighborhoodDto[]> {
    const result = await this.db
      .prepare(
        `
        SELECT
          n.id, n.city, n.name_fa, n.latitude, n.longitude, n.image_url,
          COUNT(p.id) AS listing_count
        FROM neighborhoods n
        LEFT JOIN properties p ON p.neighborhood_id = n.id
        GROUP BY n.id
        ORDER BY listing_count DESC, n.name_fa ASC
        `
      )
      .all<NeighborhoodRow>();

    return (result.results ?? []).map((r) => ({
      id: r.id,
      city: r.city,
      nameFa: r.name_fa,
      latitude: r.latitude,
      longitude: r.longitude,
      imageUrl: r.image_url,
      listingCount: r.listing_count ?? 0,
    }));
  }

  private async hydrateProperties(rows: PropertyRow[]): Promise<PropertyDto[]> {
    if (rows.length === 0) return [];

    const ids = rows.map((r) => r.id);
    const placeholders = ids.map(() => "?").join(", ");

    const [imagesRes, featuresRes] = await Promise.all([
      this.db
        .prepare(
          `SELECT property_id, image_url FROM property_images WHERE property_id IN (${placeholders}) ORDER BY sort_order ASC`
        )
        .bind(...ids)
        .all<ImageRow>(),
      this.db
        .prepare(
          `SELECT property_id, feature_name FROM property_features WHERE property_id IN (${placeholders}) ORDER BY id ASC`
        )
        .bind(...ids)
        .all<FeatureRow>(),
    ]);

    const imagesByProp = new Map<string, string[]>();
    for (const img of imagesRes.results ?? []) {
      const list = imagesByProp.get(img.property_id) ?? [];
      list.push(img.image_url);
      imagesByProp.set(img.property_id, list);
    }

    const featuresByProp = new Map<string, string[]>();
    for (const feat of featuresRes.results ?? []) {
      const list = featuresByProp.get(feat.property_id) ?? [];
      list.push(feat.feature_name);
      featuresByProp.set(feat.property_id, list);
    }

    return rows.map((r) => ({
      id: r.id,
      source: r.source,
      externalId: r.external_id,
      title: r.title,
      description: r.description,
      category: r.category as PropertyCategory,
      transactionType: r.transaction_type as TransactionType,
      priceToman: r.price,
      depositToman: r.deposit,
      rentToman: r.rent,
      areaSqm: r.area,
      bedrooms: r.bedrooms,
      constructionYear: r.construction_year,
      floor: r.floor,
      totalFloors: r.total_floors,
      neighborhoodId: r.neighborhood_id,
      neighborhoodName: r.neighborhood_name,
      address: r.address,
      latitude: r.location_precision === "unavailable" ? null : r.latitude,
      longitude: r.location_precision === "unavailable" ? null : r.longitude,
      locationPrecision: r.location_precision as LocationPrecision,
      images: imagesByProp.get(r.id) ?? [],
      features: featuresByProp.get(r.id) ?? [],
      publishedAt: r.published_at,
      firstSeenAt: r.first_seen_at,
      lastSeenAt: r.last_seen_at,
      verificationStatus: r.verification_status,
      isSampleData: r.is_sample_data === 1,
      isFeatured: r.is_featured === 1,
      isComparable: r.is_comparable === 1,
    }));
  }
}
