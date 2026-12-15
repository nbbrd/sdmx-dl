---
title: "Web service"
weight: 5
---

![_work-in-progress_](https://img.shields.io/badge/-work_in_progress-E2BC4A)

**sdmx-dl WS** is a web service that serves as a bridge to any application or language.  
This service has three endpoints:

- a [gRPC endpoint](#grpc-endpoint) which has the **best performances** but a limited set of clients
- a [REST endpoint](#rest-endpoint) which has a **wider range of clients** but is less efficient
- an [MCP endpoint](#mcp-endpoint) which lets **AI assistants and agents** browse and fetch data

It also serves a [web UI]({{< relref "/ws/web-ui" >}}) to browse sources and fetch data from a browser, on top of the REST endpoint, and a [search UI]({{< relref "/ws/search-ui" >}}) to find statistics across all sources.

These endpoints also provides specifications ([.proto files](https://grpc.io/docs/what-is-grpc/introduction/#working-with-protocol-buffers) and [OpenAPI](https://en.wikipedia.org/wiki/OpenAPI_Specification) respectively) that can be used to generate client code.
They are designed to operate locally as well as on remote machines.

## Getting started

An uber-jar (aka fat-jar) is available on the [GitHub release page](https://github.com/nbbrd/sdmx-dl/releases/) and on [Maven Central](https://search.maven.org/artifact/com.github.nbbrd.sdmx-dl/sdmx-dl-grpc).  
[Java 17+](https://whichjdk.com/) is required to run it.

To run it, just use the following command: `java -jar sdmx-dl-grpc-VERSION-runner.jar`

Custom config:

| Option                | Description                                                                                                  |
|-----------------------|--------------------------------------------------------------------------------------------------------------|
| `quarkus.http.port`   | [The HTTP port](https://quarkus.io/guides/all-config#quarkus-vertx-http_quarkus-http-port), shared by all endpoints |
| `sdmxdl.tray.enabled` | Show a system tray icon to open the [web UI]({{< relref "/ws/web-ui" >}}) or the [search UI]({{< relref "/ws/search-ui" >}}) and quit the service (default: `true`) |
| `sdmxdl.search.flow-index.enabled` | Keep the flows of the sources in memory to speed up the flow search across sources (default: `true`) |
| `sdmxdl.search.flow-index.ttl` | Time after which the flows kept in memory are refreshed in the background, as an ISO-8601 duration (default: `PT3H`) |

All endpoints are served by a single HTTP server on port `4559` by default.  
More info at Quarkus [all configuration options page](https://quarkus.io/guides/all-config) and [HTTP reference page](https://quarkus.io/guides/http-reference).

The system tray icon is only shown when a desktop is available: it is skipped in headless mode (`-Djava.awt.headless=true`), in native executables and when the platform has no system tray.
Its menu shows the version and address of the service, opens the web UI or the OpenAPI UI, copies the web UI URL or the MCP endpoint to the clipboard and quits the service. It follows the light or dark theme of the system.

## gRPC endpoint

The gRPC endpoint is the most efficient way to interact with the web service.  
Its default port is `4559` (plaintext HTTP/2, shared with the other endpoints). For convenience, the [reflection protocol](https://grpc.io/docs/guides/reflection/) is enabled. The service is `sdmxdl.grpc.v2.SdmxWebManager`.

Call example using [gRPCurl](https://github.com/fullstorydev/grpcurl):
```shell
grpcurl -d "{\"source\":\"ECB\"}" -plaintext localhost:4559 sdmxdl.grpc.v2.SdmxWebManager.ListFlows
```

## REST endpoint

The REST endpoint has the best compatibility with a wide range of clients.  
Its default port is `4559`, under the `/sdmx-dl/v2` path prefix. For convenience, an [OpenAPI UI](https://swagger.io/tools/swagger-ui/) is available at [http://localhost:4559/q/swagger-ui](http://localhost:4559/q/swagger-ui).

Every operation is a plain HTTP `GET` with path/query parameters - there is no request body.

Call example using [curl](https://curl.se/):
```shell
curl "localhost:4559/sdmx-dl/v2/ECB/flows"
```

### Available operations

| RPC                | REST path                                       | Description                                                    |
|--------------------|--------------------------------------------------|-----------------------------------------------------------------|
| `GetAbout`         | `GET /about`                                     | Name and version of sdmx-dl.                                    |
| `ListSources`      | `GET /sources`                                   | List or search sources.                                         |
| `ListDatabases`    | `GET /{source}/databases`                        | List or search a source's databases.                            |
| `ListFlows`        | `GET /{source}/flows`                            | List or search a source's flows.                                |
| `SearchFlows`      | `GET /flows`                                     | Search the flows of several sources (all by default) at once, with per-source `failures` and an optional `timeout`. |
| `GetMeta`          | `GET /{source}/{flow}/meta`                      | Flow-level structure (dimensions, attributes).                  |
| `ListDimensions`   | `GET /{source}/{flow}/dimensions`                | List or search a flow's dimensions.                              |
| `ListAttributes`   | `GET /{source}/{flow}/attributes`                | List or search a flow's attributes.                              |
| `ListCodes`        | `GET /{source}/{flow}/codes/{concept}`           | List or search the codes of a dimension or attribute.            |
| `ListAvailability` | `GET /{source}/{flow}/availability`              | Codes that actually occur under a key constraint.                |
| `GetData`          | `GET /{source}/{flow}/data`                      | Fetch observations for a key.                                    |
| `GetDataStream`    | `GET /{source}/{flow}/data:stream`               | Same as `GetData`, streamed observation by observation.          |
| `ListExportFormats` | `GET /export/formats`                           | List the formats available to export data.                       |
| `ExportData`       | `GET /{source}/{flow}/data:export`               | Same as `GetData`, as a file in an export format (`format`, default `csv`; repeatable `property`). |
| `CheckHealth`      | `GET /health`, `GET /{source}/health`            | Check the health (monitor and/or live access) of one, several, or all sources. |
| `ListScriptTargets`   | `GET /script/targets`                         | List the available [script targets]({{< relref "/integration/generate-scripts#targets" >}}). |
| `GenerateDataScript`  | `GET /{source}/{flow}/data:script`            | Generate a script that performs `GetData` (same parameters, plus `target`). |
| `GenerateFlowsScript` | `GET /{source}/flows:script`                  | Generate a script that performs `ListFlows` (same parameters, plus `target`). |

All paths above are relative to `/sdmx-dl/v2`.

### Response format

Every operation returns JSON, except `ExportData`.

`GetData` (`GET /{source}/{flow}/data`) returns the flow reference, the query that was executed, and a `data` array of series.
Each series has a `key`, optional series-level `meta`, and an `obs` array; each observation has a `period`, a `value`, and optional observation-level `meta`:

```json
{
  "ref": "all,EXR,latest",
  "query": { "key": "M.CHF.EUR.SP00.A", "lastNObservations": 2 },
  "data": [{
    "key": "M.CHF.EUR.SP00.A",
    "meta": { "TITLE": "Swiss franc/Euro ECB reference exchange rate", "UNIT": "CHF" },
    "obs": [
      { "period": "2026-07-01T00:00:00/P1M", "value": 0.9255739130434782, "meta": { "OBS_STATUS": "A" } },
      { "period": "2026-08-01T00:00:00/P1M", "value": 0.9361857142857143, "meta": { "OBS_STATUS": "A" } }
    ]
  }],
  "total": 1
}
```

- `query` echoes the request with the [Java library]({{< relref "/api" >}}) names (`startPeriod`, `endPeriod`, `firstNObservations`, `lastNObservations`), which correspond to the `start`, `end`, `firstN`, and `lastN` request parameters.
- `period` is an ISO-8601 interval (`start/duration`); keep the part before `/` if you only need the start date.
- The `detail` parameter controls which parts are filled: `FULL` (default), `DATA_ONLY` (no `meta`), `NO_DATA` (no `obs`), or `SERIES_KEYS_ONLY` (keys only).
- `total` is the number of series before paging: `seriesOffset` and `seriesLimit` page through the series (see [By series]({{< relref "/usage/retrieve#by-series" >}})).
- `firstN`, `lastN` and `seriesLimit` mean no limit when absent or `0`; negative values, as well as a `start` after `end`, are rejected as invalid arguments. Enum values such as `detail` and `maxConfidentiality` are case-insensitive.
- `GetDataStream` (`GET /{source}/{flow}/data:stream`) returns the same series objects as a plain JSON array, without the `ref`/`query` wrapper.
- `ExportData` (`GET /{source}/{flow}/data:export`) returns the data set as a file to download in one of the formats of `ListExportFormats`, e.g. `{"items": [{"format": "csv", "mediaType": "text/csv", "fileExtension": "csv", "properties": ["sdmxdl.persistence.csv.ignoreHeader"], "description": "One row per observation, for spreadsheets"}], "total": 1}`. CSV uses the same columns as the default `fetch data` command: `Series`, `ObsAttributes`, `ObsPeriod`, and `ObsValue`. Format-specific options are passed as `property=<name>=<value>`; set `sdmxdl.persistence.csv.ignoreHeader=true` to omit the CSV header. Over gRPC, the content is returned as bytes with its `mediaType` and `fileExtension`.
- Listing operations (`/sources`, `/{source}/flows`, `/{source}/{flow}/dimensions`, `/{source}/{flow}/codes/{concept}`, …) return an object with the matching entries in `items` and their number before paging in `total`, e.g. `{"items": [{"id": "A", "name": "Annual"}, {"id": "Q", "name": "Quarterly"}], "total": 2}`. Use `offset` with `maxResults` to page through them. With a `query`, `scores` gives the relevance of each item, in the same order, from 1 (best) down to 0 (excluded).
- Empty fields are omitted from JSON responses: an empty list has no `items` and a `total` of `0` is omitted, so default them (e.g. `payload.get("items", [])`).
- `ListAvailability` returns one item per selected dimension, with its id and codes, e.g. `{"items": [{"dimension": "FREQ", "codes": [{"id": "A", "name": "Annual"}]}], "total": 1}`. Its `dimension` parameter takes a dimension id, a zero-based index, nothing for the first wildcard dimension of the `key`, or `*` for every dimension (see [Availability]({{< relref "/usage/browse#availability" >}})).
- Script operations return the generated script, without executing it: `{"target": "r/rest", "fileExtension": "R", "mediaType": "text/x-r", "content": "...", "warnings": []}`. With `format=raw`, or an `Accept` header that prefers `text/plain` or `application/octet-stream`, they return the script itself as a file to download. See [Generate scripts]({{< relref "/integration/generate-scripts" >}}) for their options (`cliLauncher`, `restEndpoint`, `outputFile`, `property`, `format`).
- Errors are returned as [problem details](https://www.rfc-editor.org/rfc/rfc9457) (`application/problem+json`) with an extra `reason` (`INVALID_ARGUMENT`, `RESOURCE_NOT_FOUND`, `TOO_MANY_SERIES`, `UPSTREAM_HTTP_ERROR`, `UPSTREAM_TIMEOUT`, `UPSTREAM_UNREACHABLE`, `UPSTREAM_ERROR`, `INTERNAL_ERROR`), the `source` when known and the `upstreamStatus` of an upstream HTTP error, e.g. `{"type": "about:blank", "title": "Not Found", "status": 404, "detail": "Missing source 'XYZ'", "reason": "RESOURCE_NOT_FOUND", "source": "XYZ"}`. The gRPC endpoint returns the same information as a status code with an `ErrorInfo` detail (domain `sdmx-dl`).

## MCP endpoint

The [Model Context Protocol](https://modelcontextprotocol.io/) (MCP) endpoint lets AI assistants and agents explore sources, flows and data through a set of read-only tools.

It shares the same HTTP port as the [REST endpoint](#rest-endpoint) (default `4559`), on path `/mcp` (streamable HTTP transport).

A few things to keep in mind:

- Only sources marked as **public** are exposed; restricted/private sources are hidden.
- It is **read-only**: there is no way to modify configuration or state through it.
- Some fields are truncated or simplified to save tokens (for example, flow descriptions are capped in length, and metadata is returned as a skeleton without the codes of coded dimensions).
- List and search are unified: every listing tool accepts an optional `query`. When `query` is empty, entries are returned in their natural order (sorted or as defined) and truncated to `maxResults`. When `query` is non-empty, entries are ranked by relevance (hybrid BM25 + trigram search) and limited to `maxResults`. By default, `maxResults` returns everything without query and the 10 best matches with a query; `0` means no limit. The MCP tools always default to 10. The result gives the number of matches in `total` and an `offset` skips the first entries, to page through them. With a query, `scores` gives the relevance of each entry (1 = best).

Available tools:

| Tool               | Description                                                          |
|--------------------|-----------------------------------------------------------------------|
| `about`            | Get the name and version of sdmx-dl.                                   |
| `listSources`      | List or search available sources.                                      |
| `listDatabases`    | List or search the databases of a source.                              |
| `listFlows`        | List or search the flows (datasets) of a source.                       |
| `searchFlows`      | Search the flows (datasets) of several public sources at once.         |
| `listDimensions`   | List or search the dimensions of a flow's structure.                   |
| `listAttributes`   | List or search the attributes of a flow's structure.                   |
| `getMeta`          | Get the structure (dimensions, attributes) skeleton of a flow.         |
| `listCodes`        | List or search the codes of a dimension or attribute.                  |
| `listAvailability` | Get the codes that actually occur for a dimension (or every one) under a key. |
| `getData`          | Fetch data series for a flow, optionally filtered by key/period.       |
| `checkHealth`      | Diagnose the health of a single source (monitor and/or live access).   |
| `listScriptTargets`   | List the available script targets.                                  |
| `generateDataScript`  | Generate a ready-to-run script that fetches data (not executed).    |
| `generateFlowsScript` | Generate a ready-to-run script that lists flows (not executed).     |

The typical workflow is: find a source (`listSources`) → find a flow (`listFlows`, or `searchFlows` when the source is unknown) → inspect its dimensions/attributes (`getMeta` or `listDimensions`/`listAttributes`) → resolve dimension codes (`listCodes`) → fetch data (`getData`, preferring the structured `dimensions` map over a positional `key`).

Call example using [curl](https://curl.se/) against the streamable HTTP transport:
```shell
curl -X POST -H "Content-Type: application/json" -H "Accept: application/json, text/event-stream" localhost:4559/mcp --data "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/call\",\"params\":{\"name\":\"listSources\"}}"
```

Most MCP clients (e.g. IDE assistants) support configuring a remote MCP server by URL directly, without needing curl.

