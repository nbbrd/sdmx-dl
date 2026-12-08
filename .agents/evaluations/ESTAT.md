# ESTAT — Eurostat

## Re-evaluation 2026-12-08

> Mode: standard. Reason: periodic audit of the `DIALECTS_ESTAT` driver (`EstatDialectDriver`).
> Code baseline: 65cac6bf0. Probes run live on 2026-12-08.

### Summary

ESTAT is healthy. All 4 web-query rows pass and 24/24 sampled flows answer correctly.

- Fix 5 (no trailing-wildcard expansion) is still needed: the plain `RI_SDMX21` driver fails with 400 on `TPS00001/A..`.
- Fix 3 (async delivery through a footer code 413) is not reproducible. Queries of up to 284 MB return synchronously, and no 413 footer was seen.
- The server honours `startPeriod`/`endPeriod` and `lastNObservations`, but these features are not declared. Caveat: a time range outside the data returns **400** instead of an empty result.
- 🆕 Very large `/all` responses come gzip-compressed without a `Content-Encoding` header. sdmx-dl then fails with an XML parse error.

### Claims

| # | Claim | Origin (file:line) | Without | With | Verdict |
|---|-------|--------------------|---------|------|---------|
| 1 | Endpoint is `https://ec.europa.eu/eurostat/api/dissemination/sdmx/2.1` | `EstatDialectDriver.java:96` | — | `dataflow/all/all/latest` → 200, 8 175 flows (38.5 MB), de/en/fr | ✅ unchanged |
| 2 | Trailing wildcards must not be expanded into codes (`@SdmxFix(id=5)`) | `EstatDialectDriver.java:204-212` | `ESTAT_RI` `TPS00001/A..` → the client expands the 2nd dimension into 180 codes → **400** `ThrowingStatusException` | `ESTAT` `A..` sent as is → 200, 51 series, 581 obs | ✅ Still needed |
| 3 | `all` keyword (`DATA_QUERY_ALL_KEYWORD`) | `EstatDialectDriver.java:201` | `TAI04/.` → 200, 38 series, 447 obs | `TAI04/all` → 200, same result | ✅ works (both forms accepted) |
| 4 | `detail` supported (`DATA_QUERY_DETAIL`) | `EstatDialectDriver.java:201` | — | `detail=serieskeysonly` and `nodata` → 0 obs; CLI `fetch keys` OK | ✅ unchanged |
| 5 | `DATA_QUERY_TIME_RANGE` **not** declared | `EstatDialectDriver.java:201` | Client-side filtering: the full series is downloaded | raw `startPeriod=2015&endPeriod=2019-12-31` (the format sdmx-dl sends) → 2015..2019; monthly `2024-01..2024-06` → 6 obs. **Out-of-range** (`1900..1910`, `startPeriod=2090`) → **400** `INVALID_QUERY_DIMENSION_VALUE … TIME_PERIOD` | 🆕 Under-declared, with a caveat |
| 6 | `DATA_QUERY_OBS_COUNT` **not** declared | `EstatDialectDriver.java:201` | Client-side filtering | raw `lastNObservations=1` / `firstNObservations=1` honoured | 🆕 Under-declared |
| 7 | Footer code 413 + URL → async polling, zip result (`@SdmxFix(id=3)`) | `EstatDialectDriver.java:248-end` | — | `NAMA_10_GDP/..B1GQ.` → 3.4 MB synchronous; `/all` up to 284 MB (`PRC_HICP_MANR`) synchronous; no footer in any body | ❓ Not reproducible |
| 8 | Other footer codes → `ThrowingStatusException` (fix 3) | `EstatDialectDriver.java:248-end` | — | Errors now use real HTTP statuses: bad code → 400, bad flow → 404 `ERR_NOT_FOUND_2` (SOAP `Fault` body, `application/xml`) | ❓ Not reproducible |
| 9 | `TEIBP051 / Q.PC_GDP.NSA.WRL_REST.BAL.CA.PT`: 7 dims, ≥ 12 obs | `EstatDialectDriverTest.csv:2` | — | 7 dims, 1 series, 12 obs | ✅ unchanged |
| 10 | `NAMA_10_GDP / ..B1GQ.`: 4 dims, ≥ 12 obs, "async delivery process" | `EstatDialectDriverTest.csv:3` | — | 4 dims, 1 379 series, 42 405 obs, synchronous | 🔄 passes, but the "async" label is outdated |
| 11 | `TAI04 / all`: 2 dims, ≥ 38 series, ≥ 400 obs | `EstatDialectDriverTest.csv:4` | — | 2 dims, 38 series, 447 obs | ✅ unchanged |
| 12 | `TPS00001 / A..`: 3 dims, ≥ 51 series, ≥ 500 obs | `EstatDialectDriverTest.csv:5` | — | 3 dims, 51 series, 581 obs | ✅ unchanged |

### Drift

| Item | Before (source) | Now | Status |
|------|-----------------|-----|--------|
| Flow count | ≥ 6 283 (`EstatDialectDriverTest.csv`) | 8 175, all agency `ESTAT`, including 547 `$DV_*` derived views | changed |
| Flow listing size and latency | — | 38.5 MB, ≈ 40 s per uncached CLI call | changed |
| Languages | de/en/fr (declaration) | de/en/fr | unchanged |
| Random sample (seed 20261208, 24 flows, 3–8 dims) | — | 24/24 HTTP 200 on keys only; dimension set of the payload = DSD for 24/24; CLI `fetch data` on the first key: 20/24 with obs, 4/24 return 1 series and 0 obs, because their obs only carry `OBS_FLAG=u` and no value | ✅ healthy |
| Derived-view flow `LFST_HHEREDCH$DV_1343` | — | CLI `fetch keys … all` → 864 keys; `fetch data` → 10 obs | ✅ |
| Error format | Footer codes in a 200 message (fix 3) | Real HTTP status codes with a SOAP `Fault` body | changed |
| Monitor | upptime `ESTAT` | UP; uptime 99.40 % overall, 96.84 % over the year; response time ≈ 25 s | unchanged |
| Open issues | — | #419 "Add support of SDMX error codes" (generic); none specific to ESTAT | unchanged |
| Duplicates | — | `CONNECTORS_EUROSTAT` (`EurostatDriver.java:41-120`) declares ESTAT, ESTAT_COMEXT, EC_DG_COMP, ECFIN, EMPL and GROW with the same endpoints | unchanged |
| Eurostat API documentation | — | The wiki requires a login | not assessed |

### Through sdmx-dl

| Source variant | Web-query rows passing | Notes |
|----------------|------------------------|-------|
| `ESTAT` (current) | 4/4 | data ≈ 70–120 s per call, mostly the flow listing |
| `ESTAT_RI` (`RI_SDMX21`, `detailSupported=true`) | 3/4 | `TPS00001/A..` → URL with 180 `+`-joined codes → `ThrowingStatusException: 400` (data and keys) |
| `ESTAT` `fetch data NAMA_10_A64 all` | ❌ | `XMLStreamException: ParseError at [1,1] Invalid byte 1 of 1-byte UTF-8 sequence` (gzip body, see below) |

### New findings

#### Gzip body without `Content-Encoding` on very large responses

`GET …/data/ESTAT,NAMA_10_A64,1.0/all` returns 200 with a **gzip** body (51.7 MB, magic `1f 8b`), plus these headers:

- `Content-Type: application/vnd.sdmx.genericdata+xml;version=2.1`
- `Content-Disposition: attachment; filename="estat_nama_10_a64.xml.gz"`
- no `Content-Encoding` header

Other `/all` queries return plain XML, even larger ones:

| Query | Size |
|-------|------|
| `NAMA_10_GDP` | 88 MB |
| `UNE_RT_M` | 57 MB |
| `DEMO_PJAN` | 59 MB |
| `PRC_HICP_MANR` | 284 MB |

The filtered query `NAMA_10_A64/A.CP_MEUR..B1G.BE` is plain XML too, so the trigger is server-side and probably related to the dataset size. sdmx-dl fails with `XMLStreamException: ParseError at [1,1]`. The ESTAT, ECFIN, EMPL and COMEXT responses also carry a `Content-Disposition` header, so the `.gz` file name is a usable signal.

#### Out-of-range time filters return 400

The following requests return `400 application/xml` `<S:Fault><faultcode>150</faultcode><faultstring>INVALID_QUERY_DIMENSION_VALUE: … TIME_PERIOD: >=1900-01-01 and <=1910-12-31.</faultstring>`:

- `…/data/ESTAT,TAI04,1.0/all/all?startPeriod=1900&endPeriod=1910`
- `…?startPeriod=2090`

The same happens on EC_DG_GROW and EC_DG_EMPL. Today this is harmless because `TIME_RANGE` is not declared: sdmx-dl filters on the client. Declaring the feature as is would turn an empty result into an error. Note also that the server excludes partially covered periods (`startPeriod=2015-06&endPeriod=2019-06-30` on annual data → 2016..2018).

#### Unknown codes return 400

`…/TPS00001,1.0/A.JAN.XX/all` → 400 `INVALID_QUERY_DIMENSION_VALUE: … GEO=XX`. sdmx-dl reports an error rather than an empty result. This is consistent with SDMX, so it is noted only.

#### Series key order in generic payloads

`SeriesKey/Value` elements are not in DSD order (`PRC_HICP_MANR`: payload `geo,unit,freq,coicop` vs DSD `freq,unit,coicop,geo`). sdmx-dl maps values by id (`XMLStreamGenericDataCursor.java:242`), so users are not affected.

### Recommended actions

- [x] Handle gzip bodies without `Content-Encoding`: sniff the magic number `1f 8b`, or the `.gz` file name in `Content-Disposition`, in the ESTAT driver (e.g. next to `AsyncDecoration`). Add a new `@SdmxFix` with the `NAMA_10_A64/all` example.
      Done (uncommitted): `@SdmxFix(id=6)` sniffs the magic number on every response. CLI `fetch data ESTAT NAMA_10_A64 all` → 9 068 318 rows.
- [x] Declare `DATA_QUERY_OBS_COUNT` (`EstatDialectDriver.java:201`). It is honoured on ESTAT, COMEXT and all live DGs.
      Done (uncommitted): `--last-n 1` now sends `lastNObservations=1`.
- [ ] Declare `DATA_QUERY_TIME_RANGE` **only** together with a mapping of 400 `INVALID_QUERY_DIMENSION_VALUE` on `TIME_PERIOD` to an empty result. Otherwise keep client-side filtering.
      Not done: `ThrowingStatusException` carries no body, so this 400 cannot be told apart from other 400 errors. Client-side filtering is kept.
- [x] Mark `@SdmxFix(id=3)` (async and footer codes) as not reproducible. Keep it for now (it is harmless: it only triggers on a footer), and update its `cause` text with the date.
      Done (uncommitted). Note: it only triggers on `application/vnd.sdmx.generic+xml`, which current responses (`genericdata+xml`) never use.
- [x] Update `EstatDialectDriverTest.csv:3`: details "async delivery process" → "large response (formerly async)".
      Done (uncommitted).
- [x] Raise `minFlowCount` for ESTAT rows 6 283 → 8 000 (`EstatDialectDriverTest.csv:2-5`).
      Done (uncommitted). The 9 web-query rows pass.

### Open questions

- [ ] Which size threshold triggers the gzip body? A client cannot opt out of it: `Accept-Encoding: identity` still returns `1f 8b` with the `.xml.gz` file name (checked 2026-12-08).
- [ ] Is `CONNECTORS_EUROSTAT` still worth keeping next to `DIALECTS_ESTAT`?
