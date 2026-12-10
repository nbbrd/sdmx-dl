# STATCAN — Statistics Canada (DIALECTS_STATCAN, WDS API)

## Re-evaluation 2026-12-10

> Mode: standard — Reason: periodic audit (first evaluation of this source)
> Code baseline: 511c28b49 — Probes run live on 2026-12-10

### Summary

The source is healthy at the transport level. The endpoint, flow list, download-link JSON,
zip layout, structure-specific 2.1 data and revision merging (#252) all still work, and the
web-query row passes. However, three content problems affect users silently or with
unclear errors:

- **All 527 census tables (`98*`, 6.4% of the catalog)** ship an SDMX zip that contains
  only the `_Structure.xml` file, so sdmx-dl returns an empty dataset without any error.
- **Some revision files rename a dimension** (`CON_<dim>`). One such file makes the whole
  table fail with `Invalid series key '1..1'` (1/17 data tables in the sample).
- **Listed tables can have no zip at all** (HTTP 404, reported as a bare
  `ThrowingStatusException: 404`).

The catalog grew from 5,924 to 8,276 cubes. Whole-table download means large tables are
costly: `14100421` is a 20 MB zip with 278 MB of XML and fails with `-Xmx512m`.

### Claims

| #  | Claim | Origin (file:line) | Without | With | Verdict |
|----|-------|--------------------|---------|------|---------|
| 1  | Endpoint is `https://www150.statcan.gc.ca/t1/wds/rest` | `StatCanDialectDriver.java:73` | — | `getAllCubesListLite`: 200 `application/json`, 5 MB | ✅ Still valid |
| 2  | Flows come from `getAllCubesListLite`, as `StatCan,DF_{pid},1.0` with en/fr titles | `:211-216`, `:466-473` | — | 8,276 cubes; CLI `list flows` 8,278 lines; `-l fr` gives French titles | ✅ Still valid |
| 3  | `getFullTableDownloadSDMX/{pid}` returns `{status, object}` with a zip URL | `:266-279`, `:411-425` | — | `{"status":"SUCCESS","object":"https://www150.statcan.gc.ca/n1/tbl/sdmx/10100001-SDMX.zip"}` | ✅ Still valid; `status` parsed but never checked |
| 4  | Zip = `{pid}_Structure.xml` + data files `{pid}_{rev}.xml` | `:486-528` | — | 17/20 sampled zips follow it; 2 have **no data file**; 1 is a 404 | 🔄 Changed (see findings 1 and 3) |
| 5  | Data is SDMX 2.1 structure-specific, parsed with `compactData21` | `:505-506` | — | 17/17 data roots are `message:StructureSpecificData` | ✅ Still valid |
| 6  | Revisions are merged by period, latest revision wins (#252) | `:510-526` | — | 4/17 data tables have several revisions (2, 3, 8 and 82 files) | ✅ Still needed; ❌ one bad revision breaks the whole table (finding 2) |
| 7  | Structure carries en/fr labels | `:497` (`struct21(langs)`) | — | `list dimensions -l fr` gives `Géographie` and French dimension labels | ✅ Still valid |
| 8  | All `Feature`s, applied client-side on the full table | `:183` | — | Correct results; cost is the whole-table download (claim 11) | ✅ Still valid (by design) |
| 9  | `cacheDataTtl` = 1 h | `:75-77` | — | Not measurable live; tables are refreshed daily at most | ✅ Reasonable |
| 10 | Flow validator `StatCan\|all`, `DF_\d+`, `1.0\|latest` | `:448-462` | — | All 8,276 productIds have 8 digits; WDS answers `abc` with 406 `{"message":"ProductId value must be 8 numbers long ..."}` | ✅ Still valid |
| 11 | Whole table is loaded in memory (no fail-fast, see #1430) | `:221-231` | — | `DF_14100421`: 20 MB zip, 278 MB XML, 11,880 series; 22 s with the default heap, **OOM with `-Xmx512m`** | 🔄 Changed (tables are bigger) |
| 12 | Web query `STATCAN,DF_10100001,1.1,5924,2,1,4` | `StatCanDialectDriverTest.csv:2` | — | 1/1 passes; flow count 8,276; 2 dims; 1 series; 5 obs | ✅ Holds (`minFlowCount` outdated) |
| 13 | Monitor `upptime:/nbbrd/sdmx-upptime/STATCAN` | `:78-79` | — | `up`, 99.41% (month 95.76%), 3,732 ms; CLI health `OK` | ✅ Still valid |
| 14 | Website `https://www150.statcan.gc.ca/n1/en/type/data?MM=1` | `:74` | — | 403 for curl, also with a browser user agent (bot protection) | ❓ Not assessed |

### Drift

| Item | Before (source) | Now | Status |
|------|-----------------|-----|--------|
| Flow count | 5,924 (`StatCanDialectDriverTest.csv`) | 8,276 (3,193 `archived=1`, 5,083 `archived=2`) | changed |
| Census tables (`98*`) | — | 527, all `archived=2`; 17/17 sampled (seed 20261210 + seed 42) are structure-only | broken |
| Random sample (seed 20261210, 20 cubes) | — (first evaluation) | 16/20 OK through the CLI; 2 structure-only (`98100014`, `98100243`), 1 zip 404 (`98100656`), 1 parse error (`16100044`) | new baseline |
| Multi-revision tables | #252 | 4/17 (`10100172`: 2, `34100176`: 2, `32100029`: 8, `16100044`: 82) | unchanged |
| Largest sampled table | — | `14100421`: zip 20 MB, XML 278 MB | new baseline |
| Endpoint, sibling APIs | WDS REST | unchanged; the WDS SDMX API (`/t1/wds/sdmx/statcan/rest`, #274) still has no `dataflow`/`datastructure` (404) and rejects `all` (400 `{"message":"Syntax error"}`) | unchanged |
| Monitor health | — | up, 99.41% | unchanged |
| `sources.csv` | `docs/assets/sources.csv:28` | matches the declaration | unchanged |

### Through sdmx-dl

| Source variant | Web-query rows passing | Notes |
|----------------|------------------------|-------|
| `STATCAN` (current) | 1/1 | `mvn test -Pyolo,webQueries -Dtest=StatCanDialectDriverTest*` |

No `RI_SDMX21` variant is possible: WDS is not an SDMX REST service, and the WDS SDMX API
cannot list flows or structures (see #274).

CLI runs (`--no-cache`):

| Command | Result |
|---------|--------|
| `check health STATCAN --checks monitor,access` | `OK, UP, 0.9941`, accessible in 335 ms |
| `list dimensions STATCAN DF_10100001` | `Geography`, `Federal_public_sector_employment` |
| `fetch keys/data STATCAN DF_10100001 1.1` | 1 series, 5 obs |
| `fetch keys STATCAN DF_32100029 all` | 1,464 rows of data, 8 revisions merged |
| `fetch keys STATCAN DF_98100014 all` | header only, exit 0 (**silent empty**) |
| `fetch keys STATCAN DF_98100656 all` | `ThrowingStatusException: 404` |
| `fetch keys STATCAN DF_99999999 all` (not in catalog) | `ThrowingStatusException: 404` |
| `fetch keys STATCAN DF_16100044 all` | `IOException: Invalid series key '1..1'` |
| `fetch keys STATCAN DF_14100421 all` | 11,880 series in 22 s; `OutOfMemoryError` with `-Xmx512m` |

### New findings

#### 1. 🆕 Census tables (`98*`) have no data in their SDMX zip → silent empty result

`GET https://www150.statcan.gc.ca/n1/tbl/sdmx/98100014-SDMX.zip` returns 200. The zip
contains only `98100014_Structure.xml` (3.8 MB). The same holds for all 17 sampled `98*`
tables. The catalog lists 527 of them (6.4%).

`parseData` finds no data entry and `fetch data` returns zero rows with exit code 0. The
CSV download still works (`getFullTableDownloadCSV/98100014/en` →
`{"status":"SUCCESS","object":"https://www150.statcan.gc.ca/n1/tbl/csv/98100014-eng.zip"}`).
Census profile data is also available through the separate `STATCAN_CENSUS` source (#1056).

#### 2. ❌ A revision file can rename a dimension (`CON_` prefix) → the whole table fails

In `16100044-SDMX.zip`, revisions `_59.xml` and `_60.xml` (out of 82) use
`CON_Production__sales_and_inventories_activities="1"` instead of the DSD dimension id
`Production__sales_and_inventories_activities`. The other 80 files and the DSD use the
plain id.

`XMLStreamCompactDataCursor` treats the unknown attribute as a series attribute, so the
key is incomplete:

```
java.io.IOException: Invalid series key '1..1'
	at internal.sdmxdl.format.xml.XMLStreamCompactDataCursor.getSeriesKey(XMLStreamCompactDataCursor.java:99)
	at sdmxdl.provider.dialects.drivers.StatCanDialectDriver$Converter.parseData(StatCanDialectDriver.java:514)
```

This was found by parsing each revision on its own with the DSD. It affects 1/17 data
tables in the sample. Options:
- skip, with a log entry, the revision files that cannot be parsed;
- or map `CON_<dimId>` to `<dimId>`.

Either way, a single bad revision should not make the table unreadable.

#### 3. 🆕 The `status` field is ignored and a missing zip is an opaque 404

- `98100656` is listed in the catalog. WDS answers `SUCCESS` with a zip URL, but the zip
  is `404 Not Found` (Apache HTML).
- The same happens for an unknown pid (`99999999`), because `getData` does not check the
  flow against the catalog (only `getMeta` does, `:134`).
- The CLI prints `ThrowingStatusException: 404`, without the URL or the product id. The
  zip download (`:282-295`) does not wrap the exception in `HttpStatusException`, unlike
  `ping` (`:245-246`).
- `FullTableDownloadSDMX.status` is never compared with `SUCCESS`.

#### 4. 🆕 Temp zip leaks when parsing fails

`getStructAndData` (`:221-231`) deletes the temp file only after a successful
`toSdmxRepository`. Each failure (finding 2, a corrupt zip, an OOM) leaves a
`fullTable*.zip` in the temp directory. Use `try/finally`.

#### 5. 🔄 Large tables

`14100421` (archived=2, monthly) is 278 MB of XML. Because the whole repository is built
in memory, it fails with a 512 MB heap. #1430 (fail fast on huge flows) does not cover this
driver. Server-side subsetting exists only in the WDS SDMX API (keys required, no `all`)
or in the WDS coordinate/vector endpoints.

### Recommended actions

- [x] Update `StatCanDialectDriverTest.csv` (`minFlowCount` 5924 → 8000)
- [x] Make one bad revision file non-fatal in `Converter.parseData` (skip it with a log entry, or map `CON_<dimId>` to `<dimId>`). Add a unit test with a fixture derived from `16100044` revisions 58–60
  - Done both: `@SdmxFix(id=1)` `fixPrefixedDimensions` reparses a failing revision with `CON_<dimId>` dimension ids (keeps the 2024-02 and 2024-03 observations), and any revision still unreadable is skipped with a `Skipping unreadable revision …` event. Fixture `statcan-16100044.zip`; `DF_16100044` now returns its 40 series
- [x] Throw a clear error when a zip has no data entry (e.g. "STATCAN provides no SDMX data for table 98100014; use the CSV download or `STATCAN_CENSUS`") instead of returning an empty dataset
  - The repository keeps the structure (so `list dimensions` still works) and `getData` throws `STATCAN provides no SDMX data for table 98100014: its archive only contains the data structure`
- [x] Check `FullTableDownloadSDMX.status` against `SUCCESS`, and wrap `ThrowingStatusException` of the zip download in `HttpStatusException` with the URL
  - `DF_98100656` → `HTTP 404 on 'https://www150.statcan.gc.ca/n1/tbl/sdmx/98100656-SDMX.zip'`
- [x] Validate the flow against the catalog in `getData`/`getDataStream`, as `getMeta` does
  - `DF_99999999` → `Missing flow 'all,DF_99999999,latest' from 'DIALECTS_STATCAN:STATCAN'`
- [x] Delete the temp zip in a `finally` block in `getStructAndData` (also on a failed copy)

### Open questions

- [ ] Should census tables (`98*`) be excluded from `getFlows`, since they never have SDMX data, or fetched through `getFullTableDownloadCSV`?
- [ ] Should large tables be served through the WDS SDMX API (#274) for data queries with a key, keeping WDS for flows and structures? Its responses are labelled `structurespecificdata` but contain `message:GenericData`.
- [ ] Should a size limit / fail-fast (#1430) apply to the whole-table download?
- [ ] Should archived cubes (`archived=1`, 3,193) be flagged, e.g. in the flow description? They are still downloadable.
- [ ] Website check: not assessed (403 bot protection for non-browser clients).
