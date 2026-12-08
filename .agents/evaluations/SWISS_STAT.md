# SWISS_STAT — Swiss Federal Statistical Office

## Re-evaluation 2026-12-07

> Mode: standard — Reason: periodic audit of all `RI_SDMX21` sources (`Sdmx21RiDriver`)
> Code baseline: 558e7b470 — Probes run live on 2026-12-07

### Summary

Healthy. All declared features are honoured and the web-query row passes. The catalog more than
doubled (≥ 115 → 278 flows).

### Claims

| # | Claim | Origin (file:line) | Without | With | Verdict |
|---|-------|--------------------|---------|------|---------|
| 1 | Endpoint is `https://disseminate.stats.swiss/rest` | `Sdmx21RiDriver.java:331` | — | 200 | ✅ unchanged |
| 2 | `detail` supported | `Sdmx21RiDriver.java:332` | full data | `serieskeysonly` → no obs | ✅ Still needed |
| 3 | `all` keyword, time range, `lastNObservations` | `Sdmx21RiDriver.java:455-460` | — | range → 3 obs, lastN → 1 | ✅ |
| 4 | `CH1.PASTA,DF_PASTA_552_NUTS2_DEMAND,1.0.0 / A.552001.20101.AUSL.CI.1`: 6 dims, ≥ 8 obs | `Sdmx21RiDriverTest.csv:23` | — | 6 dims, 1 series, 9 obs | ✅ unchanged |

### Drift

| Item          | Before (source)                     | Now                | Status    |
|---------------|-------------------------------------|--------------------|-----------|
| Flow count    | ≥ 115 (`Sdmx21RiDriverTest.csv:23`) | 278                | changed   |
| Monitor       | upptime `swiss_stat`                | UP, uptime 89.7 %  | unchanged |
| Random sample | —                                   | not assessed       | —         |
| Open issues   | —                                   | none               | unchanged |

### Through sdmx-dl

| Source variant         | Web-query rows passing | Notes |
|------------------------|------------------------|-------|
| `SWISS_STAT` (current) | 1/1                    | health OK |

### New findings

None.

### Recommended actions

- [x] Update `Sdmx21RiDriverTest.csv:23` `minFlowCount` 115 → 270.
      Done in `d5276f0c0`.

### Open questions

- [ ] None.
