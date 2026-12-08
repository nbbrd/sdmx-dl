# ECB — European Central Bank

## Re-evaluation 2026-12-07

> Mode: standard — Reason: periodic audit of all `RI_SDMX21` sources (`Sdmx21RiDriver`)
> Code baseline: 558e7b470 — Probes run live on 2026-12-07

### Summary

Healthy when queried at a moderate pace: all features are honoured and both web-query rows pass.
New: the ECB rate limiter returns HTTP 503 (HTML) after a short burst of requests, which made
`list flows` fail twice during the parallel audit. The catalog grew from ≥ 178 to 216 flows.

### Claims

| # | Claim | Origin (file:line) | Without | With | Verdict |
|---|-------|--------------------|---------|------|---------|
| 1 | Endpoint is `https://data-api.ecb.europa.eu/service` | `Sdmx21RiDriver.java:100` | — | 200 SDMX 2.1 structure (148 KB) | ✅ unchanged |
| 2 | `detail` supported | `Sdmx21RiDriver.java:101`, `:455-460` | 335 obs | `serieskeysonly` → 0 obs | ✅ Still needed |
| 3 | `all` keyword accepted | `Sdmx21RiDriver.java:457` | — | 200 | ✅ |
| 4 | Time range supported | `Sdmx21RiDriver.java:459` | — | `startPeriod=2015&endPeriod=2019-12-31` → 60 obs | ✅ |
| 5 | `lastNObservations` supported | `Sdmx21RiDriver.java:460` | — | 1 obs | ✅ |
| 6 | `EXR / M.CHF.EUR.SP00.` (trailing wildcard): ≥ 2 series, ≥ 548 obs | `Sdmx21RiDriverTest.csv:5` | — | 2 series, 670 obs | ✅ unchanged |
| 7 | `EXR / M.CHF.EUR.SP00.A`: ≥ 45 obs | `Sdmx21RiDriverTest.csv:6` | — | 1 series, 335 obs | ✅ unchanged |

### Drift

| Item          | Before (source)                    | Now                                  | Status  |
|---------------|------------------------------------|--------------------------------------|---------|
| Flow count    | ≥ 178 (`Sdmx21RiDriverTest.csv:5`) | 216                                  | changed |
| Monitor       | upptime `ecb`                      | UP                                   | unchanged |
| Rate limiting | —                                  | 503 HTML after a few requests/second | 🆕 changed |
| Random sample | —                                  | not assessed                         | —       |
| Open issues   | —                                  | none                                 | unchanged |

### Through sdmx-dl

| Source variant  | Web-query rows passing | Notes |
|-----------------|------------------------|-------|
| `ECB` (current) | 2/2                    | `list flows` failed twice with 503 during the parallel run; data, keys, range (60 obs), `--last-n 1` OK |

### New findings

#### Rate limiting (HTTP 503)

During the raw probes (sequential, 700 ms apart) and the parallel CLI pass, ECB answered
`503 Service Unavailable` with an HTML body after a few requests. When the requests were spaced
8 s apart, every request succeeded (data 4.5 s, keys 6.1 s, range 15.9 s, lastN 5.3 s, flows 0.5 s).
Users running scripted bulk downloads may hit it; sdmx-dl surfaces it as a plain
`ThrowingStatusException: 503`.

### Recommended actions

- [x] Update `Sdmx21RiDriverTest.csv:5-6` `minFlowCount` 178 → 210.
      Done in `d5276f0c0`.
- [ ] Consider honouring `Retry-After` / retrying on 503 in the HTTP layer (generic, not ECB-specific).

### Open questions

- [ ] What are ECB's documented rate limits? Does the 503 response carry a `Retry-After` header?
      Checked on 2026-12-08: no `Retry-After`. 60 parallel identical `dataflow/all/all/latest` requests
      → 47 × 200, 13 × 503 (`text/html`, "We are experiencing some problems at the moment. Please try
      again in few minutes."). 60 parallel requests with distinct query strings, and 75 mixed
      structure/data requests, all got 200. Since `RateLimitingDecoration` only reacts to 429, a 503
      retry would need a fixed back-off instead of `Retry-After`.
