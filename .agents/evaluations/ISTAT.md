# ISTAT — Istituto Nazionale di Statistica (Italy)

## Re-evaluation 2026-12-07

> Mode: standard — Reason: periodic audit of all `RI_SDMX21` sources (`Sdmx21RiDriver`)
> Code baseline: 558e7b470 — Probes run live on 2026-12-07

### Summary

Unstable. The raw probes succeeded at first (5066 flows, detail, range and `lastN` honoured), but
later in the day every request, flows and data alike, returned `502` with an empty body after
exactly 30 s, a gateway timeout. As a result the web-query row failed through sdmx-dl. The catalog
grew thirteen-fold (≥ 388 → 5066 flows, 14 MB listing).

### Claims

| # | Claim | Origin (file:line) | Without | With | Verdict |
|---|-------|--------------------|---------|------|---------|
| 1 | Endpoint is `https://esploradati.istat.it/SDMXWS/rest` | `Sdmx21RiDriver.java:166` | — | first run 200 (flows 14 MB in 17 s); later 502 after 30 s | 🔄 Changed — intermittent |
| 2 | `detail` supported | `Sdmx21RiDriver.java:167` | full data | `serieskeysonly` → no obs (first run) | ✅ Still needed |
| 3 | `all` keyword, time range, `lastNObservations` | `Sdmx21RiDriver.java:455-460` | — | honoured (first run) | ✅ |
| 4 | `IT1,92_506_DF_DCCN_PILN_1,1.0 / A.IT.D21_C_W2_S1.L_2020.N.2024M9`: 6 dims, ≥ 29 obs | `Sdmx21RiDriverTest.csv:11` | — | 6 dims OK; data → 502 (twice) | ❌ broken at probe time |

### Drift

| Item          | Before (source)                     | Now                           | Status  |
|---------------|-------------------------------------|-------------------------------|---------|
| Flow count    | ≥ 388 (`Sdmx21RiDriverTest.csv:11`) | 5066 (CLI: 5074 lines)        | changed |
| Availability  | —                                   | 502 after 30 s, repeatedly    | broken (transient?) |
| Monitor       | upptime `istat`                     | UP, uptime 98.2 %; `check health` DEGRADED (access 502) | changed |
| Random sample | —                                   | not assessed                  | —       |
| Open issues   | —                                   | none                          | unchanged |

### Through sdmx-dl

| Source variant    | Web-query rows passing | Notes |
|-------------------|------------------------|-------|
| `ISTAT` (current) | 0/1                    | `list flows` OK in 76 s, then data/keys/range/lastN → `ThrowingStatusException: 502` |

### New findings

#### Gateway timeout (502 after 30 s)

`GET https://esploradati.istat.it/SDMXWS/rest/dataflow/all/all/latest` → `502`,
`application/octet-stream`, 0 bytes, after 30.3 s. The data URL of the test row behaves the
same way. The 14 MB flow listing makes every cold query slow, since sdmx-dl fetches it before
each data request.

### Recommended actions

- [ ] Re-run the web-query row later to confirm whether the 502 is transient before changing anything.
- [x] Update `Sdmx21RiDriverTest.csv:11` `minFlowCount` 388 → 5000.
      Done in `d5276f0c0`.

### Open questions

- [ ] Is the 30 s gateway timeout hit only by the full flow listing (14 MB)? A lighter flow lookup
      (`dataflow/IT1/<id>/latest`) would avoid it, but that is a generic driver change.
