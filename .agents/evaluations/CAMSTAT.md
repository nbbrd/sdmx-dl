# CAMSTAT — National Institute of Statistics of Cambodia

## Re-evaluation 2026-12-07

> Mode: standard — Reason: periodic audit of all `RI_SDMX21` sources (`Sdmx21RiDriver`)
> Code baseline: 558e7b470 — Probes run live on 2026-12-07

### Summary

Healthy. Leaving `detailSupported` unset is still correct: the server ignores `detail`. The server
also ignores `lastNObservations`/`firstNObservations`, but this is harmless because sdmx-dl
re-filters on the client. The catalog grew from ≥ 62 to 92 flows.

### Claims

| # | Claim | Origin (file:line) | Without | With | Verdict |
|---|-------|--------------------|---------|------|---------|
| 1 | Endpoint is `https://nsiws-stable-camstat-live.officialstatistics.org/rest` | `Sdmx21RiDriver.java:89` | — | 200 SDMX 2.1 structure | ✅ unchanged |
| 2 | `detail` **not** supported (no `detailSupported`) | `Sdmx21RiDriver.java:83-92`, `:461-464` | `detail=serieskeysonly` → full data (obs present, same size as default) | no `detail` sent | ✅ Still needed (declaring it would be harmless but useless) |
| 3 | `all` keyword accepted | `Sdmx21RiDriver.java:462` | — | 200 | ✅ |
| 4 | Time range supported | `Sdmx21RiDriver.java:463` | — | ranges honoured | ✅ |
| 5 | `lastNObservations` supported | `Sdmx21RiDriver.java:464` | — | `lastNObservations=1` → all 198 obs returned | 🆕 server ignores it (masked by client filtering) |
| 6 | `DF_ADMISSIONS / .ASIKHM..U......A`: 10 dims, ≥ 9 series, ≥ 180 obs | `Sdmx21RiDriverTest.csv:4` | — | 10 dims, 9 series, 198 obs | ✅ unchanged |

### Drift

| Item          | Before (source)                   | Now           | Status    |
|---------------|-----------------------------------|---------------|-----------|
| Flow count    | ≥ 62 (`Sdmx21RiDriverTest.csv:4`) | 92            | changed   |
| Monitor       | upptime `camstat`                 | UP            | unchanged |
| Random sample | —                                 | not assessed  | —         |
| Open issues   | —                                 | none          | unchanged |

### Through sdmx-dl

| Source variant                       | Web-query rows passing | Notes |
|--------------------------------------|------------------------|-------|
| `CAMSTAT` (current)                  | 1/1                    | `--last-n 1` → 9 obs for 9 series (client-side filtering works) |
| `CAMSTAT_DETAIL` (`detailSupported=true`) | 1/1               | `fetch keys` → 9 keys, but the server still sends full data |

### New findings

#### `lastNObservations` / `firstNObservations` ignored

`GET …/data/<flow>/.ASIKHM..U......A/all?lastNObservations=1` → 200 with all 198 obs.
sdmx-dl declares `DATA_QUERY_OBS_COUNT`, so it sends the parameter; the full download is then
trimmed on the client, so the result is correct but no bandwidth is saved.

### Recommended actions

- [x] Update `Sdmx21RiDriverTest.csv:4` `minFlowCount` 62 → 90.
      Done in `d5276f0c0`.

### Open questions

- [ ] None.
