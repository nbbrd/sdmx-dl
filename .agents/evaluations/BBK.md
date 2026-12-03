# BBK — Deutsche Bundesbank

## Re-evaluation 2026-12-03

> Mode: standard — Reason: skill trial (first `reevaluate-source` run beyond INSEE)
> Code baseline: `0f917687` — Probes run live on 2026-12-03

### Summary

BBK is healthy. The monitor is UP, and the web-query row passes with 2 series and 826 obs.
All six `@SdmxFix` workarounds are still needed, and the plain `RI_SDMX21` driver fails on
the very first request. There are three new findings:
- On flows with 2 dimensions, an all-wildcard key `.` gets HTTP 400 from the server, so
  `fetch keys BBK BBBK3 all` fails.
- The server supports `startPeriod`/`endPeriod` and `lastNObservations`/`firstNObservations`,
  but the driver doesn't declare them, so all observations are downloaded and then filtered.
- The catalog grew from 49 to 94 flows.

### Claims

| # | Claim | Origin (file:line) | Without | With | Verdict |
|---|-------|--------------------|---------|------|---------|
| 1 | Endpoint is `https://api.statistiken.bundesbank.de/rest` | `BbkDialectDriver.java:70`, `docs/assets/sources.csv` | — | `metadata/dataflow/BBK` → 200 | ✅ unchanged (declaration and docs match) |
| 2 | Metadata uses the custom path `metadata/<resource>/BBK[/id]`, with no version segment | `@SdmxFix(id=1)` `:122` | `dataflow/all/all/latest` → 404 "Unknown path"; adding a version segment → 404 | 200 | ✅ Still needed |
| 3 | `all` is not accepted as agency id | `@SdmxFix(id=2)` `:114` | `metadata/dataflow/all` → 404 | `metadata/dataflow/BBK` → 200 | ✅ Still needed |
| 4 | `all` is not accepted as resource id | `@SdmxFix(id=3)` `:117` | `metadata/dataflow/BBK/all` → 404 | `metadata/dataflow/BBK` → 200 | ✅ Still needed |
| 5 | Data path is `data/<flowId>/<key>`, with no agency, version or providerRef | `@SdmxFix(id=4)` `:135` | `data/BBK,BBEX3,1.0/…`, `data/BBK,BBEX3/…` (raw or `%2C`), `…/<key>/all` → 404 | `data/BBEX3/<key>` → 200 | ✅ Still needed |
| 6 | `detail=serieskeyonly` (server typo) | `@SdmxFix(id=5)` `:145` | `serieskeysonly` → 400 "Value 'serieskeysonly' is not allowed for parameter 'detail'" | 200 | ✅ Still needed |
| 7 | Data key `all` is not supported (no `DATA_QUERY_ALL_KEYWORD`) | `@SdmxFix(id=6)` `:102` | key `all` → 404 | all-dots key → 200 for flows with ≥ 4 dims | 🔄 Changed: for 2–3 dims, the all-dots key is a 400 (see N1) |
| 8 | `DATA_QUERY_DETAIL` is declared | `:103` | — | `serieskeyonly`, `dataonly`, `nodata`, `full` → 200 | ✅ unchanged |
| 9 | `DATA_QUERY_TIME_RANGE` not declared | `:103` (RI declares it) | `startPeriod`/`endPeriod` → 200, 13 KB vs 285 KB unfiltered | — | 🆕 Under-declared (N2) |
| 10 | `DATA_QUERY_OBS_COUNT` not declared | `:103` (RI declares it) | `lastNObservations=1`, `firstNObservations=1` → 200, filtered on the server | — | 🆕 Under-declared (N2) |
| 11 | Default media types and parsers (`Sdmx21RestParsers.DEFAULT`) | `:98` | structure-specific Accept → 406 | default Accept → generic data | ✅ unchanged; server only serves generic data and SDMX-CSV |
| 12 | `BBEX3/M.ISK.EUR+USD.CA.AC.A01`: ≥ 49 flows, 6 dims, ≥ 2 series, ≥ 694 obs | `BbkDialectDriverTest.csv` | — | CLI: 94 flows, 6 dims, 2 series, 826 obs | ✅ holds (`minFlowCount` stale) |

### Drift

| Item | Before (source) | Now | Status |
|------|-----------------|-----|--------|
| Flow count | 49 (`BbkDialectDriverTest.csv`) | 94, all `BBK` 1.0, 84 distinct DSDs | changed |
| Descriptions | — | 0 out of 94 | — |
| English names | — | 92/94; `BBBP2` and `BBKRT` have German names only (CLI shows `Gewinn- und Verlustrechnung`) | — |
| Languages | en, de | `Accept-Language` ignored; both languages are inlined in every response | unchanged |
| Random sample (seed 42, 25 flows + `BBEX3`) | none (first evaluation) | 19/26 served data with the dims-only all-dots key, key size = dim count, dim names match, no error body behind a 200. Failures: 4 × 400 (N1), `BBBPS` empty (N3), `BBFBOPV` slow 404 (N4) | baseline |
| Monitor (Upptime) | — | up, 200, 1208 ms (2026-12-02); `check health`: OK, uptime 93.4 %, 1241 ms avg | unchanged |
| Monitor website `…/sdmx-upptime/history/bbk` | — | 404 when fetched directly (possibly client-side routing, not verified) | unknown |
| Open issues | — | not assessed (GitHub search unavailable in this run) | — |
| Duplicate `CONNECTORS_BBK` | — | same endpoint, also declares source id `BBK` (rank `WRAPPED`, so the dialect wins); not bundled in the CLI | unchanged |

### Through sdmx-dl

CLI `3.2.1-SNAPSHOT`, `--no-cache -v`:

| Source variant | Web-query rows passing | Notes |
|----------------|------------------------|-------|
| `BBK` (`DIALECTS_BBK`) | 1/1 | sends `data/BBEX3/M.ISK.EUR%2BUSD.CA.AC.A01` and `?detail=serieskeyonly` for keys |
| `BBK_RI` (`RI_SDMX21`) | 0/1 | `dataflow/all/all/latest` → 404; `list flows` silently prints 0 rows with exit 0 |
| `BBK_CONN` (`CONNECTORS_BBK`) | not assessed | "Failed to find a suitable driver": the connectors module is not in the CLI jar |

Other CLI checks:
- `--last-n 1` returns the right 2 rows, but the URL has no `lastNObservations`, which confirms
  client-side filtering (N2).
- `fetch keys BBK BBSDP all` sends `.BG01+…+GZBKB.` and returns 72 keys.
- `fetch keys BBK BBBK3 all` sends `BBBK3/.` and fails (N1).

### New findings

#### N1 — All-wildcard key on 2–3 dimension flows → HTTP 400

On a flow with 2 dimensions, the all-wildcard key is `.`, and with 3 dimensions it is `..`.
Both are rejected by the server's Spring layer, which treats them as dot segments in the path:

```
GET /rest/data/BBBK3/.?detail=serieskeyonly   → 400
{"timestamp":…,"status":400,"error":"Bad Request","path":"/rest/data/BBBK3/."}
```

- `%2E` → 400.
- `data/BBBK3/` → 404, and `data/BBBK3/all` → 404.
- `data/BBBK3` with **no key segment** → 200 with all the data (161 MB).

In the sample, `BBBK3`, `BBBK8` and `BBAF4` (2 dims) and `BBSDP` (3 dims) were affected at the
raw HTTP level.

Through sdmx-dl, the 3-dimension case is already handled generically by
`RestConnection.fixTrailingWildcards` (#1312), which expands one of the two trailing wildcards.
That is why `BBSDP` sends `.BG01+…+GZBKB.` and works. The rewrite is guarded by `size > 2`, so
2-dimension flows still send `.`: `fetch keys BBK BBBK3 all` exits 1 with
`ThrowingStatusException: 400`. It also leaves the key unchanged when both trailing dimensions
have no codelist.

Omitting the key ignores `detail`. `data/BBBK3?detail=serieskeyonly` → 200 with full data:
99,573 `ObsValue`s in the first 20 MB, where the keyed request returns keys only.

So omitting the key segment in `BbkQueries` (fix 4/6 area) fixes `fetch data` but not
`fetch keys`/`list` on these flows. For keys, the only workable shapes are enumerated keys,
e.g. building the key from the codelists as `M.`/`A.` style. One dimension of `BBK_BSBBK1`
has no codelist, so that is only a partial option.

#### N2 — `TIME_RANGE` and `OBS_COUNT` are supported but not declared

These all return 200 and are filtered on the server:
- `startPeriod`/`endPeriod`: 13 KB instead of 285 KB for the test key;
- `lastNObservations=1` and `firstNObservations=1`.

Because `BBK_FEATURES` contains only `DATA_QUERY_DETAIL`, `RestConnection` drops these
parameters, so the full history is downloaded and filtered locally.

#### N3 — `BBBPS` is empty, and its DSD inlines an empty codelist

- Every data request returns 404 `{"status":404,"title":"Der HTTP-Status 404 wird zurückgegeben, wenn es keine auf die Anfrage passenden Ergebnisse gibt."}`. This includes `serieskeyonly` and the request with no key.
- `CL_BBK_BSPL_IFRS_ITEM` is inlined with no codes, and it is also empty when fetched alone (0 codes).
- sdmx-dl returns 0 keys with exit 0, which is correct for "no matching results". This is
  catalog noise, not a driver bug.

#### N4 — `BBFBOPV` gives a slow 404 on the all-dots key

- The all-dots key with `serieskeyonly` → 404 after about 47 s.
- The same request with a frequency → 200: `A` takes 26 s (5 MB), `Q` 1 s, `M` 76 s (13 MB).
- With no key, the response streams immediately with 200.

So the 404 is most likely a server-side timeout reported as "no results", and sdmx-dl would
show it as an empty result. This was not reproduced through the CLI.

### Recommended actions

- [ ] Declare `DATA_QUERY_TIME_RANGE` and `DATA_QUERY_OBS_COUNT` in `BBK_FEATURES` (N2)
- [ ] Extend `RestConnection.fixTrailingWildcards` (#1312) to 2-dimension keys (`size > 2` → `size >= 2`), so that `.` is expanded like `..` (N1). This is a generic fix, not a BBK dialect fix.
- [ ] Update `BbkDialectDriverTest.csv`: `minFlowCount` 49 → 94
- [ ] Add a web-query row for a 2-dimension flow with key `all` (e.g. `BBBK3`) once N1 is fixed
- [ ] Assess whether `CONNECTORS_BBK` is still worth keeping. It is a duplicate with the same source id, and nothing it covers is missing from the dialect.

### Open questions

- [ ] Is the `BBFBOPV` 404 a timeout? Check with the CLI and a longer read timeout (N4).
- [x] Does `data/<flow>?detail=serieskeyonly` (no key) honour `detail`? No, it returns full data (N1).
- [ ] Do other sources reject a single-dot key `.` too? Widening `fixTrailingWildcards` affects every REST driver.
- [ ] Is the monitor website 404 real or only client-side routing?
- [ ] Are there open issues about BBK? Not checked in this run.

### Applied (uncommitted, 2026-12-03)

| Action | Outcome |
|--------|---------|
| Declare `TIME_RANGE` and `OBS_COUNT` | Done, with a new fix 7. BBK rejects a period whose precision doesn't match the series frequency (`startPeriod=2025` on monthly data → 400 "Period restriction 2025 does not match frequency M"), and `Sdmx21RestQueries.formatPeriod` shortens `2025-01-01` to `2025`. A full date `yyyy-MM-dd` is accepted for A, Q, M, D, a wildcard frequency and mixed `A+M`, so fix 7 always sends full dates. BBK matches periods by overlap, which is wider than sdmx-dl's rule, but sdmx-dl always re-filters on the client. |
| Extend `fixTrailingWildcards` to 2 dims | Done in `RestConnection` (`size >= 2`). `fetch keys BBK BBBK3 all` now sends `A+D+H+M+Q+W.` → 1,945 keys. |
| `minFlowCount` 49 → 94, new `BBBK8,all` row (2 dims, 136 series, 8,375 obs) | Done; both live rows pass. |
