import { normalizePersianDigits, normalizePersianText } from "../../utils/persian.js";
import { classifyPropertyCategory, classifyTransactionType } from "../classifiers/propertyClassifier.js";
import {
  NormalizedImageRecord,
  NormalizedListingRecord,
  RawListingRecord,
} from "../types/ingestion.js";

/**
 * Parses a Persian/English price string or number into Iranian Toman.
 * Converts Rial values (ريال / ریال) to Toman by dividing by 10.
 * Returns null for unknown, negotiable ("توافقی"), or invalid values (never converts unknown to 0).
 */
export function parseCurrencyToToman(raw: string | number | null | undefined): number | null {
  if (raw === null || raw === undefined) return null;
  if (typeof raw === "number") {
    return Number.isFinite(raw) && raw >= 0 ? Math.round(raw) : null;
  }

  const trimmed = raw.trim();
  if (!trimmed) return null;

  const normalized = normalizePersianText(trimmed)
    .replaceAll("٬", "")
    .replaceAll("٫", ".")
    .replace(/(\d+)\/(\d+)/g, "$1.$2");

  if (
    normalized.includes("توافقی") ||
    normalized.includes("نامشخص") ||
    normalized.includes("تماس")
  ) {
    return null;
  }

  if (normalized.includes("رایگان") || normalized.includes("مجانی")) {
    return 0;
  }

  const isRial = normalized.includes("ریال");
  let valueInInputUnit: number | null = null;

  const billionMatch = normalized.match(/([\d.,]+)\s*میلیارد/);
  const millionMatch = normalized.match(/([\d.,]+)\s*میلیون/);

  if (billionMatch || millionMatch) {
    let total = 0;
    if (billionMatch) {
      const b = Number.parseFloat(billionMatch[1].replace(/,/g, ""));
      if (!Number.isNaN(b)) total += b * 1_000_000_000;
    }
    if (millionMatch) {
      const m = Number.parseFloat(millionMatch[1].replace(/,/g, ""));
      if (!Number.isNaN(m)) total += m * 1_000_000;
    }
    valueInInputUnit = total > 0 ? total : null;
  } else {
    const digitsOnly = normalized.replace(/[^\d]/g, "");
    if (digitsOnly.length > 0) {
      const parsed = Number.parseInt(digitsOnly, 10);
      if (Number.isSafeInteger(parsed)) {
        valueInInputUnit = parsed;
      }
    }
  }

  if (valueInInputUnit === null) return null;
  const toman = isRial ? Math.round(valueInInputUnit / 10) : Math.round(valueInInputUnit);
  return toman >= 0 ? toman : null;
}

export function parseAreaSqm(raw: string | number | null | undefined): number | null {
  if (raw === null || raw === undefined) return null;
  if (typeof raw === "number") {
    return Number.isFinite(raw) && raw > 0 ? Math.round(raw) : null;
  }
  const ascii = normalizePersianDigits(raw).replace(/[^\d]/g, "");
  if (!ascii) return null;
  const val = Number.parseInt(ascii, 10);
  return Number.isSafeInteger(val) && val > 0 ? val : null;
}

export function parseBedrooms(raw: string | number | null | undefined): number {
  if (raw === null || raw === undefined) return 0;
  if (typeof raw === "number") {
    return Number.isFinite(raw) && raw >= 0 ? Math.round(raw) : 0;
  }
  const norm = normalizePersianText(raw);
  if (norm.includes("بدون خواب")) return 0;
  const digits = norm.match(/\d+/)?.[0];
  if (digits) {
    const parsed = Number.parseInt(digits, 10);
    return Number.isSafeInteger(parsed) && parsed >= 0 ? parsed : 0;
  }
  if (norm.includes("یک") || norm.includes("تک")) return 1;
  if (norm.includes("دو")) return 2;
  if (norm.includes("سه")) return 3;
  if (norm.includes("چهار")) return 4;
  return 0;
}

export function parseConstructionYear(raw: string | number | null | undefined): number | null {
  if (raw === null || raw === undefined) return null;
  if (typeof raw === "number") {
    return raw >= 1300 && raw <= 1450 ? Math.round(raw) : null;
  }
  const ascii = normalizePersianDigits(raw).match(/\d{4}/)?.[0];
  if (!ascii) return null;
  const year = Number.parseInt(ascii, 10);
  return year >= 1300 && year <= 1450 ? year : null;
}

export function parseFloorInfo(raw: string | null | undefined): {
  floor: number | null;
  totalFloors: number | null;
} {
  if (!raw) return { floor: null, totalFloors: null };
  const norm = normalizePersianText(raw);
  if (norm.includes("همکف")) {
    const totalMatch = norm.match(/از\s*(\d+)/);
    return {
      floor: 0,
      totalFloors: totalMatch ? Number.parseInt(totalMatch[1], 10) : null,
    };
  }
  const nums = norm.match(/\d+/g);
  if (!nums || nums.length === 0) return { floor: null, totalFloors: null };
  const floor = Number.parseInt(nums[0], 10);
  const totalFloors = nums.length > 1 ? Number.parseInt(nums[1], 10) : null;
  return {
    floor: Number.isSafeInteger(floor) ? floor : null,
    totalFloors: totalFloors !== null && Number.isSafeInteger(totalFloors) ? totalFloors : null,
  };
}

export function buildNormalizedImages(
  rawImages: RawListingRecord["images"],
  source: string,
  retrievedAt: string
): NormalizedImageRecord[] {
  if (!rawImages || rawImages.length === 0) return [];
  return rawImages
    .map((item, idx): NormalizedImageRecord | null => {
      const url = typeof item === "string" ? item.trim() : item.url.trim();
      if (!url) return null;
      const permission =
        typeof item === "string" ? "unverified" : (item.permissionStatus ?? "unverified");
      const permitted = permission === "permitted";
      return {
        source,
        originalUrl: url,
        displayUrl: permitted ? url : null,
        sortOrder: idx,
        retrievedAt,
        processingStatus: permitted ? "ready" : "blocked",
        permissionStatus: permission,
      };
    })
    .filter((img): img is NormalizedImageRecord => img !== null);
}

export function normalizeRawListing(
  raw: RawListingRecord,
  source: string,
  collectedAtIso: string
): NormalizedListingRecord | null {
  const externalId = raw.externalId?.trim();
  const title = raw.title?.trim();
  if (!externalId || !title) return null;

  const areaSqm = parseAreaSqm(raw.areaText);
  if (areaSqm === null) return null;

  const description = (raw.description ?? "").trim();
  const category = classifyPropertyCategory(raw.categoryText, title);
  const { transactionType, transactionSubtype } = classifyTransactionType(raw.transactionText, title);
  const priceToman = parseCurrencyToToman(raw.priceText);
  const depositToman = parseCurrencyToToman(raw.depositText);
  const rentToman = parseCurrencyToToman(raw.rentText);
  const bedrooms = parseBedrooms(raw.bedroomsText);
  const constructionYear = parseConstructionYear(raw.constructionYearText);
  const { floor, totalFloors } = parseFloorInfo(raw.floorText);

  const neighborhoodName = (raw.neighborhoodText ?? "").trim();
  const searchText = normalizePersianText(
    `${title} ${description} ${neighborhoodName} ${raw.categoryText ?? ""}`
  );

  const precision = raw.locationPrecision ?? (
    raw.latitude != null && raw.longitude != null ? "approximate" : "unavailable"
  );

  return {
    id: `${source}:${externalId}`,
    source,
    externalId,
    title,
    description,
    searchText,
    category,
    transactionType,
    transactionSubtype,
    priceToman,
    depositToman,
    rentToman,
    areaSqm,
    bedrooms,
    constructionYear,
    floor,
    totalFloors,
    neighborhoodId: null,
    neighborhoodName,
    address: raw.address?.trim() || null,
    latitude: precision === "unavailable" ? null : (raw.latitude ?? null),
    longitude: precision === "unavailable" ? null : (raw.longitude ?? null),
    locationPrecision: precision,
    images: buildNormalizedImages(raw.images, source, collectedAtIso),
    features: (raw.features ?? []).map((f) => f.trim()).filter((f) => f.length > 0),
    publishedAt: raw.publishedAt?.trim() || collectedAtIso,
    verificationStatus: raw.isSampleData ? "synthetic_test" : "unverified",
    isSampleData: Boolean(raw.isSampleData),
    isFeatured: false,
    isComparable: true,
    lifecycleStatus: "active",
    rawPayload: JSON.stringify(raw),
  };
}
