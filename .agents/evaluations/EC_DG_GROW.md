# EC_DG_GROW — European Commission, Directorate-General for Internal Market, Industry, Entrepreneurship and SMEs

## Re-evaluation 2026-12-08

> Mode: standard. Reason: periodic audit of the `DIALECTS_ESTAT` driver (`EstatDialectDriver`).
> Code baseline: 65cac6bf0. Probes run live on 2026-12-08. Shared driver findings are in `ESTAT.md`.

### Summary

GROW is healthy, and its row passes. The flow count is unchanged at 18. `lastNObservations` is honoured. The time range is honoured within the data span, but any range outside it returns **400**. This is the clearest evidence that `TIME_RANGE` cannot be declared without mapping that error to an empty result.

### Claims

| # | Claim | Origin (file:line) | Without | With | Verdict |
|---|-------|--------------------|---------|------|---------|
| 1 | Endpoint is `https://webgate.ec.europa.eu/grow/redisstat/api/dissemination/sdmx/2.1` | `EstatDialectDriver.java:155` | — | 200, 18 flows, de/en/fr | ✅ unchanged |
| 2 | `detail` supported | `EstatDialectDriver.java:201` | — | `serieskeysonly` → 0 obs | ✅ unchanged |
| 3 | `DATA_QUERY_TIME_RANGE` not declared | `EstatDialectDriver.java:201` | client-side filtering | `2005..2008` → 4 obs; `2008..2019` → 3 obs; `2015..2019` and `startPeriod=2015` → **400** (data ends in 2010) | 🆕 Under-declared, with a caveat |
| 4 | `DATA_QUERY_OBS_COUNT` not declared | `EstatDialectDriver.java:201` | client-side filtering | `lastNObservations=1` → 1 obs (2010) | 🆕 Under-declared |
| 5 | `POST_CUBE_HIST_X / A.EUR.PRI901.BE`: 4 dims, ≥ 7 obs | `EstatDialectDriverTest.csv:9` | — | 4 dims, 1 series, 7 obs | ✅ unchanged |

### Drift

| Item | Before (source) | Now | Status |
|------|-----------------|-----|--------|
| Flow count | 18 (`EstatDialectDriverTest.csv:9`) | 18 | unchanged |
| Monitor | upptime `EC_DG_GROW` | UP; 99.99 % over the year | unchanged |
| Duplicates | — | `CONNECTORS_EUROSTAT` declares EC_DG_GROW | unchanged |

### Through sdmx-dl

| Source variant | Web-query rows passing | Notes |
|----------------|------------------------|-------|
| `EC_DG_GROW` (current) | 1/1 | |

### New findings

#### Out-of-range time filter → 400

`…/data/GROW,POST_CUBE_HIST_X,1.0/A.EUR.PRI901.BE/all?startPeriod=2015&endPeriod=2019` → `400 application/xml` `<S:Fault><faultcode>150</faultcode><faultstring>INVALID_QUERY_DIMENSION_VALUE: … TIME_PERIOD: >=2015-01-01 and <=2019-12-31.</faultstring>`.
A partial overlap (`2008..2019`) works. The same behaviour is in `ESTAT.md`.

### Recommended actions

- [ ] None specific. Shared driver actions are in `ESTAT.md`.

### Open questions

- [ ] None.
