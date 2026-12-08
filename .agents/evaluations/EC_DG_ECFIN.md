# EC_DG_ECFIN — European Commission, Directorate-General for Economic and Financial Affairs (AMECO)

## Re-evaluation 2026-12-08

> Mode: standard. Reason: periodic audit of the `DIALECTS_ESTAT` driver (`EstatDialectDriver`).
> Code baseline: 65cac6bf0. Probes run live on 2026-12-08. Shared driver findings are in `ESTAT.md`.

### Summary

ECFIN is healthy, and its row passes with both the dialect and the plain `RI_SDMX21` driver. The flow count grew from ≥ 223 to 303. Time range and `lastNObservations` are honoured but not declared. The source has no upptime monitor, although sdmx-upptime monitors the other DGs.

### Claims

| # | Claim | Origin (file:line) | Without | With | Verdict |
|---|-------|--------------------|---------|------|---------|
| 1 | Endpoint is `https://webgate.ec.europa.eu/ecfin/redisstat/api/dissemination/sdmx/2.1` | `EstatDialectDriver.java:129` | — | 200, 303 flows, en only | ✅ unchanged |
| 2 | Trailing wildcards not expanded (`@SdmxFix(id=5)`) | `EstatDialectDriver.java:204-212` | `EC_DG_ECFIN_RI` on the row (fully specified key) → OK | OK | ❓ not exercised by the row (fully specified key) |
| 3 | `detail` supported | `EstatDialectDriver.java:201` | — | `serieskeysonly` → 0 obs | ✅ unchanged |
| 4 | `DATA_QUERY_TIME_RANGE` not declared | `EstatDialectDriver.java:201` | client-side filtering | `startPeriod=2015&endPeriod=2019-12-31` → 5 obs | 🆕 Under-declared |
| 5 | `DATA_QUERY_OBS_COUNT` not declared | `EstatDialectDriver.java:201` | client-side filtering | `lastNObservations=1` → 1 obs | 🆕 Under-declared |
| 6 | `ECFIN,AMECO_CHAPTER07-06,1.0 / A.BEL.1.0.0.0.ALCD0`: 7 dims, ≥ 68 obs | `EstatDialectDriverTest.csv:11` | — | 7 dims, 1 series, 69 obs | ✅ unchanged |

### Drift

| Item | Before (source) | Now | Status |
|------|-----------------|-----|--------|
| Flow count | ≥ 223 (`EstatDialectDriverTest.csv:11`) | 303 | changed |
| Languages | — | en only | unchanged |
| Large query | — | `AMECO_CHAPTER07-06/all` → 0.87 MB, plain XML | unchanged |
| Monitor | upptime `EC_DG_ECFIN` (`EstatDialectDriver.java:131-132`) | Not configured in `nbbrd/sdmx-upptime` (no history file); `check health` shows an empty monitor status | broken |
| Duplicates | — | `CONNECTORS_EUROSTAT` declares EC_DG_ECFIN | unchanged |

### Through sdmx-dl

| Source variant | Web-query rows passing | Notes |
|----------------|------------------------|-------|
| `EC_DG_ECFIN` (current) | 1/1 | |
| `EC_DG_ECFIN_RI` (`RI_SDMX21`, `detailSupported=true`) | 1/1 | |

### New findings

None specific to ECFIN.

### Recommended actions

- [x] Raise `minFlowCount` 223 → 300 (`EstatDialectDriverTest.csv:11`).
      Done (uncommitted).
- [ ] Add the `EC_DG_ECFIN` monitor to `nbbrd/sdmx-upptime`, or drop `monitorOf` from the declaration.

### Open questions

- [ ] None.
