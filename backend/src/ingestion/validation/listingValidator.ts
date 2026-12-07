import { NormalizedListingRecord } from "../types/ingestion.js";

export type ListingValidationResult =
  | { valid: true }
  | { valid: false; errors: string[] };

export function validateNormalizedListing(listing: NormalizedListingRecord): ListingValidationResult {
  const errors: string[] = [];

  if (!listing.externalId.trim()) errors.push("Missing externalId");
  if (!listing.title.trim()) errors.push("Missing title");
  if (listing.areaSqm <= 0) errors.push("Area must be positive");
  if (listing.bedrooms < 0) errors.push("Bedrooms cannot be negative");
  if (listing.priceToman !== null && listing.priceToman < 0) errors.push("Price cannot be negative");
  if (listing.depositToman !== null && listing.depositToman < 0) errors.push("Deposit cannot be negative");
  if (listing.rentToman !== null && listing.rentToman < 0) errors.push("Rent cannot be negative");

  return errors.length === 0 ? { valid: true } : { valid: false, errors };
}
