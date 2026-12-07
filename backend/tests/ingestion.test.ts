import { describe, it, beforeEach } from "node:test";
import assert from "node:assert/strict";
import worker from "../src/index.js";
import { classifyPropertyCategory, classifyTransactionType } from "../src/ingestion/classifiers/propertyClassifier.js";
import {
  buildNormalizedImages,
  parseAreaSqm,
  parseBedrooms,
  parseConstructionYear,
  parseCurrencyToToman,
  parseFloorInfo,
} from "../src/ingestion/normalizers/persianListingNormalizer.js";
import { IngestionPipeline } from "../src/ingestion/pipeline/ingestionPipeline.js";
import { IngestionRepository } from "../src/ingestion/pipeline/ingestionRepository.js";
import { PartnerFeedProvider } from "../src/ingestion/providers/partnerFeedProvider.js";
import { SyntheticFixtureProvider } from "../src/ingestion/providers/syntheticFixtureProvider.js";
import { buildConfiguredProviders } from "../src/ingestion/scheduling/scheduler.js";
import { ListingProvider, RawListingRecord } from "../src/ingestion/types/ingestion.js";
import { resetRateLimiterForTests } from "../src/middleware/security.js";
import { Env } from "../src/types/env.js";
import { applyMigrations, createSqliteD1Mock } from "./d1-mock.js";

describe("Phase 5 Property Data Pipeline", () => {
  let env: Env;
  let sqlite: ReturnType<typeof createSqliteD1Mock>["raw"];
  let repo: IngestionRepository;
  let pipeline: IngestionPipeline;

  beforeEach(() => {
    resetRateLimiterForTests();
    const mock = createSqliteD1Mock();
    sqlite = mock.raw;
    applyMigrations(sqlite);
    repo = new IngestionRepository(mock.db);
    pipeline = new IngestionPipeline(repo);
    env = {
      DB: mock.db,
      ENVIRONMENT: "test",
      ADMIN_API_KEY: "test-secret-admin-key",
    };
  });

  it("normalizes Persian/Arabic numerals, Rial vs Toman, and negotiable prices", () => {
    assert.equal(parseCurrencyToToman("۸,۵۰۰,۰۰۰,۰۰۰ تومان"), 8_500_000_000);
    assert.equal(parseCurrencyToToman("۸۵,۰۰۰,۰۰۰,۰۰۰ ریال"), 8_500_000_000);
    assert.equal(parseCurrencyToToman("۱۲.۵ میلیارد تومان"), 12_500_000_000);
    assert.equal(parseCurrencyToToman("توافقی"), null);
    assert.equal(parseCurrencyToToman(null), null);
    assert.equal(parseAreaSqm("۱۲۰ متر"), 120);
    assert.equal(parseBedrooms("دو خواب"), 2);
    assert.equal(parseConstructionYear("۱۴۰۲"), 1402);
    assert.deepEqual(parseFloorInfo("طبقه ۳ از ۵"), { floor: 3, totalFloors: 5 });
  });

  it("classifies Persian property categories and transaction subtypes", () => {
    assert.equal(classifyPropertyCategory("آپارتمان", "واحد نوساز"), "APARTMENT");
    assert.equal(classifyPropertyCategory("خانه و ویلا", ""), "HOUSE_VILLA");
    assert.equal(classifyPropertyCategory("زمین", ""), "LAND");
    assert.equal(classifyPropertyCategory("مغازه", ""), "SHOP_COMMERCIAL");
    assert.equal(classifyPropertyCategory("دفتر کار", ""), "OFFICE");

    assert.deepEqual(classifyTransactionType("رهن کامل", ""), {
      transactionType: "RENT",
      transactionSubtype: "FULL_MORTGAGE",
    });
    assert.deepEqual(classifyTransactionType("رهن و اجاره", ""), {
      transactionType: "RENT",
      transactionSubtype: "MORTGAGE_RENT",
    });
    assert.deepEqual(classifyTransactionType("پیش‌فروش", ""), {
      transactionType: "PRE_SALE",
      transactionSubtype: "PRE_SALE",
    });
  });

  it("filters Rasht listings, rejects non-Rasht cities, and flags uncertain locations", async () => {
    const fixtures: RawListingRecord[] = [
      {
        externalId: "syn-1",
        title: "آپارتمان دو خوابه در گلسار",
        categoryText: "آپارتمان",
        transactionText: "فروش",
        priceText: "۸,۵۰۰,۰۰۰,۰۰۰ تومان",
        areaText: "۱۲۰ متر",
        bedroomsText: "۲ خواب",
        cityText: "رشت",
        neighborhoodText: "گلسار، بلوار سمیه",
        latitude: 37.295,
        longitude: 49.575,
        locationPrecision: "verified",
      },
      {
        externalId: "syn-non-rasht",
        title: "آپارتمان در تهران",
        categoryText: "آپارتمان",
        transactionText: "فروش",
        priceText: "۱۰ میلیارد تومان",
        areaText: "۱۰۰ متر",
        cityText: "تهران",
        neighborhoodText: "ونک",
      },
      {
        externalId: "syn-uncertain",
        title: "ویلا با دسترسی جاده رشت",
        description: "مناسب سرمایه گذاری با دسترسی جاده رشت",
        categoryText: "خانه و ویلا",
        transactionText: "فروش",
        areaText: "۲۰۰ متر",
      },
      {
        externalId: "syn-invalid",
        title: "بدون متراژ",
        areaText: "۰",
      },
    ];

    const provider = new SyntheticFixtureProvider(true, fixtures);
    const summary = await pipeline.runProvider(provider, {
      providerId: "synthetic_fixture",
      enabled: true,
      maxRetries: 0,
      expirationAfterMissedRuns: 4,
    });

    assert.equal(summary.recordsFetched, 4);
    assert.equal(summary.recordsValid, 2);
    assert.equal(summary.recordsRejected, 2);
    assert.equal(summary.recordsInserted, 2);

    const row1 = sqlite.prepare("SELECT neighborhood_id, lifecycle_status, is_sample_data FROM properties WHERE external_id = 'syn-1'").get() as {
      neighborhood_id: string;
      lifecycle_status: string;
      is_sample_data: number;
    };
    assert.equal(row1.neighborhood_id, "golsar");
    assert.equal(row1.lifecycle_status, "active");
    assert.equal(row1.is_sample_data, 1);

    const rowUncertain = sqlite.prepare("SELECT lifecycle_status FROM properties WHERE external_id = 'syn-uncertain'").get() as {
      lifecycle_status: string;
    };
    assert.equal(rowUncertain.lifecycle_status, "pending_review");
  });

  it("handles idempotent ingestion, updates, coordinate preservation, and lifecycle transitions", async () => {
    const initial: RawListingRecord[] = [
      {
        externalId: "syn-10",
        title: "آپارتمان در منظریه",
        categoryText: "آپارتمان",
        transactionText: "فروش",
        priceText: "۶,۲۰۰,۰۰۰,۰۰۰ تومان",
        areaText: "۹۵ متر",
        bedroomsText: "۲",
        cityText: "رشت",
        neighborhoodText: "منظریه",
        latitude: 37.2665,
        longitude: 49.5892,
        locationPrecision: "verified",
      },
    ];

    const provider1 = new SyntheticFixtureProvider(true, initial);
    const run1 = await pipeline.runProvider(provider1, {
      providerId: "synthetic_fixture",
      enabled: true,
      maxRetries: 0,
      expirationAfterMissedRuns: 3,
    });
    assert.equal(run1.recordsInserted, 1);

    // Re-run identical -> unchanged
    const run2 = await pipeline.runProvider(provider1, {
      providerId: "synthetic_fixture",
      enabled: true,
      maxRetries: 0,
      expirationAfterMissedRuns: 3,
    });
    assert.equal(run2.recordsInserted, 0);
    assert.equal(run2.recordsUpdated, 0);

    // Update price with approximate location -> must preserve verified coordinates!
    const updatedProvider = new SyntheticFixtureProvider(true, [
      {
        ...initial[0],
        priceText: "۶,۰۰۰,۰۰۰,۰۰۰ تومان",
        latitude: 37.27,
        longitude: 49.59,
        locationPrecision: "approximate",
      },
    ]);
    const run3 = await pipeline.runProvider(updatedProvider, {
      providerId: "synthetic_fixture",
      enabled: true,
      maxRetries: 0,
      expirationAfterMissedRuns: 3,
    });
    assert.equal(run3.recordsUpdated, 1);

    const preserved = sqlite
      .prepare("SELECT price, latitude, longitude, location_precision, lifecycle_status FROM properties WHERE external_id = 'syn-10'")
      .get() as {
      price: number;
      latitude: number;
      longitude: number;
      location_precision: string;
      lifecycle_status: string;
    };
    assert.equal(preserved.price, 6_000_000_000);
    assert.equal(preserved.location_precision, "verified");
    assert.equal(preserved.latitude, 37.2665);
    assert.equal(preserved.lifecycle_status, "updated");

    // Empty fetch 1x -> stays active (never unavailable after 1 missed run)
    const emptyProvider = new SyntheticFixtureProvider(true, []);
    await pipeline.runProvider(emptyProvider, {
      providerId: "synthetic_fixture",
      enabled: true,
      maxRetries: 0,
      expirationAfterMissedRuns: 3,
    });
    const afterMiss1 = sqlite
      .prepare("SELECT lifecycle_status, consecutive_missed_runs FROM properties WHERE external_id = 'syn-10'")
      .get() as { lifecycle_status: string; consecutive_missed_runs: number };
    assert.equal(afterMiss1.consecutive_missed_runs, 1);
    assert.notEqual(afterMiss1.lifecycle_status, "unavailable");

    // Empty fetch 2x -> transitions to unavailable
    await pipeline.runProvider(emptyProvider, {
      providerId: "synthetic_fixture",
      enabled: true,
      maxRetries: 0,
      expirationAfterMissedRuns: 3,
    });
    const afterMiss2 = sqlite
      .prepare("SELECT lifecycle_status FROM properties WHERE external_id = 'syn-10'")
      .get() as { lifecycle_status: string };
    assert.equal(afterMiss2.lifecycle_status, "unavailable");
  });

  it("detects cross-source duplicate candidates without merging", async () => {
    const p1 = new SyntheticFixtureProvider(true, [
      {
        externalId: "dup-1",
        title: "آپارتمان مدرن در گلسار رشت",
        categoryText: "آپارتمان",
        transactionText: "فروش",
        priceText: "۸,۵۰۰,۰۰۰,۰۰۰ تومان",
        areaText: "۱۲۰ متر",
        bedroomsText: "۲",
        cityText: "رشت",
        neighborhoodText: "گلسار",
      },
    ]);
    await pipeline.runProvider(p1, {
      providerId: "synthetic_fixture",
      enabled: true,
      maxRetries: 0,
      expirationAfterMissedRuns: 4,
    });

    const p2 = new PartnerFeedProvider("partner_feed", true, "https://partner.test", "tok");
    p2.fetchListings = async () => [
      {
        externalId: "partner-99",
        title: "آپارتمان مدرن در گلسار رشت",
        categoryText: "آپارتمان",
        transactionText: "فروش",
        priceText: "۸,۵۵۰,۰۰۰,۰۰۰ تومان",
        areaText: "۱۲۰ متر",
        bedroomsText: "۲",
        cityText: "رشت",
        neighborhoodText: "گلسار",
      },
    ];
    const run2 = await pipeline.runProvider(p2, {
      providerId: "partner_feed",
      enabled: true,
      maxRetries: 0,
      expirationAfterMissedRuns: 4,
    });

    assert.equal(run2.suspectedDuplicates, 1);
    const candidates = await repo.listDuplicateCandidates();
    assert.equal(candidates.length, 1);
  });

  it("blocks unpermitted images and handles provider retries + admin auth", async () => {
    const imgs = buildNormalizedImages(
      [
        { url: "https://ok.test/1.jpg", permissionStatus: "permitted" },
        { url: "https://blocked.test/2.jpg", permissionStatus: "restricted" },
      ],
      "synthetic_fixture",
      "2026-12-07T00:00:00Z"
    );
    assert.equal(imgs[0].displayUrl, "https://ok.test/1.jpg");
    assert.equal(imgs[0].processingStatus, "ready");
    assert.equal(imgs[1].displayUrl, null);
    assert.equal(imgs[1].processingStatus, "blocked");

    let attempts = 0;
    const flakyProvider: ListingProvider = {
      identifySource: () => "flaky",
      isEnabled: () => true,
      fetchListings: async () => {
        attempts++;
        throw new Error("Upstream timeout");
      },
      fetchListingDetails: async () => null,
      normalizeListing: () => null,
      reportProviderStatus: async () => ({ providerId: "flaky", enabled: true, healthy: false }),
    };

    const failRun = await pipeline.runProvider(flakyProvider, {
      providerId: "flaky",
      enabled: true,
      maxRetries: 2,
      expirationAfterMissedRuns: 4,
    });
    assert.equal(attempts, 3);
    assert.equal(failRun.status, "failed");

    // Scheduling config keeps synthetic disabled in production
    const prodProviders = buildConfiguredProviders({ ...env, ENVIRONMENT: "production", ENABLE_SYNTHETIC_PROVIDER: "true" });
    assert.equal(prodProviders.every((p) => !p.config.enabled), true);

    // Admin routes require valid ADMIN_API_KEY
    const unauth = await worker.fetch(new Request("https://api.test/api/v1/admin/ingestion/health"), env);
    assert.equal(unauth.status, 401);

    const auth = await worker.fetch(
      new Request("https://api.test/api/v1/admin/ingestion/health", {
        headers: { Authorization: "Bearer test-secret-admin-key" },
      }),
      env
    );
    assert.equal(auth.status, 200);
  });
});
