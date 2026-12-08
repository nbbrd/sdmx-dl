# IMF_SDMX_CENTRAL — International Monetary Fund SDMX Central

## Re-evaluation 2026-12-07

> Mode: standard — Reason: periodic audit of all `RI_SDMX21` sources (`Sdmx21RiDriver`)
> Code baseline: 558e7b470 — Probes run live on 2026-12-07

### Summary

Broken for data. Structures still work (216 flows), but every data query returns
`501 Data Queries are not implemented`, so the web-query row fails. This matches the long-standing
open issue #109 ("Fix IMF_SDMX_CENTRAL missing data"). The monitor reports UP because it only
checks the flow listing.

### Claims

| # | Claim | Origin (file:line) | Without | With | Verdict |
|---|-------|--------------------|---------|------|---------|
| 1 | Endpoint is `https://sdmxcentral.imf.org/ws/public/sdmxapi/rest` | `Sdmx21RiDriver.java:139` | — | structures 200; **data 501** | ❌ Insufficient (data) |
| 2 | `detail` supported | `Sdmx21RiDriver.java:140` | — | 501 | ❓ Not reproducible |
| 3 | `all` keyword, time range, `lastNObservations` | `Sdmx21RiDriver.java:455-460` | — | 501 | ❓ Not reproducible |
| 4 | `IMF,SBS,1.0 / SBS.AT.NS_CB_AC_EUR._Z.Q`: 5 dims, ≥ 46 obs | `Sdmx21RiDriverTest.csv:9` | — | 5 dims OK; data → `ThrowingStatusException: 501` | ❌ broken |

### Drift

| Item          | Before (source)                    | Now                        | Status    |
|---------------|------------------------------------|----------------------------|-----------|
| Flow count    | ≥ 125 (`Sdmx21RiDriverTest.csv:9`) | 216                        | changed   |
| Data service  | ≥ 46 obs                           | 501 on every data request  | broken    |
| Monitor       | upptime `imf-sdmx-central`         | UP, uptime 93.1 %          | unchanged (misleading) |
| Open issues   | #109                               | still open                 | unchanged |

### Through sdmx-dl

| Source variant               | Web-query rows passing | Notes |
|------------------------------|------------------------|-------|
| `IMF_SDMX_CENTRAL` (current) | 0/1                    | `list flows`/`list dimensions` OK; data, keys, `--last-n`, range → 501 |

### New findings

#### Data queries return 501

`GET https://sdmxcentral.imf.org/ws/public/sdmxapi/rest/data/IMF%2CSBS%2C1.0/SBS.AT.NS_CB_AC_EUR._Z.Q/all`
→ `501` with body `<message:Error>… code="501" … Data Queries are not implemented`.
SDMX Central is a registry (Fusion Registry), so it serves structures only.

### Recommended actions

- [ ] Decide the fate of the source (see #109): remove it, keep it as structure-only and document
      this in its description, or point it to the IMF data service.
- [x] Until then, change `Sdmx21RiDriverTest.csv:9` so that it does not expect data
      (or remove the row), and raise `minFlowCount` 125 → 210.
      Done in `d5276f0c0`: row removed (data now returns HTTP 501).

### Open questions

- [ ] Is there an IMF SDMX 2.1 data endpoint that should replace this one?
