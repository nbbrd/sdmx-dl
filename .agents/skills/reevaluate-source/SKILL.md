---
name: reevaluate-source

description: >-
  Re-evaluate a data source that is already integrated in sdmx-dl: check against the live
  service whether its endpoint, driver, properties, features and @SdmxFix workarounds are
  still needed and still sufficient, and detect new quirks or catalog drift, without
  changing any code. Use when the user wants to re-check, audit, revalidate or refresh an
  existing source, or asks whether a fix or a dialect driver is still necessary.
---

# Re-evaluate an existing data source

`evaluate-source` starts from nothing. This skill starts from **what sdmx-dl already does**
for a source, turns every piece of that knowledge into a testable claim, and confirms or
refutes each claim against the live service. It then looks for anything new.

The result is a dated, evidence-backed verdict appended to `.agents/evaluations/<ID>.md`.
**Do not change any code**: the output is a report with recommended actions.

## Guiding principles (read first)

All the principles of `.agents/skills/evaluate-source/SKILL.md` apply (live responses over
docs, whole data path, keep error bodies, probe the shapes the client emits, sample the
catalog, flag unknowns). In addition:

1. **Every workaround is a hypothesis with an expiry date.** A `@SdmxFix`, a property or a
   pinned media type was true on the day it was written. Re-prove it; do not assume it.
2. **Test with *and* without the workaround.** A fix is *still needed* only if the request
   **without** it fails (or returns wrong content) and the request **with** it succeeds.
   Testing only the current setup proves the source works, not that the fix matters.
3. **Distinguish "obsolete" from "not reproducible".** If the triggering case no longer
   appears (e.g. no flow uses the broken DSD any more), say *not reproducible* and explain
   why; do not conclude *obsolete* without a counter-example.
4. **Go through sdmx-dl, not only curl.** Raw HTTP probes explain *why*; the local CLI with
   the real driver proves *whether users are affected*. Do both.
5. **Report deltas, not a new essay.** Compare with the previous evaluation and the test
   expectations; highlight what changed and quantify it.

## 1. Gather inputs

Ask the user for:

| Field             | Required | Description                                                                                          |
|-------------------|----------|------------------------------------------------------------------------------------------------------|
| **Scope**         | ✅        | One or more source ids (e.g. `INSEE`), or a driver id (e.g. `DIALECTS_INSEE`) to cover all its sources |
| **Mode**          | ❌        | `standard` (default) or `blind` (see Section 7)                                                       |
| **Tracker issue** | ❌        | Issue that triggered the re-evaluation (read body **and** comments)                                   |
| **Reason**        | ❌        | Symptom reported by a user, monitor alert, periodic audit, …                                          |

When the scope covers several sources, run Sections 2–6 once per source and share the
probes of a common driver where the deployments are identical.

## 2. Inventory the current knowledge (read only)

Collect everything sdmx-dl currently assumes about the source. Record each item with its
**file and line** so the report can point to it.

| What                   | Where to look                                                                                                                                              |
|------------------------|------------------------------------------------------------------------------------------------------------------------------------------------------------|
| Declaration            | `WebSource.builder()` in the driver class (`sdmx-dl-provider-ri`, `-dialects`, `-connectors`): id, names, driver, endpoint, website, properties, monitor, icon |
| Published view         | `docs/assets/sources.csv` (must match the declaration)                                                                                                     |
| Workarounds            | Every `@SdmxFix(id, category, cause)` in the driver, and the code it annotates                                                                              |
| Supported features     | The `Feature` set passed to the REST client (e.g. `DATA_QUERY_ALL_KEYWORD`, `DATA_QUERY_DETAIL`)                                                            |
| Media types, parsers   | Pinned media types, overridden `Sdmx21RestQueries` / `Sdmx21RestParsers`, custom time/frequency parsers                                                     |
| Properties             | `@PropertyDefinition` constants and the values set in the declaration (e.g. `sdmxdl.driver.noCommaEncoding`)                                                |
| Web-query expectations | `src/test/resources/**/<Driver>Test.csv` (`source,flow,key,minFlowCount,dimCount,minSeriesCount,minObsCount,details`)                                       |
| Fixtures, unit tests   | `src/test/java/**/<Driver>Test.java` and its test resources                                                                                                 |
| Previous evaluation    | `.agents/evaluations/<ID>.md`, especially its *Open questions* and its last re-evaluation section                                                          |
| History                | `git log --oneline -- <driver file>` and `CHANGELOG.md` entries mentioning the source                                                                       |
| Health                 | Monitor declared on the source (`upptime:` / `uptimerobot:`) and its history page                                                                           |
| Open issues            | Issues of `nbbrd/sdmx-dl` mentioning the source id                                                                                                         |
| Duplicates             | Other drivers targeting the same service (e.g. `CONNECTORS_INSEE` next to `DIALECTS_INSEE`)                                                                 |
| Generic rewrites       | Query rewriting shared by all REST drivers in `sdmx-dl-provider-base` (e.g. `RestConnection.deriveQuery`, `fixTrailingWildcards` from #1312). Check them before attributing a quirk to the dialect |

## 3. Build the claims table

Turn every inventory item into one row. This table is the backbone of the report.

| # | Claim (from code)                          | Origin                      | Probe without workaround             | Probe with workaround      | Expected if still needed |
|---|--------------------------------------------|-----------------------------|--------------------------------------|----------------------------|--------------------------|
| 1 | Endpoint is `https://…`                    | declaration                 | —                                    | `dataflow/all/all/all`     | 200, SDMX structure      |
| 2 | `%2C` in flow ref → HTTP 500               | `@SdmxFix(id=6)` + property | `data/A%2CB%2C1.0/all/all?…`         | `data/A,B,1.0/all/all?…`   | 500 vs 200               |
| 3 | Default data media type is wrong           | `@SdmxFix(id=5)`            | generic data request                 | structure-specific request | unparseable/empty vs OK  |
| 4 | `all` keyword needed                       | `Feature`                   | all-wildcard / trailing-wildcard key | `all`                      | 400 vs 200               |
| 5 | Example `flow/key` has *n* dims, ≥ *m* obs | `<Driver>Test.csv`          | —                                    | CLI `fetch data`           | counts hold              |
| … | …                                          | …                           | …                                    | …                          | …                        |

Rules:
- One row per `@SdmxFix`, per non-default property, per declared feature, per pinned media
  type or custom parser, per web-query row, and one for the endpoint itself.
- Add one row per `Feature` that the plain `RI_SDMX21` driver declares but this driver does
  **not** (e.g. `DATA_QUERY_TIME_RANGE`, `DATA_QUERY_OBS_COUNT`). An under-declared feature
  makes `RestConnection` drop the parameter and filter on the client, so downloads get bigger.
  Probe it in the exact format sdmx-dl sends (e.g. `formatPeriod` shortens `2025-01-01` to
  `2025`, which BBK rejects on monthly data), not only in a format that happens to work.
- Write the *expected* outcome **before** probing, so the verdict cannot be bent afterwards.
- When the claim is about content (e.g. "codelists missing from the DSD", "dimension ids
  carry a `6` suffix"), the probe is a **measurement on a sample** (how many flows are
  affected now vs. then), not a single URL.

## 4. Run the probes

Keep saved payloads, temporary sources files and scripts in the session folder or a temp
directory, never in the repository. Cap every data probe with `curl --max-filesize` and `-m`:
an all-wildcard key or a missing key segment can return gigabytes (BBK: 1.3 GB). Delete large
payloads once measured.

### 4a. Claims — raw HTTP

For each row, issue both requests and **save every body**, including 4xx/5xx ones. Reuse
the techniques of `evaluate-source`:

- Sections 4a/4b for `detail` and trailing slash
- Section 6b for flow-ref encoding, key shapes, data media types, error bodies, languages

### 4b. Drift — re-run the evaluation sections by reference

Do not copy them; run them and compare with the previous numbers:

- **3a** flow listing: status, content type, languages, **flow count** vs `minFlowCount` and
  the previous evaluation
- **4c** catalog audit: agencies, DSD sharing, placeholder DSDs, descriptions, duplicates
- **4d** sibling deployments and alternative host names (has the endpoint moved? does the
  website still point to it? are redirects involved?)
- **6a** seeded random sample (record the seed) with all invariants: HTTP status
  (404/500/413), ≥ 1 series, key size == dim count, **dimension names** match the payload,
  codelist completeness. Build each probe key from that flow's dimension count, and cover
  flows with 2–3 dimensions (short keys behave differently, see pitfalls). Count series and
  obs through the CLI rather than with regexes, which depend on the format the server returns
  (generic vs structure-specific).
- **6b** full query-shape matrix — anything that deviates and is **not** covered by an
  existing claim is a *new quirk*

### 4c. Through sdmx-dl

Build once (`mvn install -Pyolo`) and use `sdmx-dl-cli/target/sdmx-dl-cli-<version>-bin.jar`
with `--no-cache`, so that cached responses cannot hide a change:

```shell
java -jar sdmx-dl-cli-<version>-bin.jar check health <ID> --checks monitor,access --no-cache
java -jar sdmx-dl-cli-<version>-bin.jar list flows <ID> --no-cache
java -jar sdmx-dl-cli-<version>-bin.jar list dimensions <ID> <flow> --no-cache
java -jar sdmx-dl-cli-<version>-bin.jar fetch data <ID> <flow> <key> --no-cache
```

Run every row of `<Driver>Test.csv` and compare with its expected counts. Add `-v` (output on
stderr) to log every request URL and response status: that is how you check the query shapes
that sdmx-dl actually sends (e.g. raw vs encoded commas). Also check that empty results are
real: an exit code 0 with 0 rows can hide an error body (see pitfalls).

Then answer **"is the dialect (or any non-default setting) still needed?"** by declaring
variants of the source in a temporary sources file (`-s <file>`) under **distinct names**,
e.g. the plain RI driver, or the same driver without a property:

```xml
<sources>
  <source>
    <name>INSEE_RI</name>
    <driver>RI_SDMX21</driver>
    <endpoint>https://bdm.insee.fr/series/sdmx</endpoint>
  </source>
  <source>
    <name>INSEE_NO_PROP</name>
    <driver>DIALECTS_INSEE</driver>
    <endpoint>https://bdm.insee.fr/series/sdmx</endpoint>
    <property key="sdmxdl.driver.noCommaEncoding" value="false"/>
  </source>
</sources>
```

Run the same web-query rows against each variant. Fixes hard-coded in the driver (not
behind a property) can only be refuted by comparing with `RI_SDMX21` or by raw HTTP.
Never edit the driver to test them.

## 5. Decide a verdict per claim

| Verdict                 | Meaning                                                                                        |
|-------------------------|------------------------------------------------------------------------------------------------|
| ✅ **Still needed**      | Fails without the workaround, works with it                                                     |
| 🗑️ **Obsolete**         | Works without the workaround on the triggering case **and** on the sample                       |
| 🔄 **Changed**           | Still needed but the behaviour differs (other status, other scope, outdated `cause` text)       |
| ❓ **Not reproducible**  | The triggering case no longer exists; cannot conclude either way                                |
| ❌ **Insufficient**      | Fails even **with** the workaround — users are affected                                         |
| 🆕 **New quirk**         | Deviation found in 4b/4c that no existing claim covers                                          |

Also classify drift items (endpoint, flow count, share of working flows, languages,
monitor health, web-query expectations) as *unchanged / changed / broken*.

## 6. Produce the output

Append a section to `.agents/evaluations/<ID>.md` (create the file with a one-line title if
it does not exist). **Never rewrite earlier sections**: they are the history.

```markdown
## Re-evaluation <YYYY-MM-DD>

> Mode: standard | blind — Reason: <periodic audit / issue #n / monitor alert / …>
> Code baseline: <git short sha> — Probes run live on <YYYY-MM-DD>

### Summary

<2–4 sentences: is the source healthy, which fixes are obsolete/insufficient, what is new.>

### Claims

| # | Claim | Origin (file:line) | Without | With | Verdict |
|---|-------|--------------------|---------|------|---------|
| 1 | …     | …                  | 500     | 200  | ✅ Still needed |

### Drift

| Item                   | Before (source)            | Now | Status  |
|------------------------|----------------------------|-----|---------|
| Flow count             | 214 (`<Driver>Test.csv`)   | 244 | changed |
| Random sample (seed …) | 27/30 (2026-08-28)         | …   | …       |

### Through sdmx-dl

| Source variant   | Web-query rows passing | Notes      |
|------------------|------------------------|------------|
| `<ID>` (current) | 3/3                    |            |
| `RI_SDMX21`      | 0/3                    | fails on … |

### New findings

<One subsection per 🆕/❌ item, each with the exact request, status and quoted error body.>

### Recommended actions

- [ ] <Remove `@SdmxFix(id=…)` — obsolete since …>
- [ ] <Update `<Driver>Test.csv` row … (`minFlowCount` 214 → 244)>
- [ ] <Open an issue for …>
- [ ] <Update endpoint / website in the declaration and `docs/assets/sources.csv` …>

### Open questions

- [ ] …
```

Then print the **Summary** and **Recommended actions** to the user. Do not apply the actions;
offer to do so in a separate step.

## 7. Blind mode (calibrating `evaluate-source`)

Use when the goal is to measure how well `evaluate-source` rediscovers known quirks (as in
the INSEE dry-run of `.agents/evaluations/INSEE.md`):

1. Do **not** read the driver, its tests or the previous evaluation. Only the declared
   endpoint and website may be used, as `evaluate-source` inputs.
2. Run `evaluate-source` Sections 2–6 as for a new source and write down its findings.
3. Only then perform Sections 2–5 of this skill and add a comparison table:
   *implemented workaround → found blind? (✅ / ⚠️ after hint / ➖ not assessed / ❌ missed)*,
   plus the findings the driver does not address.
4. List the **gaps in `evaluate-source`** that caused each miss, as concrete proposed edits.
   Do not apply them without the user's approval.

## Common pitfalls

- Testing only the current setup: a green run proves nothing about the need for a fix.
- Leaving the cache on: the CLI may replay old responses and hide a change.
- Declaring a content fix obsolete from one flow: re-measure it on a sample.
- Reusing the production source id in the temporary sources file: use a distinct name.
- Ignoring the `cause` text: it often carries a date ("Since October 2025, …") that must be
  updated when the behaviour changed.
- Forgetting duplicates: a connectors driver may target the same service as a dialect.
- Trusting a 200: some services return an SDMX `<mes:Error>` body with HTTP 200 (INSEE: code
  510, "response too large"), and sdmx-dl may turn it into a silent empty result. Grep data
  bodies for `ErrorMessage`.
- Assuming a fix still covers every case: re-derive the pattern from the live data (INSEE's
  "strip `6`" fix also met `7` and `129313279` suffixes), and follow every fallback request
  the fix makes (a re-fetched codelist can itself be a 404).
- Matching XML attribute names with `\w+`: ids may contain hyphens (`SECT-INST`); use `[\w-]+`.
- Probing a key with the wrong number of components: a 7-component key on a 6-dimension
  flow is a 404 that looks like a server quirk. Count the dimensions first.
- Overlooking dot-segment keys: an all-wildcard key on a 2- or 3-dimension flow is `.` or `..`,
  which some servers reject as a path segment (BBK: HTTP 400 from Spring, also with `%2E`).
  Check what sdmx-dl actually sends with `-v`, since generic rewrites may already expand it.
  Omitting the key segment is not a full workaround: BBK then ignores `detail`.
- Concluding from a slow 404: a large query may time out on the server and be reported as
  "no results" (BBK `BBFBOPV`). Retry with a narrower key before calling the flow empty.
- If the issue search or the monitor page is unavailable, mark it *not assessed* in the
  report instead of skipping it silently.
- On Windows, `curl.exe` (Schannel) may fail with `CRYPT_E_NO_REVOCATION_CHECK` behind a
  corporate network; add `--ssl-no-revoke` to the probes.
