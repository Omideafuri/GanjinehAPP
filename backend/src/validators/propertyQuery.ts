import { z } from "zod";
import {
  PropertyCategory,
  PropertyQueryFilters,
  PropertySort,
  TransactionType,
} from "../types/property.js";
import { normalizePersianDigits, normalizePersianText } from "../utils/persian.js";

const CATEGORY_MAP: Record<string, PropertyCategory> = {
  APARTMENT: "APARTMENT",
  "اپارتمان": "APARTMENT",
  "آپارتمان": "APARTMENT",
  HOUSE_VILLA: "HOUSE_VILLA",
  "خانه و ویلا": "HOUSE_VILLA",
  "ویلا": "HOUSE_VILLA",
  "خانه": "HOUSE_VILLA",
  LAND: "LAND",
  "زمین": "LAND",
  SHOP_COMMERCIAL: "SHOP_COMMERCIAL",
  "مغازه": "SHOP_COMMERCIAL",
  "تجاری": "SHOP_COMMERCIAL",
  OFFICE: "OFFICE",
  "دفتر کار": "OFFICE",
  OTHER: "OTHER",
  "سایر": "OTHER",
};

const TRANSACTION_MAP: Record<string, TransactionType> = {
  SALE: "SALE",
  "فروش": "SALE",
  RENT: "RENT",
  "اجاره": "RENT",
  PRE_SALE: "PRE_SALE",
  "پیش فروش": "PRE_SALE",
  "پیش‌فروش": "PRE_SALE",
};

const SORT_MAP: Record<string, PropertySort> = {
  NEWEST: "NEWEST",
  "جدیدترین": "NEWEST",
  CHEAPEST: "CHEAPEST",
  "ارزان ترین": "CHEAPEST",
  "ارزان‌ترین": "CHEAPEST",
  MOST_EXPENSIVE: "MOST_EXPENSIVE",
  "گران ترین": "MOST_EXPENSIVE",
  "گران‌ترین": "MOST_EXPENSIVE",
  LARGEST_AREA: "LARGEST_AREA",
  "بیشترین متراژ": "LARGEST_AREA",
};

const optionalPositiveInt = z
  .string()
  .optional()
  .transform((val, ctx) => {
    if (val === undefined || val.trim() === "") return undefined;
    const ascii = normalizePersianDigits(val.trim()).replace(/,/g, "");
    if (!/^\d+$/.test(ascii)) {
      ctx.addIssue({ code: z.ZodIssueCode.custom, message: "Must be a non-negative integer" });
      return z.NEVER;
    }
    const parsed = Number.parseInt(ascii, 10);
    if (!Number.isSafeInteger(parsed) || parsed < 0) {
      ctx.addIssue({ code: z.ZodIssueCode.custom, message: "Invalid integer range" });
      return z.NEVER;
    }
    return parsed;
  });

const rawQuerySchema = z.object({
  page: optionalPositiveInt,
  limit: optionalPositiveInt,
  q: z.string().max(200).optional(),
  category: z.string().max(64).optional(),
  transactionType: z.string().max(64).optional(),
  minPrice: optionalPositiveInt,
  maxPrice: optionalPositiveInt,
  minArea: optionalPositiveInt,
  maxArea: optionalPositiveInt,
  bedrooms: optionalPositiveInt,
  neighborhood: z.string().max(100).optional(),
  sort: z.string().max(64).optional(),
});

export const propertyIdSchema = z
  .string()
  .trim()
  .min(1)
  .max(128)
  .regex(/^[a-zA-Z0-9_-]+$/, "Invalid property ID format");

export type ValidationResult<T> =
  | { success: true; data: T }
  | { success: false; message: string; issues: string[] };

export function validatePropertyQuery(
  searchParams: URLSearchParams,
  defaults: { defaultLimit?: number; featuredOnly?: boolean } = {}
): ValidationResult<PropertyQueryFilters> {
  const rawObj: Record<string, string | undefined> = {};
  for (const [k, v] of searchParams.entries()) {
    rawObj[k] = v;
  }

  const parsed = rawQuerySchema.safeParse(rawObj);
  if (!parsed.success) {
    return {
      success: false,
      message: "Invalid query parameters",
      issues: parsed.error.issues.map((i) => `${i.path.join(".")}: ${i.message}`),
    };
  }

  const data = parsed.data;
  const page = data.page !== undefined ? Math.max(1, data.page) : 1;
  const limit = data.limit !== undefined ? Math.min(50, Math.max(1, data.limit)) : (defaults.defaultLimit ?? 20);

  let category: PropertyCategory | undefined;
  if (data.category && data.category.trim() !== "" && data.category !== "ALL" && data.category !== "همه") {
    const key = CATEGORY_MAP[data.category.trim()] ?? CATEGORY_MAP[normalizePersianText(data.category)];
    if (!key) {
      return {
        success: false,
        message: "Invalid category parameter",
        issues: [`category: Unsupported value '${data.category}'`],
      };
    }
    category = key;
  }

  let transactionType: TransactionType | undefined;
  if (
    data.transactionType &&
    data.transactionType.trim() !== "" &&
    data.transactionType !== "ALL" &&
    data.transactionType !== "همه"
  ) {
    const key =
      TRANSACTION_MAP[data.transactionType.trim()] ??
      TRANSACTION_MAP[normalizePersianText(data.transactionType)];
    if (!key) {
      return {
        success: false,
        message: "Invalid transactionType parameter",
        issues: [`transactionType: Unsupported value '${data.transactionType}'`],
      };
    }
    transactionType = key;
  }

  let sort: PropertySort = "NEWEST";
  if (data.sort && data.sort.trim() !== "") {
    const key = SORT_MAP[data.sort.trim()] ?? SORT_MAP[normalizePersianText(data.sort)];
    if (!key) {
      return {
        success: false,
        message: "Invalid sort parameter",
        issues: [`sort: Unsupported value '${data.sort}'`],
      };
    }
    sort = key;
  }

  if (data.minPrice !== undefined && data.maxPrice !== undefined && data.minPrice > data.maxPrice) {
    return {
      success: false,
      message: "Invalid price range",
      issues: ["minPrice cannot be greater than maxPrice"],
    };
  }

  if (data.minArea !== undefined && data.maxArea !== undefined && data.minArea > data.maxArea) {
    return {
      success: false,
      message: "Invalid area range",
      issues: ["minArea cannot be greater than maxArea"],
    };
  }

  return {
    success: true,
    data: {
      page,
      limit,
      query: data.q?.trim() || undefined,
      category,
      transactionType,
      minPrice: data.minPrice,
      maxPrice: data.maxPrice,
      minArea: data.minArea,
      maxArea: data.maxArea,
      minBedrooms: data.bedrooms,
      neighborhood: data.neighborhood?.trim() || undefined,
      sort,
      featuredOnly: defaults.featuredOnly,
    },
  };
}
