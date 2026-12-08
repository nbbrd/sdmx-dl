# SGR — SDMX Global Registry

## Re-evaluation 2026-12-07

> Mode: standard — Reason: periodic audit of all `RI_SDMX21` sources (`Sdmx21RiDriver`)
> Code baseline: 558e7b470 — Probes run live on 2026-12-07

### Summary

Broken for its web-query rows. The registry serves structures only: data queries return
`501 Data Queries are not implemented`. In addition, both test flows (`ESTAT,NAMAIN_IDC_N` 1.9 and
1.10) are no longer resolvable through sdmx-dl, because `dataflow/all/all/latest` only lists the
latest versions (2.2.0). The monitor reports DOWN (uptime 90 %).

### Claims

| # | Claim | Origin (file:line) | Without | With | Verdict |
|---|-------|--------------------|---------|------|---------|
| 1 | Endpoint is `https://registry.sdmx.org/ws/public/sdmxapi/rest` | `Sdmx21RiDriver.java:221` | — | structures 200 (111 latest flows); **data 501** | ❌ Insufficient (data) |
| 2 | `detail` supported | `Sdmx21RiDriver.java:222` | — | 501 | ❓ Not reproducible |
| 3 | `all` keyword, time range, `lastNObservations` | `Sdmx21RiDriver.java:455-460` | — | 501 | ❓ Not reproducible |
| 4 | `ESTAT,NAMAIN_IDC_N,1.9 / A.N.AL.W0…`: 14 dims, ≥ 26 obs | `Sdmx21RiDriverTest.csv:15` | — | `ResourceNotFoundException: Missing flow` | ❌ broken |
| 5 | `ESTAT,NAMAIN_IDC_N,1.10 / .............`: empty stream | `Sdmx21RiDriverTest.csv:16` | — | `ResourceNotFoundException: Missing flow` | ❌ broken |

### Drift

| Item           | Before (source)                    | Now                                                       | Status  |
|----------------|------------------------------------|-----------------------------------------------------------|---------|
| Flow count     | ≥ 87 (`Sdmx21RiDriverTest.csv:15`) | 111 in `latest`; `NAMAIN_IDC_N` exists in 1.6, 1.9, 1.10, 1.11, 2.0, 2.1.0, 2.2.0 under `dataflow/ESTAT/all/all` | changed |
| Data service   | ≥ 26 obs                           | 501                                                       | broken  |
| Monitor        | upptime `sgr`                      | **DOWN**, uptime 90.0 %; access OK                        | changed |
| Open issues    | —                                  | none                                                      | unchanged |

### Through sdmx-dl

| Source variant  | Web-query rows passing | Notes |
|-----------------|------------------------|-------|
| `SGR` (current) | 0/2                    | `list flows` OK (111); flow lookup fails for non-latest versions |

### New findings

#### Data queries return 501

`GET …/data/…` → `501` `<message:Error>` "Data Queries are not implemented" (Fusion Registry).

#### Older flow versions are not resolvable

sdmx-dl resolves a flow from `dataflow/all/all/latest`, which lists only `NAMAIN_IDC_N` 2.2.0,
so the explicit versions 1.9 and 1.10 raise `Missing flow` even though the registry still serves
them under `dataflow/ESTAT/NAMAIN_IDC_N/1.9`. This lookup is generic (`ConnectionSupport.getFlowFromFlows`),
not SGR-specific.

### Recommended actions

- [x] Rewrite `Sdmx21RiDriverTest.csv:15-16` as structure-only checks on a latest flow
      (e.g. `ESTAT,NAMAIN_IDC_N,2.2.0`), or remove the data expectations; raise `minFlowCount` 87 → 110.
      Done in `d5276f0c0`: both rows removed instead of being rewritten as structure-only checks.
- [ ] Document that SGR is a structure-only source (description / docs).

### Open questions

- [ ] Should sdmx-dl look a flow up by its exact reference when it is missing from the `latest`
      listing? (generic behaviour, affects every source with versioned flows)
