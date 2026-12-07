import { normalizePersianText } from "../../utils/persian.js";
import { NormalizedListingRecord, RawListingRecord } from "../types/ingestion.js";

export interface NeighborhoodRef {
  id: string;
  nameFa: string;
  nameNormalized: string;
}

export type RashtFilterDecision =
  | { status: "accepted"; neighborhoodId: string | null }
  | { status: "pending_review"; neighborhoodId: null; reason: string }
  | { status: "rejected"; reason: string };

const NON_RASHT_CITIES = [
  "تهران",
  "کرج",
  "اصفهان",
  "شیراز",
  "مشهد",
  "تبریز",
  "انزلی",
  "بندر انزلی",
  "لاهیجان",
  "لنگرود",
  "فومن",
  "صومعه سرا",
  "آستارا",
  "تالش",
  "رودسر",
];

// Conservative bounding box for Rasht urban & suburban area
const RASHT_BOUNDS = {
  minLat: 37.18,
  maxLat: 37.38,
  minLng: 49.48,
  maxLng: 49.70,
};

export function evaluateRashtLocation(
  raw: RawListingRecord,
  normalized: NormalizedListingRecord,
  neighborhoods: NeighborhoodRef[]
): RashtFilterDecision {
  const cityNorm = normalizePersianText(raw.cityText ?? "");
  if (cityNorm) {
    const isNonRasht = NON_RASHT_CITIES.some((c) => cityNorm.includes(normalizePersianText(c)));
    if (isNonRasht) {
      return { status: "rejected", reason: `City outside Rasht: ${raw.cityText}` };
    }
  }

  // Check coordinate bounds if coordinates are provided
  if (normalized.latitude !== null && normalized.longitude !== null) {
    const inBounds =
      normalized.latitude >= RASHT_BOUNDS.minLat &&
      normalized.latitude <= RASHT_BOUNDS.maxLat &&
      normalized.longitude >= RASHT_BOUNDS.minLng &&
      normalized.longitude <= RASHT_BOUNDS.maxLng;
    if (!inBounds) {
      return { status: "rejected", reason: "Coordinates outside Rasht bounding box" };
    }
  }

  // Match against DB-backed Rasht neighborhoods using structured neighborhood/address fields first
  const hoodNorm = normalizePersianText(normalized.neighborhoodName);
  const addrNorm = normalizePersianText(normalized.address ?? "");

  const matchedNeighborhood = neighborhoods.find(
    (n) =>
      (hoodNorm && hoodNorm.includes(n.nameNormalized)) ||
      (addrNorm && addrNorm.includes(n.nameNormalized))
  );

  if (cityNorm.includes("رشت")) {
    return { status: "accepted", neighborhoodId: matchedNeighborhood?.id ?? null };
  }

  if (matchedNeighborhood) {
    return { status: "accepted", neighborhoodId: matchedNeighborhood.id };
  }

  if (normalized.latitude !== null && normalized.longitude !== null) {
    return { status: "accepted", neighborhoodId: null };
  }

  // Do NOT classify as Rasht merely because description mentions "رشت" in passing
  return {
    status: "pending_review",
    neighborhoodId: null,
    reason: "Uncertain location: no explicit Rasht city, coordinates, or known Rasht neighborhood",
  };
}
