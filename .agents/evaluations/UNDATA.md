# UNDATA — United Nations Data

## Re-evaluation 2026-12-07

> Mode: standard — Reason: periodic audit of all `RI_SDMX21` sources (`Sdmx21RiDriver`)
> Code baseline: 558e7b470 — Probes run live on 2026-12-07

### Summary

Working, and the web-query row passes, but the endpoint has moved: `https://data.un.org/WS/rest/…`
now answers `302` to `https://data.un.org/legacy/ws/rest/…`, which doubles every request. A variant
using the new path directly works. The catalog grew from ≥ 7 to 15 flows.

### Claims

| # | Claim | Origin (file:line) | Without | With | Verdict |
|---|-------|--------------------|---------|------|---------|
| 1 | Endpoint is `https://data.un.org/WS/rest` | `Sdmx21RiDriver.java:369` | — | `302 → https://data.un.org/legacy/ws/rest/…`, then 200 | 🔄 Changed — redirected |
| 2 | `detail` supported | `Sdmx21RiDriver.java:370` | full data | `serieskeysonly` → no obs | ✅ Still needed |
| 3 | `all` keyword, `lastNObservations` | `Sdmx21RiDriver.java:457`, `:460` | — | lastN → 1 obs | ✅ |
| 4 | Time range | `Sdmx21RiDriver.java:459` | — | 2015–2019 → 0 obs, as expected since the series covers 1993–2012 | ✅ |
| 5 | `DF_UNDATA_COUNTRYDATA / A.AG_PRD_FISH.T.T.NA.NA.KHM.NA`: 8 dims, ≥ 20 obs | `Sdmx21RiDriverTest.csv:24` | — | 8 dims, 1 series, 20 obs (flow version 1.4) | ✅ unchanged |

### Drift

| Item          | Before (source)                    | Now                                | Status  |
|---------------|------------------------------------|------------------------------------|---------|
| Endpoint      | `/WS/rest`                         | 302 → `/legacy/ws/rest`            | changed |
| Flow count    | ≥ 7 (`Sdmx21RiDriverTest.csv:24`)  | 15                                 | changed |
| Monitor       | upptime `undata`                   | UP, uptime 95.3 %                  | unchanged |
| Random sample | —                                  | not assessed                       | —       |
| Open issues   | —                                  | none                               | unchanged |

### Through sdmx-dl

| Source variant                                    | Web-query rows passing | Notes |
|---------------------------------------------------|------------------------|-------|
| `UNDATA` (current)                                | 1/1                    | `-v` shows each request twice (`/WS/rest/…` then `/legacy/ws/rest/…`) |
| `UNDATA_LEGACY` (`https://data.un.org/legacy/ws/rest`) | 1/1               | no redirect |

### New findings

#### Endpoint redirect

`GET https://data.un.org/WS/rest/dataflow/all/all/latest` → `302 Location: https://data.un.org/legacy/ws/rest/dataflow/all/all/latest`.
The *legacy* path name suggests that UNdata is migrating to a new platform; the old service may
disappear.

### Recommended actions

- [x] Update the endpoint in `Sdmx21RiDriver.java:369` and `docs/assets/sources.csv` to
      `https://data.un.org/legacy/ws/rest`, and update the sdmx-upptime `undata` monitor.
      Done in `d5276f0c0`: endpoint is now `https://data.un.org/legacy/ws/rest`.
- [x] Update `Sdmx21RiDriverTest.csv:24` `minFlowCount` 7 → 15.
      Done in `d5276f0c0`.

### Open questions

- [ ] Does UNdata offer a new (non-legacy) SDMX endpoint?
