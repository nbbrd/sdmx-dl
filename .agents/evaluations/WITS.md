# WITS — World Integrated Trade Solution (World Bank)

## Re-evaluation 2026-12-07

> Mode: standard — Reason: periodic audit of all `RI_SDMX21` sources (`Sdmx21RiDriver`)
> Code baseline: 558e7b470 — Probes run live on 2026-12-07

### Summary

The web-query row passes, but the service is very slow (≈ 100 s per data query). `detail` is now
supported by the server but not declared. The trailing slash only saves a redirect. Day/month
periods are rejected with `400 Invalid Year`, so every `--start/--end` query fails. Long `lastN`
and `keys` calls failed with XML parse errors after 3+ minutes.

### Claims

| # | Claim | Origin (file:line) | Without | With | Verdict |
|---|-------|--------------------|---------|------|---------|
| 1 | Endpoint is `https://wits.worldbank.org/API/V1/SDMX/V21/rest` | `Sdmx21RiDriver.java:409` | — | 200, 4 flows | ✅ unchanged |
| 2 | Trailing slash required | `Sdmx21RiDriver.java:410` | flows 200; data → redirect to `…/all/` (with raw commas) then 200, 31 obs | 200 directly | 🔄 Changed — only avoids a redirect |
| 3 | `detail` **not** supported | `Sdmx21RiDriver.java:403-413`, `:461-464` | — | `detail=serieskeysonly` → no obs (raw); `WITS_DETAIL` keys OK | 🗑️ Obsolete — under-declared |
| 4 | `all` keyword | `Sdmx21RiDriver.java:462` | — | key `all` → `413` `wits:error id=130 "Response too large"` | 🔄 accepted but too large |
| 5 | Time range supported | `Sdmx21RiDriver.java:463` | — | `startPeriod=2015&endPeriod=2019` OK; `endPeriod=2019-12-31` / `startPeriod=2020-06` → **400** `wits:error id=150 "Invalid Year."` | ❌ Insufficient |
| 6 | `lastNObservations` supported | `Sdmx21RiDriver.java:464` | — | raw: 1 obs (2023) ✅; CLI `--last-n 1` → `XMLStreamException: ParseError at [2410,14]` after 184 s | ❓ CLI failure likely a truncated response |
| 7 | `DF_WITS_Tariff_TRAINS / A.068.000.250490.Reported`: 5 dims, ≥ 24 obs | `Sdmx21RiDriverTest.csv:27` | — | 5 dims, 1 series, 31 obs (108 s) | ✅ unchanged |

### Drift

| Item          | Before (source)                  | Now                         | Status    |
|---------------|----------------------------------|-----------------------------|-----------|
| Flow count    | ≥ 4 (`Sdmx21RiDriverTest.csv:27`) | 4                          | unchanged |
| Latency       | —                                | data ≈ 100 s, keys ≈ 72 s   | changed   |
| Monitor       | upptime `wits`                   | UP, uptime 94.4 %           | unchanged |
| Open issues   | —                                | none                        | unchanged |

### Through sdmx-dl

| Source variant                                    | Web-query rows passing | Notes |
|---------------------------------------------------|------------------------|-------|
| `WITS` (current)                                  | 1/1                    | range → `ThrowingStatusException: 400`; `--last-n 1` → XML parse error (184 s) |
| `WITS_DETAIL` (`detailSupported`, slash)          | 1/1                    | `fetch keys` with `serieskeysonly` → 1 key (74 s) |
| `WITS_NOSLASH` (no slash, no detail)              | 1/1                    | data OK via redirect; `fetch keys` → XML parse error (217 s) |

### New findings

#### Day/month periods rejected

`…/A.068.000.250490.Reported/all/?startPeriod=2015&endPeriod=2019-12-31` → `400`
`<string xmlns="http://schemas.microsoft.com/2003/10/Serialization/">&lt;wits:error …&gt;&lt;wits:message id="150" key="Invalid Year."&gt;The provided year parameter value is not valid.…`.
Only year values are accepted, and sdmx-dl sends `YYYY-12-31` for any `--end` on Dec 31.

#### Truncated responses on long calls

Three CLI calls that ran for more than 3 minutes ended with `javax.xml.stream.XMLStreamException: ParseError`,
which suggests the server or a proxy cuts the connection.

### Recommended actions

- [x] Set `detailSupported=true` for WITS (`Sdmx21RiDriver.java:403-413`).
      Done in `d5276f0c0`.
- [x] Drop `DATA_QUERY_TIME_RANGE` for WITS (requires a per-source feature override), or send
      year-only periods.
      Done in `d5276f0c0`: `sdmxdl.driver.timeRangeSupported` set to false.
- [ ] Keep the trailing slash (it saves a redirect per request) but update the comment/rationale.

### Open questions

- [ ] Is the parse error a server-side timeout? Measure with `curl -m 600` on a `lastNObservations` query.
