# ABS — Australian Bureau of Statistics

## Re-evaluation 2026-12-07

> Mode: standard — Reason: periodic audit of all `RI_SDMX21` sources (`Sdmx21RiDriver`)
> Code baseline: 558e7b470 — Probes run live on 2026-12-07

### Summary

Healthy. Every declared feature (`detail`, `all`, time range, `lastNObservations`) is honoured by the
server and the web-query row passes. Only drift: the catalog grew from ≥ 492 to 1228 flows.

### Claims

| # | Claim | Origin (file:line) | Without | With | Verdict |
|---|-------|--------------------|---------|------|---------|
| 1 | Endpoint is `https://data.api.abs.gov.au/rest` | `Sdmx21RiDriver.java:64` | — | `dataflow/all/all/latest` → 200 SDMX 2.1 structure | ✅ unchanged |
| 2 | `detail` supported (`detailSupported=true`) | `Sdmx21RiDriver.java:65`, `:455-460` | full data | `detail=serieskeysonly` → no obs; `nodata`/`dataonly` honoured | ✅ Still needed |
| 3 | `all` keyword accepted | `Sdmx21RiDriver.java:457` | — | key `all` + `serieskeysonly` → 200 | ✅ |
| 4 | Time range supported | `Sdmx21RiDriver.java:459` | — | `startPeriod=2015&endPeriod=2019-12-31` → 5 obs (exact) | ✅ |
| 5 | `lastNObservations` supported | `Sdmx21RiDriver.java:460` | — | `lastNObservations=1` / `firstNObservations=1` → 1 obs | ✅ |
| 6 | Default media types (generic → structure-specific 2.1) | `Sdmx21RestParsers.DEFAULT` | — | parsed | ✅ |
| 7 | `ABS_REGIONAL_ASGS2016 / INCOME_23.AUS.0.A`: 4 dims, ≥ 1 series, ≥ 4 obs | `Sdmx21RiDriverTest.csv:2` | — | 4 dims, 1 series, 5 obs | ✅ unchanged |

### Drift

| Item                   | Before (source)                 | Now                                   | Status    |
|------------------------|---------------------------------|---------------------------------------|-----------|
| Flow count             | ≥ 492 (`Sdmx21RiDriverTest.csv:2`) | 1228 (raw `Dataflow` elements)      | changed   |
| Monitor                | upptime `abs`                   | UP, uptime 98.9 %                     | unchanged |
| `docs/assets/sources.csv` | —                            | matches declaration                   | unchanged |
| Random sample          | —                               | not assessed                          | —         |
| Open issues            | —                               | none mentioning ABS                   | unchanged |

### Through sdmx-dl

| Source variant  | Web-query rows passing | Notes |
|-----------------|------------------------|-------|
| `ABS` (current) | 1/1                    | `--last-n 1` → 1 obs; `--start 2015-01-01 --end 2019-12-31` → 5 obs; `check health` OK |

### New findings

None.

### Recommended actions

- [x] Update `Sdmx21RiDriverTest.csv:2` `minFlowCount` 492 → 1200.
      Done in `d5276f0c0`.

### Open questions

- [ ] Run a seeded random sample of flows (not done in this audit).
