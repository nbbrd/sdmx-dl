# WB — World Bank

## Re-evaluation 2026-12-07

> Mode: standard — Reason: periodic audit of all `RI_SDMX21` sources (`Sdmx21RiDriver`)
> Code baseline: 558e7b470 — Probes run live on 2026-12-07

### Summary

The web-query row passes and the trailing slash is still needed. However, two declared features
are broken for users. `lastNObservations` returns the *oldest* observations, so `--last-n 1` yields
0 obs, and an `endPeriod` with a day (`2019-12-31`, as sdmx-dl sends it) triggers HTTP 500, so
every `--end` query fails. Both features should be dropped for WB so that sdmx-dl filters on the
client.

### Claims

| # | Claim | Origin (file:line) | Without | With | Verdict |
|---|-------|--------------------|---------|------|---------|
| 1 | Endpoint is `https://api.worldbank.org/v2/sdmx/rest` | `Sdmx21RiDriver.java:395` | — | 200, 2 flows | ✅ unchanged |
| 2 | Trailing slash required | `Sdmx21RiDriver.java:397` | `307 → http://dataapi.worldbank.org/…/` (HTTPS→HTTP downgrade), so sdmx-dl fails with `IOException: Downgrading protocol on redirect` | 200 | ✅ Still needed |
| 3 | `detail` supported | `Sdmx21RiDriver.java:396` | full data | `serieskeysonly` → no obs | ✅ Still needed |
| 4 | `all` keyword | `Sdmx21RiDriver.java:457` | — | key `all` + `serieskeysonly` → 200 with plain text body `Request Entity Too Large - Maximum elements allowed to query exceeded. Query limit current set to 15000` | 🆕 error body with HTTP 200 |
| 5 | Time range supported | `Sdmx21RiDriver.java:459` | — | `startPeriod=2015&endPeriod=2019` → 5 obs ✅; `endPeriod=2019-12-31` → **500** "Error during writing responce"; `startPeriod=2015-06-01` → filter ignored (all 66 obs); `startPeriod=2020-06` → 500 | ❌ Insufficient |
| 6 | `lastNObservations` supported | `Sdmx21RiDriver.java:460` | — | `lastNObservations=1` → 1960 (oldest); `=3` → 1960–1962 | ❌ Insufficient (wrong data) |
| 7 | `WDI / A.SP_POP_TOTL.USA`: 3 dims, ≥ 57 obs | `Sdmx21RiDriverTest.csv:26` | — | 3 dims, 1 series, 66 obs | ✅ unchanged |

### Drift

| Item          | Before (source)                   | Now                | Status    |
|---------------|-----------------------------------|--------------------|-----------|
| Flow count    | ≥ 1 (`Sdmx21RiDriverTest.csv:26`) | 2                  | changed   |
| Monitor       | upptime `wb`                      | UP, uptime 92.5 %  | unchanged |
| Random sample | —                                 | not assessed       | —         |
| Open issues   | —                                 | none               | unchanged |

### Through sdmx-dl

| Source variant                                | Web-query rows passing | Notes |
|-----------------------------------------------|------------------------|-------|
| `WB` (current)                                | 1/1                    | `--last-n 1` → **0 obs** (the server only sends 1960; why the client then drops it was not traced); `--start 2015-01-01 --end 2019-12-31` → `IOException: Invalid content-type in HTTP response header: 'text/html;'` (HTTP 500) |
| `WB_NOSLASH` (no `trailingSlash`)             | 0/1                    | `IOException: Downgrading protocol on redirect from 'https://api.worldbank.org/…/latest' to 'http://dataapi.worldbank.org/…/latest/'` |

### New findings

#### `lastNObservations` returns the first observations

`GET https://api.worldbank.org/v2/sdmx/rest/data/WB,WDI,1.0/A.SP_POP_TOTL.USA/all/?lastNObservations=1`
→ 200, one obs `1960 = 180671000`. sdmx-dl trusts the server and outputs 0 obs: the user silently
gets no data.

#### Day-precision `endPeriod` → HTTP 500

`…/A.SP_POP_TOTL.USA/all/?startPeriod=2015&endPeriod=2019-12-31` → `500` `text/html;`
"Internal Server Error - Error during writing responce". `formatPeriod` only shortens `YYYY-01-01`
and `YYYY-MM-01`, so any CLI `--end YYYY-12-31` hits this.

#### Oversized query reported as HTTP 200

Key `all` with `detail=serieskeysonly` → 200 with a plain-text body (see claim 4).

### Recommended actions

- [x] Drop `DATA_QUERY_OBS_COUNT` and `DATA_QUERY_TIME_RANGE` for WB (requires a per-source
      feature override, e.g. new properties), so that sdmx-dl filters on the client.
      Done in `d5276f0c0`: new properties `sdmxdl.driver.timeRangeSupported` and `sdmxdl.driver.obsCountSupported` set to false.
- [x] Update `Sdmx21RiDriverTest.csv:26` `minFlowCount` 1 → 2 (optional).
      Done in `d5276f0c0`.

### Open questions

- [ ] Does WB accept a year-only `endPeriod` for all frequencies (then sending `endPeriod=YYYY`
      would be an alternative fix)?
