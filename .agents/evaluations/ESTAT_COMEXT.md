# ESTAT_COMEXT — Eurostat International trade in goods statistics (Comext)

## Re-evaluation 2026-12-08

> Mode: standard. Reason: periodic audit of the `DIALECTS_ESTAT` driver (`EstatDialectDriver`).
> Code baseline: 65cac6bf0. Probes run live on 2026-12-08. Shared driver findings are in `ESTAT.md`.

### Summary

COMEXT is healthy and its web-query row passes. Fix 5 (no trailing-wildcard expansion) is still needed: the plain `RI_SDMX21` driver expands the 5th dimension into `1+2+3`, and the server rejects that with 400. `lastNObservations` and the time range are honoured but not declared. The flow count grew from 9 to 11.

### Claims

| # | Claim | Origin (file:line) | Without | With | Verdict |
|---|-------|--------------------|---------|------|---------|
| 1 | Endpoint is `https://ec.europa.eu/eurostat/api/comext/dissemination/sdmx/2.1` | `EstatDialectDriver.java:107` | — | 200, 11 flows, de/en/fr | ✅ unchanged |
| 2 | Trailing wildcards not expanded (`@SdmxFix(id=5)`) | `EstatDialectDriver.java:204-212` | `ESTAT_COMEXT_RI` sends `.AT.WORLD.TOTAL.1%2B2%2B3.` → **400** `INVALID_QUERY_DIMENSION_VALUE: … FLOW=3` | `.AT.WORLD.TOTAL..` → 200, 8 series, 1 644 obs | ✅ Still needed |
| 3 | `detail` supported | `EstatDialectDriver.java:201` | — | `serieskeysonly` → 8 series, 0 obs | ✅ unchanged |
| 4 | `DATA_QUERY_TIME_RANGE` not declared | `EstatDialectDriver.java:201` | client-side filtering | `startPeriod=2015&endPeriod=2019` → 260 obs, 2015..2019-12 | 🆕 Under-declared (see the 400 caveat in `ESTAT.md`) |
| 5 | `DATA_QUERY_OBS_COUNT` not declared | `EstatDialectDriver.java:201` | client-side filtering | `lastNObservations=1` → 8 obs (but slow: 26 s) | 🆕 Under-declared |
| 6 | `DS-045409 / .AT.WORLD.TOTAL..`: 6 dims, ≥ 8 series, ≥ 1 500 obs | `EstatDialectDriverTest.csv:6` | — | 6 dims, 8 series, 1 644 obs | ✅ unchanged |

### Drift

| Item | Before (source) | Now | Status |
|------|-----------------|-----|--------|
| Flow count | ≥ 9 (`EstatDialectDriverTest.csv:6`) | 11 | changed |
| Error format | footer codes | 400 SOAP `Fault` (`faultcode` 150) | changed |
| Monitor | upptime `ESTAT_COMEXT` | UP; uptime 93.22 % overall, 99.98 % over the year | unchanged |
| Monitor website | `…/history/estat_comext` (`EstatDialectDriver.java:110`) | upptime history file is `estat-comext.yml`; the page returns 404 for both spellings (SPA route) | not assessed |
| Duplicates | — | `CONNECTORS_EUROSTAT` declares ESTAT_COMEXT | unchanged |

### Through sdmx-dl

| Source variant | Web-query rows passing | Notes |
|----------------|------------------------|-------|
| `ESTAT_COMEXT` (current) | 1/1 | data 60 s, keys 35 s |
| `ESTAT_COMEXT_RI` (`RI_SDMX21`, `detailSupported=true`) | 0/1 | `ThrowingStatusException: 400` (trailing-wildcard expansion) |

### New findings

None specific to COMEXT. See `ESTAT.md` for the shared driver findings (out-of-range time → 400, gzip bodies).

### Recommended actions

- [x] Raise `minFlowCount` 9 → 11 (`EstatDialectDriverTest.csv:6`).
      Done (uncommitted).
- [x] The feature declarations in `ESTAT.md` also apply here, since the driver is shared.
      Done (uncommitted) for `OBS_COUNT`; `TIME_RANGE` kept client-side.

### Open questions

- [ ] None.
