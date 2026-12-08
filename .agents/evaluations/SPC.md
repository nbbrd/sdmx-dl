# SPC — Pacific Data Hub

## Re-evaluation 2026-12-07

> Mode: standard — Reason: periodic audit of all `RI_SDMX21` sources (`Sdmx21RiDriver`)
> Code baseline: 558e7b470 — Probes run live on 2026-12-07

### Summary

Healthy. All declared features are honoured and the web-query row passes. The catalog more than
doubled (≥ 55 → 127 flows).

### Claims

| # | Claim | Origin (file:line) | Without | With | Verdict |
|---|-------|--------------------|---------|------|---------|
| 1 | Endpoint is `https://stats-nsi-stable.pacificdata.org/rest` | `Sdmx21RiDriver.java:247` | — | 200 | ✅ unchanged |
| 2 | `detail` supported | `Sdmx21RiDriver.java:248` | full data | `serieskeysonly` → no obs | ✅ Still needed |
| 3 | `all` keyword, time range, `lastNObservations` | `Sdmx21RiDriver.java:455-460` | — | range 2015–2019 → 5 obs, lastN → 1 | ✅ |
| 4 | `DF_BOP / A.TO.O_FLA1_FEF61_S1V.L_T`: 4 dims, ≥ 10 obs | `Sdmx21RiDriverTest.csv:18` | — | 4 dims, 1 series, 11 obs (flow version 2.0) | ✅ unchanged |

### Drift

| Item          | Before (source)                    | Now                 | Status    |
|---------------|------------------------------------|---------------------|-----------|
| Flow count    | ≥ 55 (`Sdmx21RiDriverTest.csv:18`) | 127                 | changed   |
| Monitor       | upptime `spc`                      | UP, uptime 99.2 %   | unchanged |
| Random sample | —                                  | not assessed        | —         |
| Open issues   | —                                  | none                | unchanged |

### Through sdmx-dl

| Source variant  | Web-query rows passing | Notes |
|-----------------|------------------------|-------|
| `SPC` (current) | 1/1                    | health OK |

### New findings

None.

### Recommended actions

- [x] Update `Sdmx21RiDriverTest.csv:18` `minFlowCount` 55 → 120.
      Done in `d5276f0c0`.

### Open questions

- [ ] None.
