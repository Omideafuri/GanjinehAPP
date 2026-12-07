import { PropertyCategory, TransactionType } from "../../types/property.js";
import { normalizePersianText } from "../../utils/persian.js";
import { TransactionSubtype } from "../types/ingestion.js";

export function classifyPropertyCategory(
  categoryText?: string | null,
  title?: string | null
): PropertyCategory {
  const combined = normalizePersianText(`${categoryText ?? ""} ${title ?? ""}`);
  if (!combined) return "OTHER";

  if (combined.includes("اپارتمان") || combined.includes("آپارتمان") || combined.includes("پنت هاوس") || combined.includes("پنتهاوس")) {
    return "APARTMENT";
  }
  if (combined.includes("ویلا") || combined.includes("خانه")) {
    return "HOUSE_VILLA";
  }
  if (combined.includes("زمین") || combined.includes("کلنگی")) {
    return "LAND";
  }
  if (combined.includes("دفتر") || combined.includes("اداری")) {
    return "OFFICE";
  }
  if (combined.includes("مغازه") || combined.includes("تجاری")) {
    return "SHOP_COMMERCIAL";
  }
  return "OTHER";
}

export function classifyTransactionType(
  transactionText?: string | null,
  title?: string | null
): { transactionType: TransactionType; transactionSubtype: TransactionSubtype } {
  const combined = normalizePersianText(`${transactionText ?? ""} ${title ?? ""}`);

  if (combined.includes("پیش فروش") || combined.includes("پیس فروش")) {
    return { transactionType: "PRE_SALE", transactionSubtype: "PRE_SALE" };
  }
  if (combined.includes("رهن کامل")) {
    return { transactionType: "RENT", transactionSubtype: "FULL_MORTGAGE" };
  }
  if (combined.includes("رهن و اجاره") || (combined.includes("رهن") && combined.includes("اجاره"))) {
    return { transactionType: "RENT", transactionSubtype: "MORTGAGE_RENT" };
  }
  if (combined.includes("اجاره") || combined.includes("کرایه")) {
    return { transactionType: "RENT", transactionSubtype: "RENT" };
  }
  return { transactionType: "SALE", transactionSubtype: "SALE" };
}
