# STATCAN_CENSUS — Statistics Canada, Census Profile

## Re-evaluation 2026-12-07

> Mode: standard — Reason: periodic audit of all `RI_SDMX21` sources (`Sdmx21RiDriver`)
> Code baseline: 558e7b470 — Probes run live on 2026-12-07

### Summary

The service works, but its catalog was fully replaced: it now has 14 *Census Profile* flows of
agency `STC_CP`, and the test flow `CA1,DF_RURAL_12100138_SWITCH,1.0` is gone, so the web-query
row fails. A replacement row on `STC_CP,DF_PR,1.3` works.

### Claims

| # | Claim | Origin (file:line) | Without | With | Verdict |
|---|-------|--------------------|---------|------|---------|
| 1 | Endpoint is `https://api.statcan.gc.ca/census-recensement/profile/sdmx/rest` | `Sdmx21RiDriver.java:286` | — | 200, 14 flows | ✅ unchanged |
| 2 | `detail` supported | `Sdmx21RiDriver.java:287` | full data | `serieskeysonly` → no obs | ✅ Still needed |
| 3 | `all` keyword | `Sdmx21RiDriver.java:457` | — | `fetch keys … STC_CP,DF_PR,1.3 all` → 221,005 keys | ✅ |
| 4 | Time range, `lastNObservations` | `Sdmx21RiDriver.java:459-460` | — | not re-probed on the new catalog (single 2021 observation per series) | ➖ not assessed |
| 5 | `CA1,DF_RURAL_12100138_SWITCH,1.0 / A.CA.EXP_EST.11`: 4 dims, ≥ 24 obs, ≥ 16 flows | `Sdmx21RiDriverTest.csv:20` | — | raw: 404 "Could not find Dataflow and/or DSD"; CLI: `Missing flow` | ❌ broken |

### Drift

| Item          | Before (source)                    | Now                                                                 | Status  |
|---------------|------------------------------------|---------------------------------------------------------------------|---------|
| Catalog       | `CA1` flows, ≥ 16                  | 14 `STC_CP` flows: DF_ADA, DF_CD, DF_CMACA, DF_CSD, DF_CT, DF_DA, DF_DCSD (1.0), DF_DPL, DF_ER, DF_FED (2.0), DF_FSA (1.0), DF_HR (1.0), DF_POPCNTR, DF_PR (others 1.3) | changed |
| Monitor       | upptime `statcan_census`           | UP, uptime 99.3 %                                                   | unchanged |
| Random sample | —                                  | not assessed                                                        | —       |
| Open issues   | #274 (use STATCAN SDMX API)        | still open (related)                                                | unchanged |

### Through sdmx-dl

| Source variant             | Web-query rows passing | Notes |
|----------------------------|------------------------|-------|
| `STATCAN_CENSUS` (current) | 0/1                    | `Missing flow 'CA1,DF_RURAL_12100138_SWITCH,1.0'` |
| candidate row              | 1/1                    | `STC_CP,DF_PR,1.3 / A5.2021A000247.1.613.1` → 5 dims (FREQ, REF_AREA, GENDER, CHARACTERISTIC, STATISTIC), 1 series, 1 obs (2021 = 2390) |

### New findings

None beyond the catalog replacement.

### Recommended actions

- [x] Replace `Sdmx21RiDriverTest.csv:20` with
      `STATCAN_CENSUS,"STC_CP,DF_PR,1.3",A5.2021A000247.1.613.1,14,5,1,1,`.
      Done in `d5276f0c0`.
- [ ] Update the source description if it refers to the old "rural" tables.

### Open questions

- [ ] None.
