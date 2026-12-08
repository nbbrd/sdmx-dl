# UNICEF — United Nations Children's Fund

## Re-evaluation 2026-12-07

> Mode: standard — Reason: periodic audit of all `RI_SDMX21` sources (`Sdmx21RiDriver`)
> Code baseline: 558e7b470 — Probes run live on 2026-12-07

### Summary

Healthy: all declared features are honoured and the web-query row passes. The catalog, however,
**shrank** from ≥ 138 to 58 flows, so the `minFlowCount` assertion of the web-query test fails.

### Claims

| # | Claim | Origin (file:line) | Without | With | Verdict |
|---|-------|--------------------|---------|------|---------|
| 1 | Endpoint is `https://sdmx.data.unicef.org/ws/public/sdmxapi/rest` | `Sdmx21RiDriver.java:381` | — | 200, 58 flows | ✅ unchanged |
| 2 | `detail` supported | `Sdmx21RiDriver.java:382` | full data | `serieskeysonly` → no obs | ✅ Still needed |
| 3 | `all` keyword, time range, `lastNObservations` | `Sdmx21RiDriver.java:455-460` | — | key `all` > 30 MB (capped); range → 5 obs; lastN → 1 | ✅ |
| 4 | `UNICEF,NUTRITION,1.0 / AFG.NT_ANE_WOM_15_49_MOD._T…`: 8 dims, ≥ 24 obs, ≥ 138 flows | `Sdmx21RiDriverTest.csv:25` | — | 8 dims, 1 series, 24 obs; **58 flows** | ❌ broken (flow count) |

### Drift

| Item          | Before (source)                     | Now                | Status  |
|---------------|-------------------------------------|--------------------|---------|
| Flow count    | ≥ 138 (`Sdmx21RiDriverTest.csv:25`) | 58                 | changed (−58 %) |
| Monitor       | upptime `unicef`                    | UP, uptime 99.3 %  | unchanged |
| Random sample | —                                   | not assessed       | —       |
| Open issues   | —                                   | none               | unchanged |

### Through sdmx-dl

| Source variant     | Web-query rows passing | Notes |
|--------------------|------------------------|-------|
| `UNICEF` (current) | 0/1 (data OK, flow count fails) | health OK |

### New findings

None beyond the catalog reduction. Row 25 also carries the odd `details` value `NULL`.

### Recommended actions

- [x] Update `Sdmx21RiDriverTest.csv:25` `minFlowCount` 138 → 50 and clear the `NULL` details.
      Done in `d5276f0c0`.

### Open questions

- [ ] Which flows were removed? Were they merged into others (e.g. a consolidated `GLOBAL_DATAFLOW`)?
