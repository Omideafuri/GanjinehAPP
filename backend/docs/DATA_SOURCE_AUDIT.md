# Ganjineh — Property Data Source Feasibility Audit

> **Phase:** 5 (Stage A)  
> **Geographic Scope:** Rasht, Gilan, Iran  
> **Policy:** Do not bypass authentication, CAPTCHAs, access controls, anti-bot protections, or rate limits. Do not assume publicly visible listings are licensed for automated collection and redistribution.

---

## 1. Audited Sources & Integration Decisions

| Source | Access Method | Permission & Terms Status | Available Fields | Update Mechanism | Known Restrictions | Technical Feasibility | Recommended Decision |
|---|---|---|---|---|---|---|---|
| **Divar Web (`divar.ir` HTML / `__PRELOADED_STATE__`)** (inspected in `D:\Antigravity\divar-watcher`) | HTTP GET + HTML/JSON state extraction | **UNVERIFIED** — Publicly viewable web pages do not grant a redistribution/republication license or hotlinking rights under Divar ToS. | `id`, `title`, `price`, `location`, `url`, `publishedAt` (minimal in `divar-watcher`; full details require detail-page fetches). | Periodic polling (`*/10 * * * *`). | Anti-bot / rate limits, ToS restrictions on scraping & image reuse, no official redistribution grant. | High technically, **Not Permitted** legally/by ToS without authorization. | **DO NOT ACTIVATE.** Keep disabled; do not scrape `divar.ir` in Ganjineh. |
| **Divar Open Platform (Kenar API)** | Official REST API + OAuth/API Key | **REQUIRES APPROVAL** — Permitted only with an approved Divar Kenar developer agreement and scoped API credentials. | Structured real-estate attributes, verified categories, permitted media references (per agreement). | Webhook / incremental API polling. | Requires business verification, quota limits, attribution rules. | High once approved. | **PREPARE PROVIDER STUB (DISABLED).** Activate only after official Kenar credentials are supplied. |
| **Sheypoor / Kilid / Delta** | Web pages (no verified public open-data API) | **UNVERIFIED** — No documented public redistribution API or open license verified. | Title, price, area, neighborhood, photos. | Polling (unverified). | Platform anti-bot protections and ToS restrictions. | Medium technically, **Unverified** permissions. | **DO NOT ACTIVATE.** |
| **OpenStreetMap / Nominatim** | Open Data (ODbL) | **PERMITTED (with ODbL attribution)** — Suitable for Rasht neighborhood boundaries/centroids only. | Neighborhood names, centroids, bounding boxes. | Static/occasional sync. | Strict Nominatim usage policy (1 req/sec, no bulk scraping); contains no property listings. | High for reference geography. | **USE FOR REFERENCE GEOGRAPHY ONLY.** |
| **Partner / Real-Estate Agency Structured Feed (JSON)** | Authenticated Push / Pull JSON Feed | **PERMITTED UPON PARTNER AGREEMENT** — Explicit partner consent and attribution. | Full normalized property schema + permitted photos. | Scheduled pull or signed webhook. | Requires partner onboarding. | High. | **SUPPORT VIA PROVIDER INTERFACE (DISABLED UNTIL PARTNER ONBOARDED).** |
| **Synthetic Local Fixture Provider (`synthetic_fixture`)** | Local in-repo JSON fixtures | **PERMITTED (Internal Dev/Test Only)** | Full schema, clearly tagged `is_sample_data = 1`. | Manual / test runner. | **Must never be presented as real Rasht listings.** | 100% available offline. | **ACTIVATE IN LOCAL/TEST ONLY** to verify pipeline end-to-end. |

---

## 2. Image & Location Reuse Policy
- **Images:** Never download, cache, or hotlink third-party listing photos without explicit source permission. Store `permission_status` (`permitted`, `reference_only`, `restricted`, `unavailable`) and `processing_status` per image; when reuse is not permitted, return an empty/unavailable image state to Android.
- **Locations:** Never fabricate coordinates. Distinguish `verified`, `approximate`, and `unavailable` in `location_precision`, and never overwrite a `verified` coordinate with an `approximate` or `unavailable` value.

---

## 3. Conclusion
No external real-estate listing source currently has verified redistribution permission. Therefore, Phase 5 implements the **complete provider-based ingestion architecture, Persian normalization, Rasht filtering, layered deduplication, lifecycle tracking, D1 persistence, cron scheduling, and protected admin operations**, verified using **clearly labeled synthetic fixtures** (`is_sample_data = 1`, `source = 'synthetic_fixture'`). Real listing ingestion remains blocked pending an approved data source (e.g., Divar Kenar API or licensed local Rasht agency partner feed).
