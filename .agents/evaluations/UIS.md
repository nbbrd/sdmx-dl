# UIS — Unesco Institute for Statistics (`DIALECTS_UIS`)

## Re-evaluation 2026-12-10

> Mode: standard — Reason: periodic audit (first evaluation of the JSON API driver introduced by #901)
> Code baseline: 297a431eb — Probes run live on 2026-12-10

### Summary

UIS is healthy. A seeded sample of 20 indicators matched the advertised record counts exactly (20/20), and the web-query row passes. The driver has no `@SdmxFix`.

Two real problems:
- **The upptime monitor is a false positive.** It still probes the retired SDMX URL `http://data.uis.unesco.org/RestSDMX/sdmx.ashx/GetDataStructure/ALL`, which now redirects to the data browser's HTML home page (200). It reports "up" whatever the state of the API.
- **The web-query check is too weak.** `minFlowCount` is 1, while the catalog has 5,556 indicators.

Minor gaps:
- The API's `hints` are ignored, so an unknown indicator or geo unit gives a silent empty result. The CLI is protected by flow validation.
- There are no unit fixtures for the JSON parsing.

### Claims

| # | Claim | Origin (file:line) | Without | With | Verdict |
|---|-------|--------------------|---------|------|---------|
| 1 | Endpoint is `https://api.uis.unesco.org` (UIS Data API 1.0.3) | `UisDialectDriver.java:80` | — | `versions/default` 200 JSON (version `20261207-ffe9f8e4`) | ✅ Unchanged |
| 2 | Flows come from `api/public/definitions/indicators` | `UisDialectDriver.java:197` | — | 200, 2.1 MB, 5,556 indicators, unique codes matching `[A-Za-z0-9_.-]+` | ✅ Unchanged |
| 3 | A single `GEO_UNIT` dimension, codelist from `definitions/geounits` | `UisDialectDriver.java:490` | — | 200, 467 geo units (241 NATIONAL, 226 REGIONAL). Every geo unit in the `CR.1` data is in the codelist (0 missing) | ✅ Unchanged |
| 4 | Regional geo ids are usable as keys | `Converter.toStructure` | — | Ids contain spaces, `:`, `,` (20 ids) and `/` (1 id), but no `.` or `+`. CLI `fetch data UIS CR.1 "GPE: Low income WB FY27, August 2026"` works | ✅ OK |
| 5 | Data comes from `data/indicators?indicator=X` (all geo units, all years), filtered on the client | `UisDialectDriver.java:226` | `&geoUnit=FRA` 200, 1.6 KB | Full download 200, 360 KB (2,958 records) | ✅ Works (design choice, see Open questions) |
| 6 | Only `DATA_QUERY_ALL_KEYWORD` is supported | `UisDialectDriver.java:157` | Server supports repeated `geoUnit`, `geoUnitType`, `start`/`end` (years) | — | ➖ Under-declared on purpose: one download per indicator is cached |
| 7 | `null` value becomes NaN; `magnitude`/`qualifier` are obs attributes | `Converter.toDataSet` | — | `CR.1`: 0 null values, 1 magnitude, 0 qualifier, 0 duplicate (geo, year) | ✅ OK |
| 8 | Response `hints` can be ignored | `IndicatorDataResponse.deserialize` | — | Unknown indicator: 200 `{"hints":[{"code":"UIS::HINT::001","message":"The indicator could not be found, NOPE_XYZ"}],"records":[]}`. Unknown geo unit: 200 `UIS::HINT::003 "The geoUnit could not be found, …"` | 🆕 Silent empty (see New findings) |
| 9 | Web-query row `UIS,CR.1,FRA,1,1,1,1` | `UisDialectDriverTest.csv` | — | 5,556 flows, 1 dim, 1 series, 16 obs | 🔄 Passes, but `minFlowCount` 1 is meaningless |
| 10 | Monitor `upptime:/nbbrd/sdmx-upptime/UIS` | `UisDialectDriver.java:82` | — | Upptime probes `http://data.uis.unesco.org/RestSDMX/sdmx.ashx/GetDataStructure/ALL`, which redirects to `https://databrowser.uis.unesco.org/` (200 text/html) | ❌ Monitors the retired SDMX service |

### Drift

| Item | Before (source) | Now | Status |
|------|-----------------|-----|--------|
| Flow count | 1 (`UisDialectDriverTest.csv`) | 5,556 (EDUCATION 5,225, STI 266, DEMOGRAPHIC_SOCIOECONOMIC 35, CULTURE 30) | changed |
| Geo units | — | 467 (241 national, 226 regional) | new baseline |
| Largest indicator | — | 24,057 records (API cap: 100,000 per query, then 400) | OK |
| Random sample (seed 20261210, 20 indicators) | — | 20/20: CLI obs count = `dataAvailability.totalRecordCount` for every indicator, 3–5 s each | new baseline |
| Languages | `en,fr` (`sources.csv:34`) | API is English only: `Accept-Language: fr`/`es` returns a byte-identical body, and there is no language parameter. The column lists the languages of the source names, not API support | unchanged |
| Rate limiting | — | None ("There is currently no rate limiting in place") | OK |
| Monitor | upptime `uis` 99.64% up | Checks the wrong URL (claim 10). The live access check is OK (522 ms) | broken |
| Website | `https://databrowser.uis.unesco.org` | 200 | unchanged |
| Open issues | — | None. #901 (move to the JSON API) and #1430 are closed | unchanged |

### Through sdmx-dl

| Source variant | Web-query rows passing | Notes |
|----------------|------------------------|-------|
| `UIS` (current) | 1/1 | `mvn test -Pyolo,webQueries -Dtest=UisDialectDriverTest*` passes |

CLI results:
- `check health`: OK.
- `list flows`: 5,556.
- `list dimensions UIS CR.1`: `GEO_UNIT`.
- `list codes`: 467.
- `fetch data UIS CR.1 FRA`: 16 obs.
- `fetch data UIS CR.1 FRA+BEL`: 17 obs.
- `fetch keys UIS CR.1 all`: 215 keys.
- `fetch data UIS NOPE_XYZ all`: `ResourceNotFoundException: Missing flow 'all,NOPE_XYZ,latest'`, exit 1.

The `-v` log shows one `definitions/indicators` request followed by the full-indicator data request.

There is no other driver to compare with: the RI driver cannot talk to this JSON API.

### New findings

#### Monitor checks a retired URL (false positive)

The upptime entry `UIS` in `nbbrd/sdmx-upptime` still targets the SDMX service that was removed in #901:

```
GET http://data.uis.unesco.org/RestSDMX/sdmx.ashx/GetDataStructure/ALL
→ redirect → 200 text/html https://databrowser.uis.unesco.org/ (112 KB Next.js page)
```

The monitor reports "up" as long as the website is up, whatever the state of `api.uis.unesco.org`. The ping that the driver uses is `https://api.uis.unesco.org/api/public/versions/default`.

#### Hints are ignored (silent empty result)

```
GET https://api.uis.unesco.org/api/public/data/indicators?indicator=NOPE_XYZ
→ 200 {"hints":[{"code":"UIS::HINT::001","message":"The indicator could not be found, NOPE_XYZ"}],"records":[],"indicatorMetadata":[]}
```

`IndicatorDataResponse.deserialize` only reads `records`, so this becomes an empty dataset.

Through the CLI, the flow is validated against the indicator list first, so users get `Missing flow`. Two cases are not covered:
- `UisConnection.getData`/`getDataStream` do not validate the flow (only `getMeta` does). A direct API caller still gets an empty result.
- An indicator removed after the indicator list was cached (meta TTL) also gives an empty result.

#### No unit fixtures

`UisDialectDriverTest` only has compliance, properties and web-query tests. `Indicator`, `GeoUnit`, `IndicatorDataResponse` and `Converter` have no offline test. Null value, magnitude/qualifier and hints are not covered.

### Recommended actions

- [x] Update `UisDialectDriverTest.csv`: `minFlowCount` 1 → 5000 (5,556 now). Optionally `minObsCount` 1 → 10 (`CR.1`/`FRA` has 16). — Done (both); web query passes.
- [ ] Fix the `UIS` monitor in `nbbrd/sdmx-upptime`: point it to `https://api.uis.unesco.org/api/public/versions/default` instead of the retired `http://data.uis.unesco.org/RestSDMX/...` (external repository). — Pending, outside this repository.
- [x] Parse `hints` in `IndicatorDataResponse`. Throw an `IOException` carrying the hint message when `records` is empty and a hint is present (e.g. `UIS::HINT::001` indicator not found), instead of returning an empty dataset. — Done: `getRecordsOrThrow` throws `UIS provides no data for indicator '<code>': <code>: <message>`.
- [x] Add offline unit tests with small JSON fixtures: indicators, geo units, data with null value / magnitude / qualifier, and the hint response. — Done: `testFlows`, `testStructure`, `testData`, `testDataHint` with `uis-*.json` fixtures.

### Open questions

- [ ] Server-side filtering: should the driver send `geoUnit` (repeated, for `+` keys) and `start`/`end` (years) instead of always downloading the whole indicator? The current design downloads at most ~24k records per indicator and caches them, so later key queries are free. Server-side filtering would only help one-off queries.
- [ ] Versioning: definitions and data are read from the *default* version without pinning it. On a publication day, the indicator list and the data may come from different versions. Should the driver read `versions/default` once and pass `version=` to every request? The API documentation recommends this for caching.
- [ ] Should flows get a description from `theme`, `lastDataUpdate` or `dataAvailability.timeLine` (all parsed or available, none exposed)?
