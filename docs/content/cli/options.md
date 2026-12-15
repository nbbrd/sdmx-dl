---
title: "Options"
weight: 4
---

An option has the following caracteristics:
- it has a name prefixed by two hyphens (e.g. `--version`).
- it may have a shortcut prefixed by one hyphen (e.g. `-h` is a shortcut of `--help`).
- it is case-sensitive

Shortcuts can be grouped behind one hyphen (e.g. `-vh` is equivalent to `-v -h`).

The options default values are system-independent.

## Common

General-purpose options used by various commands.

| Name                                                        | Shortcut | Parameter | Description                         |
|-------------------------------------------------------------|----------|-----------|-------------------------------------|
| <a id="verbose" href="#verbose">`--verbose`</a>             | `-v`     | -         | Enable verbose mode.                |
| <a id="explain" href="#explain">`--explain`</a>             | -        | -         | Show execution plan on stderr.      |
| <a id="help" href="#help">`--help`</a>                      | `-h`     | -         | Show this help message and exit.    |
| <a id="version" href="#version">`--version`</a>             | `-V`     | -         | Print version information and exit. |
| <a id="no-parallel" href="#no-parallel">`--no-parallel`</a> | -        | -         | Disable parallel execution.         |
| <a id="sort" href="#sort">`--sort`</a>                      | -        | -         | Sort output by natural order.       |

## SDMX

SDMX-specific options.

| Name                                                  | Shortcut | Parameter                             | Description                                 |
|-------------------------------------------------------|----------|---------------------------------------|---------------------------------------------|
| <a id="sources" href="#sources">`--sources`</a>       | `-s`     | [`<file>`](../datatypes#file)         | File that provides data source definitions. |
| <a id="database" href="#database">`--database`</a>    | `-d`     | [`<database>`](../datatypes#database) | Database reference.                                |
| <a id="languages" href="#languages">`--languages`</a> | `-l`     | [`<langs>`](../datatypes#langs)       | Language priority list.                     |

## Search

Options shared by every `list` subcommand to search/rank results by free text instead of listing everything.
When `--query` is empty (the default), results are returned sorted/unranked instead.

| Name                                                         | Shortcut | Parameter | Description                                                            |
|----------------------------------------------------------------|----------|-----------|--------------------------------------------------------------------------|
| <a id="query" href="#query">`--query`</a>                    | `-q`     | `<query>` | Free-text search query, with typo-tolerant ranking.                    |
| <a id="max-results" href="#max-results">`--max-results`</a>  | `-m`     | `<n>`     | Maximum number of results to return: `0` for no limit; by default, all results without query and the 10 best matches with a query.  |
| <a id="offset" href="#offset">`--offset`</a>                 |          | `<n>`     | Number of matching results to skip before returning results (default: `0`).                                                        |

## Search across sources

Options used by the `search flows` command, which searches several sources at once.

| Name                                                                                 | Shortcut | Parameter                                 | Description                                                                                                  |
|--------------------------------------------------------------------------------------|----------|-------------------------------------------|--------------------------------------------------------------------------------------------------------------|
| <a id="within" href="#within">`--within`</a>                                         | `-w`     | [`<source>,...`](../datatypes#source)     | Comma-separated sources to search (default: every source allowed by `--max-confidentiality`).                |
| <a id="max-confidentiality" href="#max-confidentiality">`--max-confidentiality`</a>  | `-c`     | `<level>`                                 | Maximum confidentiality level of the searched sources: `PUBLIC`, `UNRESTRICTED`, `RESTRICTED`, `CONFIDENTIAL` or `SECRET` (default: `PUBLIC` without `--within`, `SECRET` otherwise). |
| <a id="timeout" href="#timeout">`--timeout`</a>                                      | -        | `<millis>`                                | Maximum time to wait for the sources (default: `0`, meaning no limit); late sources are reported as failures. |

## Description

Options used by `list flows` and `search flows` to clean up the flow `Description` column.

| Name                                                                       | Shortcut | Parameter | Description                                                       |
|-----------------------------------------------------------------------------|----------|-----------|----------------------------------------------------------------------|
| <a id="plain-text" href="#plain-text">`--plain-text`</a>                  | -        | -          | Strip markup (e.g. HTML tags) and collapse whitespace in descriptions. |
| <a id="truncate" href="#truncate">`--truncate`</a>                        | -        | `<length>` | Maximum length of descriptions, truncated with an ellipsis (default: `0`, meaning no limit). |

## Data filtering

Optional filters that reduce the observations returned by the `fetch data` command.
When a data source cannot apply a filter server-side, it is applied client-side after download,
so the result is always consistent (but the download is not necessarily smaller).

| Name                                            | Shortcut | Parameter                          | Description                                     |
|---------------------------------------------------|----------|------------------------------------|-------------------------------------------------|
| <a id="start" href="#start">`--start`</a>       | -        | [`<period>`](../datatypes#period)  | Start period (inclusive), e.g. `2020`.          |
| <a id="end" href="#end">`--end`</a>             | -        | [`<period>`](../datatypes#period)  | End period (inclusive, up to the end of the period), e.g. `2020`. |
| <a id="first-n" href="#first-n">`--first-n`</a> | -        | `<count>`                          | Keep only the first N observations per series (`0`: no limit). |
| <a id="last-n" href="#last-n">`--last-n`</a>    | -        | `<count>`                          | Keep only the last N observations per series (`0`: no limit).  |

When `--first-n` and `--last-n` are combined, the result is the union of the first N and the last N
observations of each series (computed independently after any period filtering).

## Series paging

Optional paging of the series returned by the `fetch data`, `fetch keys`, `fetch meta` and `script data` commands.
Series are sorted by key before paging, so that pages are stable.
When paging is used, the number of series before paging is printed on the standard error, e.g. `Showing series 3-4 of 4`.

| Name                                                              | Shortcut | Parameter  | Description                                             |
|-------------------------------------------------------------------|----------|------------|---------------------------------------------------------|
| <a id="series-offset" href="#series-offset">`--series-offset`</a> | -        | `<offset>` | Number of series to skip, sorted by key (default: `0`). |
| <a id="series-limit" href="#series-limit">`--series-limit`</a>    | -        | `<limit>`  | Maximum number of series to return (default or `0`: no limit). |

## Health

Options used by the `check health` command.

| Name                                                              | Shortcut | Parameter  | Description                                                                                         |
|-------------------------------------------------------------------|----------|------------|-----------------------------------------------------------------------------------------------------|
| <a id="checks" href="#checks">`--checks`</a>                      | `-c`     | `<checks>` | Comma-separated checks: `MONITOR` (third-party monitor, default) and/or `ACCESS` (live request).   |
| <a id="fail-on-issue" href="#fail-on-issue">`--fail-on-issue`</a> | -        | -          | Exit with a non-zero code if any verdict is not `OK`.                                               |

## Script

Options used by the `script` commands to [generate scripts]({{< relref "/integration/generate-scripts" >}}) instead of executing requests.

| Name                                                                | Shortcut | Parameter                       | Description                                                                                         |
|---------------------------------------------------------------------|----------|---------------------------------|-----------------------------------------------------------------------------------------------------|
| <a id="target" href="#target">`--target`</a>                        | `-t`     | `<language/transport>`          | Script target, e.g. `r/rest` (default: `python/cli`); see `script targets` for the available ones. |
| <a id="cli-launcher" href="#cli-launcher">`--cli-launcher`</a>      | -        | `<command>[,<command>...]`      | Command used by the script to launch sdmx-dl, comma-separated (default: `sdmx-dl`).               |
| <a id="rest-endpoint" href="#rest-endpoint">`--rest-endpoint`</a>   | -        | [`<url>`](../datatypes#url)     | Base URI of the web service used by the script (default: `http://localhost:4559/sdmx-dl/v2`).     |
| <a id="script-output" href="#script-output">`--output`</a>          | `-o`     | [`<file>`](../datatypes#file)   | File written by the generated script (default: standard output).                                   |
| <a id="script-file" href="#script-file">`--script-file`</a>         | -        | [`<file>`](../datatypes#file)   | File where the generated script is saved (default: standard output).                               |
| <a id="property" href="#property">`--property`</a>                  | `-P`     | `<name=value>`                  | Generator-specific property of the target (repeatable); see `script targets` for the supported ones. |

## Export

Options used by the `fetch data` command to export the data set in a chosen format.
The output options `-o`, `-z` and `--append` still apply; `--encoding` is ignored because the format defines it.
For CSV export, `-P sdmxdl.persistence.csv.ignoreHeader=true` omits the header.

| Name                                                                | Shortcut | Parameter      | Description                                                                                   |
|---------------------------------------------------------------------|----------|----------------|-----------------------------------------------------------------------------------------------|
| <a id="format" href="#format">`--format`</a>                        | -        | `<format>`     | Export format, e.g. `csv`, `json` or `xlsx` (case-insensitive); see `list formats`.            |
| <a id="export-property" href="#export-property">`--property`</a>    | `-P`     | `<name=value>` | Format-specific property (repeatable); see `list formats` for the supported ones.             |

## CSV

CSV options used to output content.  
The format is [RFC4180](https://tools.ietf.org/html/rfc4180).

| Name                                               | Shortcut | Parameter                             | Description                           |
|----------------------------------------------------|----------|----------------------------------------|---------------------------------------|
| <a id="output" href="#output">`--output`</a>       | `-o`     | [`<file>`](../datatypes#file)         | Output to a file instead of stdout.   |
| <a id="gzipped" href="#gzipped">`--gzipped`</a>    | `-z`     | -                                     | Compress the output file with gzip.   |
| <a id="append" href="#append">`--append`</a>       | -        | -                                     | Append to the end of the output file. |
| <a id="encoding" href="#encoding">`--encoding`</a> | `-e`     | [`<encoding>`](../datatypes#encoding) | Charset used to encode text.          |

## Network

Network-related options used to deal with performance, proxies, security and authentication.

| Name                                                                   | Shortcut | Parameter                              | Description                                                     |
|------------------------------------------------------------------------|----------|----------------------------------------|-----------------------------------------------------------------|
| <a id="auto-proxy" href="#auto-proxy">`--[no-]auto-proxy`</a>          | -        | -                                      | Enable automatic proxy detection.                               |
| <a id="curl" href="#curl">`--[no-]curl`</a>                            | -        | -                                      | Use curl backend instead of JDK.                                |
| <a id="no-default-ssl" href="#no-default-ssl">`--[no-]default-ssl`</a> | -        | -                                      | Disable default truststore.                                     |
| <a id="no-system-ssl" href="#no-system-ssl">`--[no-]system-ssl`</a>    | -        | -                                      | Disable system truststore.                                      |
| <a id="no-cache" href="#no-cache">`--no-cache`</a>                     | -        | -                                      | Disable caching.                                                |
| <a id="no-system-auth" href="#no-system-auth">`--system-auth`</a>      | -        | -                                      | Disable system authentication.                                  |
| <a id="user" href="#user">`--user`</a>                                 | -        | [`<user:password>`](../datatypes#user) | Specify the user and password to use for server authentication. |

