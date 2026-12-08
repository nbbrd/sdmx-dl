# OECD — Organisation for Economic Co-operation and Development

## Re-evaluation 2026-12-07

> Mode: standard — Reason: periodic audit of all `RI_SDMX21` sources (`Sdmx21RiDriver`)
> Code baseline: 558e7b470 — Probes run live on 2026-12-07

### Summary

Healthy, but rate limited. All declared features are honoured and the web-query row passes.
During the parallel CLI pass, however, the range query and `check health` got HTTP 429. The
catalog has 1555 flows (≥ 1400).

### Claims

| # | Claim | Origin (file:line) | Without | With | Verdict |
|---|-------|--------------------|---------|------|---------|
| 1 | Endpoint is `https://sdmx.oecd.org/public/rest` | `Sdmx21RiDriver.java:209` | — | 200 | ✅ unchanged |
| 2 | `detail` supported | `Sdmx21RiDriver.java:210` | full data | `serieskeysonly` → no obs | ✅ Still needed |
| 3 | `all` keyword, time range, `lastNObservations` | `Sdmx21RiDriver.java:455-460` | — | honoured (raw probes) | ✅ |
| 4 | `OECD.SDD.TPS,DSD_G20_PRICES@DF_G20_PRICES,1.0 / ARG.A.N.CPI.PA._T.N.GY`: 8 dims, ≥ 7 obs | `Sdmx21RiDriverTest.csv:14` | — | 8 dims, 1 series, 8 obs | ✅ unchanged |

### Drift

| Item          | Before (source)                      | Now                         | Status  |
|---------------|--------------------------------------|-----------------------------|---------|
| Flow count    | ≥ 1400 (`Sdmx21RiDriverTest.csv:14`) | 1555                        | changed |
| Rate limiting | —                                    | HTTP 429 under a short burst | 🆕 changed |
| Monitor       | upptime `oecd`                       | UP; `check health` DEGRADED (429 on access) | changed |
| Random sample | —                                    | not assessed                | —       |
| Open issues   | —                                    | none                        | unchanged |

### Through sdmx-dl

| Source variant   | Web-query rows passing | Notes |
|------------------|------------------------|-------|
| `OECD` (current) | 1/1                    | range and `check health` → `ThrowingStatusException: 429` |

### New findings

#### HTTP 429 Too Many Requests

After about 6 requests within a minute (flows, structure, data, keys, lastN), the next requests
returned `429`. OECD documents a per-IP quota on its public API. sdmx-dl reports it as a plain
status exception.

### Recommended actions

- [x] Update `Sdmx21RiDriverTest.csv:14` `minFlowCount` 1400 → 1500 (optional).
      Done in `d5276f0c0`.
- [ ] Consider honouring `Retry-After` on 429/503 in the HTTP layer (generic).

### Open questions

- [ ] None.
