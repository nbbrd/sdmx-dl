# NBB — National Bank of Belgium

## Re-evaluation 2026-12-07

> Mode: standard — Reason: periodic audit of all `RI_SDMX21` sources (`Sdmx21RiDriver`)
> Code baseline: 558e7b470 — Probes run live on 2026-12-07

### Summary

Healthy for users: all features are honoured and the web-query row passes, including on a
2-dimension flow. The upptime monitor, however, reports DOWN (uptime 83 %) while direct access
works, so `check health` says DEGRADED. The catalog has 224 flows (≥ 212).

### Claims

| # | Claim | Origin (file:line) | Without | With | Verdict |
|---|-------|--------------------|---------|------|---------|
| 1 | Endpoint is `https://nsidisseminate-stat.nbb.be/rest` | `Sdmx21RiDriver.java:194` | — | 200 | ✅ unchanged |
| 2 | `detail` supported | `Sdmx21RiDriver.java:195` | full data | `serieskeysonly` → no obs | ✅ Still needed |
| 3 | `all` keyword, time range, `lastNObservations` | `Sdmx21RiDriver.java:455-460` | — | range → 60 obs, lastN → 1 obs | ✅ |
| 4 | `DF_EXR / M.AUD`: 2 dims, ≥ 225 obs | `Sdmx21RiDriverTest.csv:13` | — | 2 dims, 1 series, 335 obs | ✅ unchanged |

### Drift

| Item          | Before (source)                     | Now                                        | Status  |
|---------------|-------------------------------------|--------------------------------------------|---------|
| Flow count    | ≥ 212 (`Sdmx21RiDriverTest.csv:13`) | 224                                        | changed |
| Monitor       | upptime `nbb`                       | **DOWN**, uptime 83.0 %; access OK (254 ms) | changed |
| Random sample | —                                   | not assessed                               | —       |
| Open issues   | —                                   | none                                       | unchanged |

### Through sdmx-dl

| Source variant  | Web-query rows passing | Notes |
|-----------------|------------------------|-------|
| `NBB` (current) | 1/1                    | `check health` → DEGRADED (monitor DOWN, access YES) |

### New findings

None for the service itself; see the monitor drift.

### Recommended actions

- [x] Update `Sdmx21RiDriverTest.csv:13` `minFlowCount` 212 → 220 (optional).
      Done in `d5276f0c0`.
- [ ] Investigate the sdmx-upptime `nbb` check, which reports DOWN while the endpoint answers.

### Open questions

- [ ] Is the upptime check blocked (user agent, rate limit) or is the service flapping?
