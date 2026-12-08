# BIS — Bank for International Settlements

## Re-evaluation 2026-12-07

> Mode: standard — Reason: periodic audit of all `RI_SDMX21` sources (`Sdmx21RiDriver`)
> Code baseline: 558e7b470 — Probes run live on 2026-12-07

### Summary

Healthy. All declared features are honoured and the web-query row passes. The catalog grew from
≥ 18 to 32 flows.

### Claims

| # | Claim | Origin (file:line) | Without | With | Verdict |
|---|-------|--------------------|---------|------|---------|
| 1 | Endpoint is `https://stats.bis.org/api/v1` | `Sdmx21RiDriver.java:76` | — | 200 SDMX 2.1 structure | ✅ unchanged |
| 2 | `detail` supported | `Sdmx21RiDriver.java:77`, `:455-460` | full data | `serieskeysonly` → no obs | ✅ Still needed |
| 3 | `all` keyword accepted | `Sdmx21RiDriver.java:457` | — | 200 | ✅ |
| 4 | Time range supported | `Sdmx21RiDriver.java:459` | — | 2015-01..2019-12 → 60 obs (exact) | ✅ |
| 5 | `lastNObservations` supported | `Sdmx21RiDriver.java:460` | — | 1 obs | ✅ |
| 6 | `WS_EER / M.N.B.AE`: 4 dims, ≥ 326 obs | `Sdmx21RiDriverTest.csv:3` | — | 4 dims, 1 series, 394 obs | ✅ unchanged |

### Drift

| Item           | Before (source)                   | Now                | Status    |
|----------------|-----------------------------------|--------------------|-----------|
| Flow count     | ≥ 18 (`Sdmx21RiDriverTest.csv:3`) | 32                 | changed   |
| Monitor        | upptime `bis`                     | UP, uptime 87.2 %  | unchanged |
| Random sample  | —                                 | not assessed       | —         |
| Open issues    | —                                 | none               | unchanged |

### Through sdmx-dl

| Source variant  | Web-query rows passing | Notes |
|-----------------|------------------------|-------|
| `BIS` (current) | 1/1                    | range → 60 obs, `--last-n 1` → 1 obs, health OK |

### New findings

None.

### Recommended actions

- [x] Update `Sdmx21RiDriverTest.csv:3` `minFlowCount` 18 → 30.
      Done in `d5276f0c0`.

### Open questions

- [ ] Uptime 87.2 % is low for a central bank API: check the upptime history for recurring outages.
