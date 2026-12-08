# INEGI — Instituto Nacional de Estadística y Geografía (Mexico)

## Re-evaluation 2026-12-07

> Mode: standard — Reason: periodic audit of all `RI_SDMX21` sources (`Sdmx21RiDriver`)
> Code baseline: 558e7b470 — Probes run live on 2026-12-07

### Summary

Healthy. The trailing slash is **still needed**, but only for structure queries: without it,
`datastructure/…` returns an HTML page, while the flow and data queries work either way. All other
features are honoured and the web-query row passes. Monitor uptime is low (70.4 %).

### Claims

| # | Claim | Origin (file:line) | Without | With | Verdict |
|---|-------|--------------------|---------|------|---------|
| 1 | Endpoint is `https://sdmx.snieg.mx/ServiceV6/rest` | `Sdmx21RiDriver.java:152` | — | 200 | ✅ unchanged |
| 2 | Trailing slash required (`trailingSlash=true`) | `Sdmx21RiDriver.java:154`, `:443-444` | `datastructure/OECD/INFRA_ANNUAL_LABOUR/3.2?references=descendants` → 200 `text/html` (2339 B), so sdmx-dl fails with `Unsupported media type 'text/html'`; flows and data → 200 SDMX | `…/3.2/?references=descendants` → SDMX | 🔄 Changed — still needed, but only for structure queries |
| 3 | `detail` supported | `Sdmx21RiDriver.java:153` | — | `serieskeysonly` → no obs | ✅ Still needed |
| 4 | `all` keyword, time range, `lastNObservations` | `Sdmx21RiDriver.java:455-460` | — | range 2015–2019 → 20 obs, lastN → 1 obs | ✅ |
| 5 | `INFRA_ANNUAL_LABOUR / Q.MX.POPLFS.Y15T64._T._T.N.PS`: 8 dims, ≥ 83 obs | `Sdmx21RiDriverTest.csv:10` | — | 8 dims, 1 series, 86 obs | ✅ unchanged |

### Drift

| Item          | Before (source)                   | Now                | Status    |
|---------------|-----------------------------------|--------------------|-----------|
| Flow count    | ≥ 3 (`Sdmx21RiDriverTest.csv:10`) | 4                  | changed   |
| Monitor       | upptime `inegi`                   | UP, uptime 70.4 %  | unchanged |
| Random sample | —                                 | not assessed       | —         |
| Open issues   | —                                 | none               | unchanged |

### Through sdmx-dl

| Source variant                       | Web-query rows passing | Notes |
|--------------------------------------|------------------------|-------|
| `INEGI` (current)                    | 1/1                    | health OK |
| `INEGI_NOSLASH` (no `trailingSlash`) | 0/1                    | `list flows` OK (4); `list dimensions`/`fetch data` → `IOException: Unsupported media type 'text/html'` |

### New findings

None (scope change of claim 2 only).

### Recommended actions

- [x] Update `Sdmx21RiDriverTest.csv:10` `minFlowCount` 3 → 4 (optional).
      Done in `d5276f0c0`.

### Open questions

- [ ] Why is uptime only 70.4 %? Check the upptime history.
