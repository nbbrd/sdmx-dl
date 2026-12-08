# ESCAP — UN Economic and Social Commission for Asia and the Pacific

## Re-evaluation 2026-12-07

> Mode: standard — Reason: periodic audit of all `RI_SDMX21` sources (`Sdmx21RiDriver`)
> Code baseline: 558e7b470 — Probes run live on 2026-12-07

### Summary

Healthy. All declared features are honoured and the web-query row passes (now 10 series instead of
≥ 6). The catalog has 3 flows (was ≥ 2).

### Claims

| # | Claim | Origin (file:line) | Without | With | Verdict |
|---|-------|--------------------|---------|------|---------|
| 1 | Endpoint is `https://api-dataexplorer.unescap.org/rest` | `Sdmx21RiDriver.java:112` | — | 200 | ✅ unchanged |
| 2 | `detail` supported | `Sdmx21RiDriver.java:113`, `:455-460` | full data | `serieskeysonly` → no obs | ✅ Still needed |
| 3 | `all` keyword accepted | `Sdmx21RiDriver.java:457` | — | key `all` → 107,885 series in 62 s | ✅ |
| 4 | Time range supported | `Sdmx21RiDriver.java:459` | — | honoured | ✅ |
| 5 | `lastNObservations` supported | `Sdmx21RiDriver.java:460` | — | 1 obs/series | ✅ |
| 6 | `SDG_Dataflow / Europe.G01_01_01..A`: 4 dims, ≥ 6 series, ≥ 88 obs | `Sdmx21RiDriverTest.csv:7` | — | 4 dims, 10 series, 136 obs (flow version 2.10) | ✅ unchanged |

### Drift

| Item          | Before (source)                  | Now          | Status    |
|---------------|----------------------------------|--------------|-----------|
| Flow count    | ≥ 2 (`Sdmx21RiDriverTest.csv:7`) | 3            | changed   |
| Monitor       | upptime `escap`                  | UP           | unchanged |
| Random sample | —                                | not assessed | —         |
| Open issues   | —                                | none         | unchanged |

### Through sdmx-dl

| Source variant    | Web-query rows passing | Notes |
|-------------------|------------------------|-------|
| `ESCAP` (current) | 1/1                    | health OK |

### New findings

None.

### Recommended actions

- [x] Update `Sdmx21RiDriverTest.csv:7` `minFlowCount` 2 → 3 (optional).
      Done in `d5276f0c0`.

### Open questions

- [ ] None.
