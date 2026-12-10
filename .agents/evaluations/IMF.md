# IMF — International Monetary Fund

## Re-evaluation 2026-12-10

> Mode: standard — Reason: periodic audit (`DIALECTS_IMF` never re-evaluated)
> Code baseline: ef5104324 — Probes run live on 2026-12-10

### Summary

Healthy: 238 flows, the web-query row passes, and all 4 declared features are honoured by the
server. The only dialect workaround (`@SdmxFix(id=1)`, `references=descendants`) has been
redundant since fd4a201f9 (2026-06-11), when `Sdmx21RestQueries` switched to `descendants` by
default. `RI_SDMX21` with `detailSupported=true` sends the same requests and gives the same
results, so the dialect driver could be replaced by a plain RI declaration. New: a **generic bug in
`Key.containsCode`** (sdmx-dl-api) silently drops series. It shows up when a multi-code lists a code
that also appears inside an earlier-sorted code (`RATIO_XDC+XDC`). The trailing-wildcard rewrite
(#1312) triggers it: `fetch keys IMF MFS_NSRF ABW....` returns 0 keys instead of 111.

### Claims

| # | Claim | Origin (file:line) | Without | With | Verdict |
|---|-------|--------------------|---------|------|---------|
| 1 | Endpoint is `https://api.imf.org/external/sdmx/2.1` | `ImfDialectDriver.java:70` | — | `dataflow/all/all/latest` 200, 466 KB, 1.4 s | ✅ unchanged |
| 2 | `references=children` does not return codelists | `@SdmxFix(id=1)` `ImfDialectDriver.java:107` | `children`: 0 codelists (100 KB) | `descendants`: 49 codelists (3.1 MB) | 🗑️ Obsolete as code. The server behaviour is unchanged, but the default `Sdmx21RestQueries.getStructureQuery` already sends `descendants` (fd4a201f9), so the override is a no-op |
| 3 | `DATA_QUERY_ALL_KEYWORD` | `EnumSet.allOf(Feature.class)` `ImfDialectDriver.java:94` | `..` → **403** Azure Application Gateway (WAF), also `%2E%2E` | `all` → 200, 250 series; omitted key → 200 | ✅ Still needed |
| 4 | `DATA_QUERY_DETAIL` | idem | — | `serieskeysonly` (0 obs), `nodata` (0 obs), `dataonly` (42 obs) all 200 | ✅ honoured |
| 5 | `DATA_QUERY_TIME_RANGE` | idem | — | `2000`/`2010`: 11 obs; `2000-03`/`2010-06`: 9; `2000-03-15`/`2010-12-31`: 10; out of range: 200 empty | ✅ honoured (see open question on boundaries) |
| 6 | `DATA_QUERY_OBS_COUNT` | idem | — | `lastNObservations=2` and `firstNObservations=2` → 2 obs | ✅ honoured |
| 7 | Comma-encoded flow ref works (no `noCommaEncoding`) | `Sdmx21RestQueries` default | `IMF.APD%2CAPDREO%2C6.0.0` → 200 | raw commas → 200 | ✅ unchanged |
| 8 | Default data media types (generic, then structure-specific) | `Sdmx21RestParsers.DEFAULT_DATA_TYPES` | `Accept: genericdata` alone → **500** `Internal Server Error` | combined header (as sent) → 200 structure-specific | ✅ works (server falls back) |
| 9 | `IMF.APD,APDREO,6.0.0 / AUS.BCA_GDP_BP6.A`: ≥ 70 flows, 3 dims, ≥ 1 series, ≥ 42 obs | `ImfDialectDriverTest.csv:2` | — | 238 flows, 3 dims, 1 series, 42 obs | ✅ holds (flow count changed) |

### Drift

| Item                   | Before (source)                          | Now                                                     | Status    |
|------------------------|------------------------------------------|---------------------------------------------------------|-----------|
| Flow count             | ≥ 70 (`ImfDialectDriverTest.csv:2`)      | 238 (CLI), 10 agencies, `IMF.STA` = 200                  | changed   |
| Languages              | `en` declared                            | ar, en, es, fr, ja, pt, ru, zh in structures             | unchanged |
| Random sample (seed 20261210, 24/238) | — (no previous evaluation) | keys 23/24 (1 flow empty on the server); first-key data 20/23 with obs, 3 explained; trailing-wildcard key 22/23 | new baseline |
| Endpoint / website     | `api.imf.org` / `data.imf.org`           | same; website redirects to `data.imf.org/en` (200)       | unchanged |
| Monitor                | upptime `imf`                            | UP, uptime 91.97 %, year 88.20 %, ~760 ms; monitor website page 404 (single-page app route) | unchanged |
| Error bodies           | —                                        | JSON (`{"status":404,"code":40416,"message":"Dataflow not found…"}`), not SDMX; unknown code → 200 empty | noted |
| Open issues            | #1228 (closed, generic XML fix), #1064 (closed) | none open for `IMF`                              | unchanged |
| Duplicates             | `CONNECTORS_SDMX_21` `IMF` (`Sdmx21Driver.java:230`), same endpoint | not assessed: connectors are not bundled in the CLI jar | not assessed |

Sample details: the 3 first keys without obs are `GFS_SSUC` and `ANEA_2026_APR_VINTAGE`, where obs
have no `OBS_VALUE` (dropping them is expected), and `PI` / `SPE_2026_JAN_VINTAGE`, where the key
listed by `serieskeysonly` has 0 obs on the server. `ANEA_2026_MAY_VINTAGE` returns an empty data
set on the server. `IMTS` (473,799 keys) lists in 199 s. All dimension counts match the key size.

### Through sdmx-dl

| Source variant                          | Web-query rows passing | Notes |
|-----------------------------------------|------------------------|-------|
| `IMF` (current, `DIALECTS_IMF`)          | 1/1 (CLI and `-PwebQueries`) | sends `references=descendants`, `all/all?detail=serieskeysonly`, `startPeriod=2000&endPeriod=2010-06&lastNObservations=3` |
| `IMF_RI` (`RI_SDMX21`, `detailSupported=true`) | 1/1              | identical requests and outputs (42 obs; same 3 obs with time range + last-n) |
| `IMF_RI_NODETAIL` (`RI_SDMX21`)          | 1/1                    | same, without `detail` |
| `IMF_CONN` (`CONNECTORS_SDMX_21`)        | not assessed           | driver not in the CLI jar |

### New findings

#### ❌ `Key.containsCode` drops series when a code sits inside an earlier-sorted code (generic)

`fetch keys IMF "IMF.STA:MFS_NSRF(1.0.3)" "ABW...."` returns **0 keys**. Raw `ABW....` returns 111.
The trailing-wildcard rewrite (`RestConnection.fixTrailingWildcards`) sends
`…/ABW...EOP%2BEOP_IX%2B…%2BRATIO_XDC%2B…%2BSA_XDC%2BUSD%2BXDC%2BXDR./all?detail=serieskeysonly`.
The server answers it correctly (200, 111 series, 12.4 KB read). Then the client-side filter drops
every series. The cause is `sdmx-dl-api/src/main/java/sdmxdl/Key.java:351`:

```java
int index = multiCode.indexOf(code);   // only the first occurrence
...
return (left < 0 || multiCode.charAt(left) == OR_CHAR) && (right >= ... || multiCode.charAt(right) == OR_CHAR);
```

`indexOf("XDC")` hits `RATIO_XDC` first, the boundary check fails, and later occurrences are never
tried. `Key.parse` sorts multi-codes, so the order typed by the user does not matter. Reproduced
with jshell on the api jar:

- `Key.parse("ABW...RATIO_XDC+XDC.").contains(Key.parse("ABW.CBS.NSRF_11.XDC.A"))` → `false`
- `Key.parse("ABW...USD+XDC.")…` → `true` (control)

This affects every source, but becomes likely whenever the trailing-wildcard rewrite expands a
dimension whose codes are suffixes or infixes of others (`XDC`/`SA_XDC`, `USD`/`RATIO_USD`, …).
Explicit user keys such as `A+B_A` are affected as well.

#### 🆕 Raw trailing wildcards are accepted

`data/IMF.APD,APDREO,6.0.0/AUS../all?detail=serieskeysonly` → 200, 7 series. The generic rewrite
(#1312) is not needed for IMF. It expands `AUS..` into a 7-code list, and up to 284-character URLs
in the sample. Declaring `isTrailingWildcardsSupported()` would keep URLs short, but it is optional
once the `Key` bug is fixed.

#### 🆕 `..` key blocked by the gateway

`data/<flow>/../all` (also `%2E%2E`) → 403 HTML from `Microsoft-Azure-Application-Gateway/v2`.
Users are not affected: sdmx-dl sends `all` (claim 3).

### Recommended actions

- [x] Fix `Key.containsCode` (sdmx-dl-api) to try every occurrence, or to split on `+`, and add a
  `KeyTest` case (`RATIO_XDC+XDC` contains `XDC`); add a CHANGELOG Fixed entry — Done
  (uncommitted): loops over every occurrence; `ABW....` on `MFS_NSRF` now returns 111 keys
- [x] Remove `@SdmxFix(id=1)` and `ImfQueries` (a no-op since fd4a201f9), using
  `Sdmx21RestQueries.DEFAULT`. Alternatively, move `IMF` to `Sdmx21RiDriver` with
  `detailSupported=true` and drop `DIALECTS_IMF`; that changes the driver id seen by users, so it
  needs a deprecation note — Done (uncommitted): `IMF` moved to `Sdmx21RiDriver`, `DIALECTS_IMF`
  removed, CHANGELOG Changed entry
- [x] Update `ImfDialectDriverTest.csv:2` (`minFlowCount` 70 → 200) — Done (uncommitted): row moved
  to `Sdmx21RiDriverTest.csv` with `minFlowCount` 200; 26/26 web queries pass
- [ ] Optional: declare `isTrailingWildcardsSupported() = true` for IMF (raw `AUS..` works) — Not
  done: `RI_SDMX21` has no per-source switch for it, and the `Key` fix removes the user impact

### Open questions

- [ ] Time-range boundaries: with `endPeriod=2010-06` the server excludes the annual period 2010,
  because it only keeps periods ending inside the range. The client-side filter of `Query` keeps
  periods that *start* before the end (`Query.java:129-132`), so it would include 2010. Results
  can therefore differ between sources declaring `DATA_QUERY_TIME_RANGE` and sources filtered on
  the client. This is generic, not IMF-specific.
- [ ] `CONNECTORS_SDMX_21` `IMF` duplicate: still useful now that the RI path works?
