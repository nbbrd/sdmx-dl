# SIMEL — Sistema de Información del Mercado Laboral (El Salvador)

## Re-evaluation 2026-12-07

> Mode: standard — Reason: periodic audit of all `RI_SDMX21` sources (`Sdmx21RiDriver`)
> Code baseline: 558e7b470 — Probes run live on 2026-12-07

### Summary

Broken: the declared endpoint now returns a WordPress 404 page (behind Cloudflare), so sdmx-dl sees
0 flows. The same NSI web service is reachable at `https://design.mtps.gob.sv/rest`, which the .Stat
Data Explorer (`datasimel.mtps.gob.sv`) also references: it serves exactly 414 flows, and the
web-query row passes there unchanged.

### Claims

| # | Claim | Origin (file:line) | Without | With | Verdict |
|---|-------|--------------------|---------|------|---------|
| 1 | Endpoint is `https://disseminatesimel.mtps.gob.sv/rest` | `Sdmx21RiDriver.java:234` | — | `dataflow/all/all/latest` → 404 `text/html` (WordPress); `/rest/v2/…` also 404 | ❌ broken |
| 2 | `detail` supported | `Sdmx21RiDriver.java:235` | — | OK on `design.mtps.gob.sv` | ✅ (on new host) |
| 3 | `all` keyword, time range, `lastNObservations` | `Sdmx21RiDriver.java:455-460` | — | not probed on new host | ➖ not assessed |
| 4 | `SV110,DF_AUS_TAS_SEX_EDA,7.4 / _Z.A.AUS_TAS.H._Z.Y16T19._Z`: 7 dims, ≥ 14 obs | `Sdmx21RiDriverTest.csv:17` | current: `Missing flow` | `SIMEL_DESIGN`: 17 obs | ❌ broken (current) / ✅ (new host) |

### Drift

| Item          | Before (source)                     | Now                                                   | Status  |
|---------------|-------------------------------------|-------------------------------------------------------|---------|
| Endpoint      | `disseminatesimel.mtps.gob.sv/rest` | 404 WordPress; root → 301                             | broken  |
| Alternative   | —                                   | `https://design.mtps.gob.sv/rest` → 200, 414 flows    | changed |
| Flow count    | ≥ 414 (`Sdmx21RiDriverTest.csv:17`) | 0 (current) / 414 (`design`)                          | broken  |
| Monitor       | upptime `simel`                     | **DOWN**, uptime 89.0 %                               | broken  |
| Open issues   | —                                   | none                                                  | unchanged |

### Through sdmx-dl

| Source variant                                  | Web-query rows passing | Notes |
|-------------------------------------------------|------------------------|-------|
| `SIMEL` (current)                               | 0/1                    | `list flows` → 0 flows (exit 0!), then `Missing flow` |
| `SIMEL_DESIGN` (`https://design.mtps.gob.sv/rest`) | 1/1                 | 414 flows; row → 17 obs |

### New findings

#### Endpoint gone

`GET https://disseminatesimel.mtps.gob.sv/rest/dataflow/all/all/latest` → `404 text/html`, 27.6 KB
WordPress page. sdmx-dl turns this into an empty flow list with exit code 0 (a silent failure)
instead of an error.

#### Candidate replacement

`GET https://design.mtps.gob.sv/rest/dataflow/all/all/latest` → `200 application/vnd.sdmx.structure+xml;version=2.1`,
821 KB, 414 `Dataflow`. The host name suggests a *design* instance; ask the provider whether it is
the official dissemination endpoint before switching.

### Recommended actions

- [x] Update the endpoint in `Sdmx21RiDriver.java:234` and `docs/assets/sources.csv` to
      `https://design.mtps.gob.sv/rest` (after confirming with the provider), and update the
      sdmx-upptime `simel` monitor.
      Done in `d5276f0c0`: endpoint is now `https://design.mtps.gob.sv/rest`.
- [ ] Investigate why a 404 HTML flow listing yields 0 flows instead of an error (generic).

### Open questions

- [ ] Is `design.mtps.gob.sv` meant for public dissemination, or will a new `disseminate…` host appear?
