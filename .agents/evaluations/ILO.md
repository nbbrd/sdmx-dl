# ILO — International Labour Organization

## Re-evaluation 2026-12-07

> Mode: standard — Reason: periodic audit of all `RI_SDMX21` sources (`Sdmx21RiDriver`)
> Code baseline: 558e7b470 — Probes run live on 2026-12-07

### Summary

Works, and the web-query row passes, but `detailSupported=true` is no longer accurate: the server
ignores `detail=serieskeysonly` and returns observations. sdmx-dl still produces correct keys,
but downloads full data for key listings. The catalog more than doubled (≥ 522 → 1221 flows).

### Claims

| # | Claim | Origin (file:line) | Without | With | Verdict |
|---|-------|--------------------|---------|------|---------|
| 1 | Endpoint is `https://sdmx.ilo.org/rest/` (with trailing `/`) | `Sdmx21RiDriver.java:126` | — | 200; sdmx-dl normalises it (`…/rest/dataflow/…`, no `//`) | ✅ unchanged |
| 2 | `detail` supported | `Sdmx21RiDriver.java:127`, `:455-460` | — | `serieskeysonly` → obs returned (same size as `dataonly`); key `all` + `serieskeysonly` → 49,917 obs | 🔄 Changed — not honoured |
| 3 | `all` keyword accepted | `Sdmx21RiDriver.java:457` | — | 200 | ✅ |
| 4 | Time range supported | `Sdmx21RiDriver.java:459` | — | honoured (2015–2019 → 0 obs because the series ends in 2011) | ✅ |
| 5 | `lastNObservations` supported | `Sdmx21RiDriver.java:460` | — | 1 obs | ✅ |
| 6 | `DF_SDG_0852_SEX_AGE_RT / ABW.A…`: 5 dims, ≥ 5 obs | `Sdmx21RiDriverTest.csv:8` | — | 5 dims, 1 series, 5 obs | ✅ unchanged |

### Drift

| Item          | Before (source)                    | Now          | Status    |
|---------------|------------------------------------|--------------|-----------|
| Flow count    | ≥ 522 (`Sdmx21RiDriverTest.csv:8`) | 1221         | changed   |
| Monitor       | upptime `ilo`                      | UP           | unchanged |
| Random sample | —                                  | not assessed | —         |
| Open issues   | —                                  | none         | unchanged |

### Through sdmx-dl

| Source variant  | Web-query rows passing | Notes |
|-----------------|------------------------|-------|
| `ILO` (current) | 1/1                    | `fetch keys` correct (1 key) despite the obs in the payload; health OK |

### New findings

#### `detail=serieskeysonly` ignored

`GET https://sdmx.ilo.org/rest/data/ILO%2CDF_SDG_0852_SEX_AGE_RT%2C1.0/<key>/all?detail=serieskeysonly`
→ 200 with observations. Key `all` + `serieskeysonly` returned 49,917 observations. Unsetting
`detailSupported` would give the same download size, so the property is harmless but misleading.

### Recommended actions

- [x] Update `Sdmx21RiDriverTest.csv:8` `minFlowCount` 522 → 1200.
      Done in `d5276f0c0`.
- [ ] Decide whether to keep `detailSupported=true` (harmless, and future-proof if ILO fixes it) or
      remove it; add a comment either way.

### Open questions

- [ ] Is ILO's `detail` handling a regression that should be reported upstream?
