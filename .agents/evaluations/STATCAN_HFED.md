# STATCAN_HFED — Statistics Canada, High-Frequency Electricity Data

## Re-evaluation 2026-12-07

> Mode: standard — Reason: periodic audit of all `RI_SDMX21` sources (`Sdmx21RiDriver`)
> Code baseline: 558e7b470 — Probes run live on 2026-12-07

### Summary

Working, and the web-query row passes (exactly 1859 obs), but the data looks frozen: the hourly
series covers only 2024-03-18 … 2024-07-29. One CLI `list flows` call took 485 s.

### Claims

| # | Claim | Origin (file:line) | Without | With | Verdict |
|---|-------|--------------------|---------|------|---------|
| 1 | Endpoint is `https://api.statcan.gc.ca/hfed-dehf/sdmx/rest` | `Sdmx21RiDriver.java:299` | — | 200, 10 flows | ✅ unchanged |
| 2 | `detail` supported | `Sdmx21RiDriver.java:300` | full data | `serieskeysonly` → no obs | ✅ Still needed |
| 3 | `all` keyword, `lastNObservations` | `Sdmx21RiDriver.java:457`, `:460` | — | lastN → 1 obs | ✅ |
| 4 | Time range | `Sdmx21RiDriver.java:459` | — | 2015–2019 / 2020 windows → 404 NoRecordsFound / 0 obs, as expected since there is no data there | ❓ Not reproducible with these windows |
| 5 | `CCEI,DF_HFED_NL,1.0 / H.CA_NL._Z.DEMAND`: 4 dims, ≥ 1859 obs | `Sdmx21RiDriverTest.csv:21` | — | 4 dims, 1 series, 1859 obs | ✅ unchanged (at the limit) |

### Drift

| Item          | Before (source)                    | Now                                | Status    |
|---------------|------------------------------------|------------------------------------|-----------|
| Flow count    | ≥ 10 (`Sdmx21RiDriverTest.csv:21`) | 10                                 | unchanged |
| Data coverage | —                                  | 2024-03-18 … 2024-07-29 (hourly)   | 🆕 stale? |
| Latency       | —                                  | `list flows` once 485 s; data 5 s  | changed   |
| Monitor       | upptime `statcan_hfed`             | UP, uptime 99.6 %                  | unchanged |
| Open issues   | —                                  | none                               | unchanged |

### Through sdmx-dl

| Source variant           | Web-query rows passing | Notes |
|--------------------------|------------------------|-------|
| `STATCAN_HFED` (current) | 1/1                    | health OK |

### New findings

None confirmed. The obs count equals `minObsCount` exactly, which suggests the series has not
grown since the row was written.

### Recommended actions

- [ ] None required. Optionally probe the time range inside 2024-04 to cover claim 4.

### Open questions

- [ ] Has StatCan stopped updating HFED (no data after 2024-07-29)?
