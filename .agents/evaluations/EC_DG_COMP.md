# EC_DG_COMP — European Commission, Directorate-General for Competition

## Re-evaluation 2026-12-08

> Mode: standard. Reason: periodic audit of the `DIALECTS_ESTAT` driver (`EstatDialectDriver`).
> Code baseline: 65cac6bf0. Probes run live on 2026-12-08.

### Summary

**The source is broken.** Every redisstat URL under `https://webgate.ec.europa.eu/comp/redisstat/` returns 404: API, databrowser and root. The upptime monitor has been DOWN for most of the year (0.16 % uptime). DG COMP now publishes its State aid scoreboard through a Qlik dashboard and offers no SDMX replacement.

### Claims

| # | Claim | Origin (file:line) | Without | With | Verdict |
|---|-------|--------------------|---------|------|---------|
| 1 | Endpoint is `https://webgate.ec.europa.eu/comp/redisstat/api/dissemination/sdmx/2.1` | `EstatDialectDriver.java:118` | — | `dataflow/all/all/latest` → **404** | ❌ broken |
| 2 | `AID_RAIL / A.AT.MIO_EUR.OBJ01`: 4 dims, ≥ 12 obs, ≥ 9 flows | `EstatDialectDriverTest.csv:7` | — | CLI `list flows` → 0; `fetch data` → `ResourceNotFoundException: Missing flow 'all,AID_RAIL,latest'` | ❌ broken |

### Drift

| Item | Before (source) | Now | Status |
|------|-----------------|-----|--------|
| Endpoint | redisstat API | 404 everywhere under `/comp/redisstat/` | broken |
| Website | `https://data.europa.eu/data/datasets?catalog=comp` | Scoreboard on `https://dashboard.tech.ec.europa.eu/qs_digit_dashboard_mt/public/extensions/COMP_Scoreboard_MT/COMP_Scoreboard_MT.html` (Qlik, no SDMX) | changed |
| Monitor | upptime `EC_DG_COMP` | DOWN (404); uptime 1.38 % over the month, 0.16 % over the year | broken |
| Health check | — | `check health` → `DEGRADED,DOWN` | broken |
| Duplicates | — | `CONNECTORS_EUROSTAT` declares EC_DG_COMP too (`EurostatDriver.java:72-81`) | broken as well |

### Through sdmx-dl

| Source variant | Web-query rows passing | Notes |
|----------------|------------------------|-------|
| `EC_DG_COMP` (current) | 0/1 | `ResourceNotFoundException` |

### New findings

#### Endpoint removed

These requests all return 404:

- `https://webgate.ec.europa.eu/comp/redisstat/api/dissemination/sdmx/2.1/dataflow/all/all/latest`
- `…/comp/redisstat/databrowser/`
- `…/comp/redisstat/`

The ECFIN, EMPL, GROW and TAXUD redisstat instances on the same host still work.

### Recommended actions

- [x] Remove EC_DG_COMP from `EstatDialectDriver.java:112-122` and from `EurostatDriver.java:72-81`, or mark it as unavailable.
      Done (uncommitted): removed from both drivers.
- [x] Remove the `EC_DG_COMP` row from `EstatDialectDriverTest.csv:7` and regenerate `docs/assets/sources.csv`.
      Done (uncommitted), plus the sample in `docs/content/usage/discover.md`.
- [ ] Remove the `EC_DG_COMP` monitor from `nbbrd/sdmx-upptime`.

### Open questions

- [ ] Does DG COMP plan a new SDMX endpoint? None was found on 2026-12-08.
