# NB — Norges Bank

## Re-evaluation 2026-12-07

> Mode: standard — Reason: periodic audit of all `RI_SDMX21` sources (`Sdmx21RiDriver`)
> Code baseline: 558e7b470 — Probes run live on 2026-12-07

### Summary

Healthy. All declared features are honoured and the web-query row passes. The catalog grew from
≥ 9 to 24 flows.

### Claims

| # | Claim | Origin (file:line) | Without | With | Verdict |
|---|-------|--------------------|---------|------|---------|
| 1 | Endpoint is `https://data.norges-bank.no/api` | `Sdmx21RiDriver.java:179` | — | 200 | ✅ unchanged |
| 2 | `detail` supported | `Sdmx21RiDriver.java:180` | full data | `serieskeysonly` → no obs | ✅ Still needed |
| 3 | `all` keyword, time range, `lastNObservations` | `Sdmx21RiDriver.java:455-460` | — | honoured | ✅ |
| 4 | `EXR / A.AUD.NOK.SP`: 4 dims, ≥ 40 obs | `Sdmx21RiDriverTest.csv:12` | — | 4 dims, 1 series, 45 obs | ✅ unchanged |

### Drift

| Item          | Before (source)                   | Now          | Status    |
|---------------|-----------------------------------|--------------|-----------|
| Flow count    | ≥ 9 (`Sdmx21RiDriverTest.csv:12`) | 24           | changed   |
| Monitor       | upptime `nb`                      | UP           | unchanged |
| Random sample | —                                 | not assessed | —         |
| Open issues   | —                                 | none         | unchanged |

### Through sdmx-dl

| Source variant | Web-query rows passing | Notes |
|----------------|------------------------|-------|
| `NB` (current) | 1/1                    | health OK |

### New findings

None. Note that `startPeriod=2020-06` on annual data excludes 2020 (the server treats the period
as an instant). sdmx-dl only sends this shape when a user asks for a mid-year start.

### Recommended actions

- [x] Update `Sdmx21RiDriverTest.csv:12` `minFlowCount` 9 → 20.
      Done in `d5276f0c0`.

### Open questions

- [ ] None.
