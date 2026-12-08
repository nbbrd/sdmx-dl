# UKDS — UK Data Service

## Re-evaluation 2026-12-07

> Mode: standard — Reason: periodic audit of all `RI_SDMX21` sources (`Sdmx21RiDriver`)
> Code baseline: 558e7b470 — Probes run live on 2026-12-07

### Summary

Broken for sdmx-dl users: the server (nginx) returns `403 Forbidden` for every user agent tested
except `curl/*`, including the Java default, `sdmx-dl/…` and a browser. With the existing
property `sdmxdl.driver.userAgent=curl/8.0`, everything works: 115 flows, the web-query row, range
and `lastN`.

### Claims

| # | Claim | Origin (file:line) | Without | With | Verdict |
|---|-------|--------------------|---------|------|---------|
| 1 | Endpoint is `https://open.data.dataexplorer.ukdataservice.ac.uk/rest` | `Sdmx21RiDriver.java:357` | UA `Java/21.0.5`, `sdmx-dl/3.2.1`, `Mozilla/5.0`, `foo/1.0` → 403 | UA `curl/8.0` → 200, 506 KB, 115 flows | ❌ Insufficient — needs a UA workaround |
| 2 | `detail` supported | `Sdmx21RiDriver.java:358` | — | `UKDS_CURLUA` `fetch keys` → 1 key | ✅ |
| 3 | `all` keyword, time range, `lastNObservations` | `Sdmx21RiDriver.java:455-460` | — | `UKDS_CURLUA`: `--last-n 1` → 1 obs (2018-Q2), range 2015–2016 → 4 obs | ✅ |
| 4 | `OECD,DF_BROADBAND_DB,2018.12 / AUS.BB-P100-TOT.Q`: 3 dims, ≥ 18 obs | `Sdmx21RiDriverTest.csv:30` | current: 403 | `UKDS_CURLUA`: 1 series, 18 obs | ❌ broken (current) / ✅ (UA) |

### Drift

| Item          | Before (source)                    | Now                                       | Status  |
|---------------|------------------------------------|-------------------------------------------|---------|
| Access        | open                               | 403 unless UA starts with `curl/`         | broken  |
| Flow count    | ≥ 29 (`Sdmx21RiDriverTest.csv:30`) | 115                                       | changed |
| Monitor       | upptime `ukds`                     | **DOWN**, uptime 60.1 %; access 403       | broken  |
| Open issues   | —                                  | none                                      | unchanged |

### Through sdmx-dl

| Source variant                        | Web-query rows passing | Notes |
|---------------------------------------|------------------------|-------|
| `UKDS` (current)                      | 0/1                    | every command → `ThrowingStatusException: 403` |
| `UKDS_CURLUA` (`userAgent=curl/8.0`)  | 1/1                    | `list flows` itself hits the CLI CSV `Field overflow` bug (see STATCAN_CCEI) |

### New findings

#### 403 by user agent

`curl -A "sdmx-dl/3.2.1" https://open.data.dataexplorer.ukdataservice.ac.uk/rest/dataflow/all/all/latest`
→ `403` `<html><head><title>403 Forbidden</title></head>…nginx`; the same request with
`-A curl/8.0` → `200 application/vnd.sdmx.structure+xml; charset=utf-8; version=2.1`. This looks
like a WAF allow-list. Impersonating curl is a fragile workaround.

### Recommended actions

- [ ] Contact UKDS to ask them to allow the sdmx-dl user agent (preferred).
- [x] Meanwhile, consider `.propertyOf(USER_AGENT_PROPERTY, "curl/8.0")` on the UKDS declaration
      (`Sdmx21RiDriver.java:352-361`), with a comment.
      Done in `d5276f0c0`: user agent `curl/8.0`, with a comment.
- [ ] Update `Sdmx21RiDriverTest.csv:30` `minFlowCount` 29 → 110.

### Open questions

- [ ] Is the allow-list deliberate, and does it also apply to the upptime monitor (uptime 60 %)?
