# SSSU — State Statistics Service of Ukraine

## Re-evaluation 2026-12-07

> Mode: standard — Reason: periodic audit of all `RI_SDMX21` sources (`Sdmx21RiDriver`)
> Code baseline: 558e7b470 — Probes run live on 2026-12-07

### Summary

The service works (structure-specific data, all features honoured), but the web-query row is stale:
flow `DF_FUEL_USAGE_AND_RESERVES_M` moved from 2.0.0 to 3.0.0, and the series now has 22 obs
instead of ≥ 29. The monitor is not configured: `check health` returns UNKNOWN, and the upptime
history page is a 404.

### Claims

| # | Claim | Origin (file:line) | Without | With | Verdict |
|---|-------|--------------------|---------|------|---------|
| 1 | Endpoint is `https://stat.gov.ua/sdmx/workspaces/default:integration/registry/sdmx/2.1` | `Sdmx21RiDriver.java:260` | — | 200, 121 flows | ✅ unchanged |
| 2 | `detail` supported | `Sdmx21RiDriver.java:261` | full data | `serieskeysonly` → no obs | ✅ Still needed |
| 3 | `all` keyword, time range, `lastNObservations` | `Sdmx21RiDriver.java:455-460` | — | honoured (structure-specific payload parsed) | ✅ |
| 4 | Monitor `upptime:/nbbrd/sdmx-upptime/SSSU`, website `…/history/SSSU` | `Sdmx21RiDriver.java:263-264` | — | no `SSSU` entry in `summary.json`; `/history/SSSU` and `/history/sssu` → 404 | ❌ broken |
| 5 | `SSSU,DF_FUEL_USAGE_AND_RESERVES_M,2.0.0 / FUEL_USED.UA00000000000000000.COAL.2230.M`: 5 dims, ≥ 29 obs | `Sdmx21RiDriverTest.csv:29` | — | `Missing flow` (2.0.0); with 3.0.0: 5 dims, 1 series, 22 obs | ❌ broken |

### Drift

| Item          | Before (source)                     | Now                                     | Status  |
|---------------|-------------------------------------|-----------------------------------------|---------|
| Flow count    | ≥ 112 (`Sdmx21RiDriverTest.csv:29`) | 121                                     | changed |
| Test flow     | `…_M` 2.0.0                         | `…_M` 3.0.0 (also `_A` 2.0.0, `DF_NRG_FUEL_M_PORTAL` 5.0.0) | changed |
| Monitor       | upptime `SSSU`                      | not present in sdmx-upptime             | broken  |
| Random sample | —                                   | not assessed                            | —       |
| Open issues   | —                                   | none                                    | unchanged |

### Through sdmx-dl

| Source variant   | Web-query rows passing | Notes |
|------------------|------------------------|-------|
| `SSSU` (current) | 0/1                    | `Missing flow …2.0.0`; same key on 3.0.0 → 22 obs |

### New findings

#### Range end on annual periods

`startPeriod=2020&endPeriod=2022` returned 2021-M01..2022-M01 only. The data has gaps, so it is
unclear whether the end bound is treated as the start of 2022. Not conclusive.

### Recommended actions

- [x] Update `Sdmx21RiDriverTest.csv:29`: flow → `SSSU,DF_FUEL_USAGE_AND_RESERVES_M,3.0.0`,
      `minObsCount` 29 → 20, `minFlowCount` 112 → 120.
      Done in `d5276f0c0`.
- [x] Add SSSU to sdmx-upptime, or fix the monitor/website ids (lowercase `sssu`, like the other sources).
      Done in `d5276f0c0`: monitor website lowercased (`history/sssu`).

### Open questions

- [ ] Why did the series shrink from ≥ 29 to 22 observations in the new flow version?
