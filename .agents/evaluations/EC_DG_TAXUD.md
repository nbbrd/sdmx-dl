# EC_DG_TAXUD — European Commission, Directorate-General for Taxation and Customs Union

## Re-evaluation 2026-12-08

> Mode: standard. Reason: periodic audit of the `DIALECTS_ESTAT` driver (`EstatDialectDriver`).
> Code baseline: 65cac6bf0. Probes run live on 2026-12-08. Shared driver findings are in `ESTAT.md`.

### Summary

TAXUD is healthy, and its row passes with 30 obs (≥ 29). The flow count grew from ≥ 6 to 8. Time range and `lastNObservations` are honoured but not declared. The source has no upptime monitor, although the declaration references one.

### Claims

| # | Claim | Origin (file:line) | Without | With | Verdict |
|---|-------|--------------------|---------|------|---------|
| 1 | Endpoint is `https://webgate.ec.europa.eu/taxation_customs/redisstat/api/dissemination/sdmx/2.1` | `EstatDialectDriver.java:166` | — | 200, 8 flows, en only | ✅ unchanged |
| 2 | `detail` supported | `EstatDialectDriver.java:201` | — | `serieskeysonly` → 0 obs | ✅ unchanged |
| 3 | `DATA_QUERY_TIME_RANGE` not declared | `EstatDialectDriver.java:201` | client-side filtering | `2015..2019` → 5 obs | 🆕 Under-declared (see the 400 caveat in `ESTAT.md`) |
| 4 | `DATA_QUERY_OBS_COUNT` not declared | `EstatDialectDriver.java:201` | client-side filtering | `lastNObservations=1` → 1 obs | 🆕 Under-declared |
| 5 | `TAXUD,TAX_ITR,1.0 / A.C.PC_TOT.BE`: 4 dims, ≥ 29 obs | `EstatDialectDriverTest.csv:10` | — | 4 dims, 1 series, 30 obs | ✅ unchanged |

### Drift

| Item | Before (source) | Now | Status |
|------|-----------------|-----|--------|
| Flow count | ≥ 6 (`EstatDialectDriverTest.csv:10`) | 8 | changed |
| Monitor | upptime `EC_DG_TAXUD` (`EstatDialectDriver.java:168-169`) | Not configured in `nbbrd/sdmx-upptime`; `check health` shows an empty monitor status | broken |
| Duplicates | — | none (`CONNECTORS_EUROSTAT` does not declare TAXUD) | unchanged |

### Through sdmx-dl

| Source variant | Web-query rows passing | Notes |
|----------------|------------------------|-------|
| `EC_DG_TAXUD` (current) | 1/1 | |

### New findings

None specific to TAXUD.

### Recommended actions

- [x] Raise `minFlowCount` 6 → 8 (`EstatDialectDriverTest.csv:10`).
      Done (uncommitted).
- [ ] Add the `EC_DG_TAXUD` monitor to `nbbrd/sdmx-upptime`, or drop `monitorOf` from the declaration.

### Open questions

- [ ] None.
