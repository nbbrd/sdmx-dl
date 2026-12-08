# EC_DG_EMPL — European Commission, Directorate-General for Employment, Social Affairs and Inclusion

## Re-evaluation 2026-12-08

> Mode: standard. Reason: periodic audit of the `DIALECTS_ESTAT` driver (`EstatDialectDriver`).
> Code baseline: 65cac6bf0. Probes run live on 2026-12-08. Shared driver findings are in `ESTAT.md`.

### Summary

EMPL is healthy, and its row passes with 27 obs (≥ 23). The flow count is unchanged at 74. Time range and `lastNObservations` are honoured but not declared. An out-of-range time filter returns 400, as on ESTAT.

### Claims

| # | Claim | Origin (file:line) | Without | With | Verdict |
|---|-------|--------------------|---------|------|---------|
| 1 | Endpoint is `https://webgate.ec.europa.eu/empl/redisstat/api/dissemination/sdmx/2.1` | `EstatDialectDriver.java:142` | — | 200, 74 flows, de/en/fr | ✅ unchanged |
| 2 | `detail` supported | `EstatDialectDriver.java:201` | — | `serieskeysonly` → 0 obs | ✅ unchanged |
| 3 | `DATA_QUERY_TIME_RANGE` not declared | `EstatDialectDriver.java:201` | client-side filtering | `2015..2019` → 5 obs; `1900..1910` → 400 `INVALID_QUERY_DIMENSION_VALUE` | 🆕 Under-declared, with a caveat |
| 4 | `DATA_QUERY_OBS_COUNT` not declared | `EstatDialectDriver.java:201` | client-side filtering | `lastNObservations=1` → 1 obs | 🆕 Under-declared |
| 5 | `LMP_IND_EXP / A.AT.PC_GDP.1.XTOT`: 5 dims, ≥ 23 obs | `EstatDialectDriverTest.csv:8` | — | 5 dims, 1 series, 27 obs | ✅ unchanged |

### Drift

| Item | Before (source) | Now | Status |
|------|-----------------|-----|--------|
| Flow count | 74 (`EstatDialectDriverTest.csv:8`) | 74 | unchanged |
| Large query | — | `LMP_IND_EXP/all` → 1.6 MB, plain XML | unchanged |
| Monitor | upptime `EC_DG_EMPL` | UP; 100 % over the month, 68.68 % over the year | unchanged (recovered) |
| Duplicates | — | `CONNECTORS_EUROSTAT` declares EC_DG_EMPL | unchanged |

### Through sdmx-dl

| Source variant | Web-query rows passing | Notes |
|----------------|------------------------|-------|
| `EC_DG_EMPL` (current) | 1/1 | |

### New findings

None specific to EMPL.

### Recommended actions

- [ ] None specific. Shared driver actions are in `ESTAT.md`.

### Open questions

- [ ] None.
