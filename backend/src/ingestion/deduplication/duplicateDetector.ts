import { normalizePersianText } from "../../utils/persian.js";
import { NormalizedListingRecord } from "../types/ingestion.js";

export interface ExistingListingFingerprint {
  id: string;
  source: string;
  externalId: string | null;
  title: string;
  category: string;
  priceToman: number | null;
  areaSqm: number;
  bedrooms: number;
  neighborhoodId: string | null;
}

export interface DuplicateMatch {
  primaryPropertyId: string;
  confidenceScore: number;
  matchReasons: string[];
}

export function computeTitleTokenSimilarity(a: string, b: string): number {
  const tokensA = new Set(normalizePersianText(a).split(" ").filter(Boolean));
  const tokensB = new Set(normalizePersianText(b).split(" ").filter(Boolean));
  if (tokensA.size === 0 || tokensB.size === 0) return 0;

  let intersection = 0;
  for (const t of tokensA) {
    if (tokensB.has(t)) intersection += 1;
  }
  const union = tokensA.size + tokensB.size - intersection;
  return union === 0 ? 0 : intersection / union;
}

/**
 * Layered duplicate detection across existing D1 listings.
 * Never flags a duplicate on a single weak signal; requires multiple corroborating signals.
 */
export function findSuspectedDuplicates(
  incoming: NormalizedListingRecord,
  existingList: ExistingListingFingerprint[]
): DuplicateMatch[] {
  const matches: DuplicateMatch[] = [];

  for (const existing of existingList) {
    // Same source + externalId is an update, not a cross-source duplicate candidate
    if (existing.source === incoming.source && existing.externalId === incoming.externalId) {
      continue;
    }

    if (existing.category !== incoming.category) {
      continue;
    }

    const reasons: string[] = [];
    let score = 0;

    // 1. Area proximity (within 3%)
    if (existing.areaSqm > 0 && incoming.areaSqm > 0) {
      const areaDiff = Math.abs(existing.areaSqm - incoming.areaSqm) / Math.max(existing.areaSqm, incoming.areaSqm);
      if (areaDiff <= 0.03) {
        score += 0.25;
        reasons.push("area_match");
      }
    }

    // 2. Price proximity (within 5%)
    if (existing.priceToman !== null && incoming.priceToman !== null && existing.priceToman > 0) {
      const priceDiff =
        Math.abs(existing.priceToman - incoming.priceToman) /
        Math.max(existing.priceToman, incoming.priceToman);
      if (priceDiff <= 0.05) {
        score += 0.25;
        reasons.push("price_match");
      }
    }

    // 3. Bedroom match
    if (existing.bedrooms === incoming.bedrooms) {
      score += 0.15;
      reasons.push("bedrooms_match");
    }

    // 4. Neighborhood match
    if (existing.neighborhoodId && incoming.neighborhoodId && existing.neighborhoodId === incoming.neighborhoodId) {
      score += 0.15;
      reasons.push("neighborhood_match");
    }

    // 5. Title similarity
    const titleSim = computeTitleTokenSimilarity(existing.title, incoming.title);
    if (titleSim >= 0.6) {
      score += 0.25 * titleSim;
      reasons.push("title_similarity");
    }

    // Require strong multi-signal corroboration (at least 3 signals and score >= 0.75)
    if (reasons.length >= 3 && score >= 0.75) {
      matches.push({
        primaryPropertyId: existing.id,
        confidenceScore: Number(score.toFixed(2)),
        matchReasons: reasons,
      });
    }
  }

  return matches.sort((a, b) => b.confidenceScore - a.confidenceScore);
}
