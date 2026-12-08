# STATCAN_CCEI — Statistics Canada, Canadian Centre for Energy Information

## Re-evaluation 2026-12-07

> Mode: standard — Reason: periodic audit of all `RI_SDMX21` sources (`Sdmx21RiDriver`)
> Code baseline: 558e7b470 — Probes run live on 2026-12-07

### Summary

The service is healthy: all features are honoured and the web-query row passes. New: the CLI
`list flows` command fails with `IOException: Field overflow`, because some flow descriptions are
very long HTML fragments that exceed the CSV writer's field limit. The catalog nearly doubled
(≥ 125 → 243 flows).

### Claims

| # | Claim | Origin (file:line) | Without | With | Verdict |
|---|-------|--------------------|---------|------|---------|
| 1 | Endpoint is `https://api.statcan.gc.ca/ccei-ccie/sdmx/rest` | `Sdmx21RiDriver.java:273` | — | 200 | ✅ unchanged |
| 2 | `detail` supported | `Sdmx21RiDriver.java:274` | full data | `serieskeysonly` → no obs | ✅ Still needed |
| 3 | `all` keyword, time range, `lastNObservations` | `Sdmx21RiDriver.java:455-460` | — | range → 5 obs, lastN → 1 | ✅ |
| 4 | `STC,DF_18100005,1.0 / A.10.2`: 3 dims, ≥ 54 obs | `Sdmx21RiDriverTest.csv:19` | — | 3 dims, 1 series, 55 obs | ✅ unchanged |

### Drift

| Item          | Before (source)                     | Now                 | Status    |
|---------------|-------------------------------------|---------------------|-----------|
| Flow count    | ≥ 125 (`Sdmx21RiDriverTest.csv:19`) | 243                 | changed   |
| Descriptions  | —                                   | HTML fragments (links, `<h3>`, `<ul>`), some very long | 🆕 changed |
| Monitor       | upptime `statcan_ccei`              | UP, uptime 99.7 %   | unchanged |
| Random sample | —                                   | not assessed        | —         |
| Open issues   | —                                   | none                | unchanged |

### Through sdmx-dl

| Source variant           | Web-query rows passing | Notes |
|--------------------------|------------------------|-------|
| `STATCAN_CCEI` (current) | 1/1                    | `list flows` exits 1 with `IOException: Field overflow` after printing part of the list |

### New findings

#### `list flows` → `IOException: Field overflow`

`java -jar sdmx-dl-cli-3.2.1-SNAPSHOT-bin.jar list flows STATCAN_CCEI --no-cache` prints part of
the CSV and then fails. The last printed description is an HTML fragment
(`<a href="https://www150.statcan.gc.ca/t1/tbl1/en/tv.action?pid=3610067801">…<h3>Related information</h3>…`).
The picocsv writer has a maximum field size. This is a CLI-side bug (generic, UKDS hits it too),
not a service issue.

### Recommended actions

- [x] Update `Sdmx21RiDriverTest.csv:19` `minFlowCount` 125 → 240.
      Done in `d5276f0c0`.
- [x] Open an issue: the CLI CSV output fails with `Field overflow` on long descriptions (raise the
      picocsv max field size in `sdmx-dl-cli`/`sdmx-dl-format-csv`).
      Done in `d5276f0c0`: fixed directly instead of opening an issue: picocsv `maxCharsPerField` raised to 1M in `CsvTable`, `SdmxPicocsvFormatter` and `SdmxPicocsvParser`, with an overflow fallback in the `CsvUtil` formatters.

### Open questions

- [ ] Should sdmx-dl strip HTML from descriptions?
