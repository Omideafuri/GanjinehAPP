/**
 * Persian text normalization utilities adapted from D:\Antigravity\divar-watcher\src\utils\persian.ts.
 */

const PERSIAN_DIGITS = ["۰", "۱", "۲", "۳", "۴", "۵", "۶", "۷", "۸", "۹"];
const ARABIC_DIGITS = ["٠", "١", "٢", "٣", "٤", "٥", "٦", "٧", "٨", "٩"];

export function normalizePersianDigits(input: string): string {
  if (!input) return "";
  let result = input;
  for (let i = 0; i < 10; i++) {
    result = result.replaceAll(PERSIAN_DIGITS[i], i.toString());
    result = result.replaceAll(ARABIC_DIGITS[i], i.toString());
  }
  return result;
}

export function normalizePersianText(input: string): string {
  if (!input) return "";

  let text = normalizePersianDigits(input);

  text = text
    .replaceAll("ي", "ی")
    .replaceAll("ى", "ی")
    .replaceAll("ك", "ک")
    .replaceAll("ة", "ه")
    .replaceAll("أ", "ا")
    .replaceAll("إ", "ا")
    .replaceAll("ـ", "")
    .replace(/[\u200c\u200f\u200e]/g, " ")
    .replace(/[\u064B-\u065F\u0670]/g, "")
    .toLowerCase();

  return text.replace(/\s+/g, " ").trim();
}

export function buildSearchTokens(input: string): string[] {
  const normalized = normalizePersianText(input);
  if (!normalized) return [];
  return normalized.split(" ").filter((t) => t.length > 0);
}

/**
 * Escapes SQL LIKE wildcards (%, _, \) so user input cannot alter LIKE patterns.
 */
export function escapeLikePattern(token: string): string {
  return token.replace(/[\\%_]/g, "\\$&");
}
