# STATEC — Institut national de la statistique et des études économiques (Luxembourg)

## Re-evaluation 2026-12-07

> Mode: standard — Reason: periodic audit of all `RI_SDMX21` sources (`Sdmx21RiDriver`)
> Code baseline: 558e7b470 — Probes run live on 2026-12-07

### Summary

Healthy, and the web-query row passes (19 obs). Quirk: `lastNObservations=1` returns the last
*period* even when it has no value (2024 is empty), so sdmx-dl `--last-n 1` yields 0 obs. The
catalog grew from ≥ 652 to 907 flows.

### Claims

| # | Claim | Origin (file:line) | Without | With | Verdict |
|---|-------|--------------------|---------|------|---------|
| 1 | Endpoint is `https://lustat.statec.lu/rest` | `Sdmx21RiDriver.java:316` | — | 200 | ✅ unchanged |
| 2 | `detail` supported | `Sdmx21RiDriver.java:317` | full data | `serieskeysonly` → no obs | ✅ Still needed |
| 3 | `all` keyword, time range | `Sdmx21RiDriver.java:457`, `:459` | — | key `all` → 16 series; range 2015–2019 → 5 obs | ✅ |
| 4 | `lastNObservations` supported | `Sdmx21RiDriver.java:460` | — | `lastNObservations=1` → period 2024 with no `OBS_VALUE` | 🆕 New quirk |
| 5 | `DF_D8103 / A03.SL03.A`: 3 dims, ≥ 16 obs | `Sdmx21RiDriverTest.csv:22` | — | 3 dims, 1 series, 19 obs | ✅ unchanged |

### Drift

| Item          | Before (source)                     | Now                 | Status    |
|---------------|-------------------------------------|---------------------|-----------|
| Flow count    | ≥ 652 (`Sdmx21RiDriverTest.csv:22`) | 907                 | changed   |
| Monitor       | upptime `statec`                    | UP, uptime 86.8 %; flow listing 7–10 s | unchanged |
| Random sample | —                                   | not assessed        | —         |
| Open issues   | —                                   | none                | unchanged |

### Through sdmx-dl

| Source variant     | Web-query rows passing | Notes |
|--------------------|------------------------|-------|
| `STATEC` (current) | 1/1                    | `--last-n 1` → 0 series, 0 obs |

### New findings

#### `lastNObservations` counts empty observations

`GET https://lustat.statec.lu/rest/data/LU1,DF_D8103,1.0/A03.SL03.A/all?lastNObservations=1` →
200 with one observation, `TIME_PERIOD=2024` and no value. The full series has 20 periods
(2005–2024) but only 19 values. sdmx-dl drops the empty obs, so the user gets nothing instead of
the 2023 value. This follows the SDMX spec (lastN counts periods), so it is a data quirk, but it is
surprising for users.

### Recommended actions

- [x] Update `Sdmx21RiDriverTest.csv:22` `minFlowCount` 652 → 900.
      Done in `d5276f0c0`.

### Open questions

- [ ] Should sdmx-dl document that `--last-n` counts periods, including empty ones?
