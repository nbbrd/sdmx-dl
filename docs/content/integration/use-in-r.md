---
title: "Use in R"
weight: 5
aliases:
  - /orchestration/use-in-r/
---

Automate **sdmx-dl** from R when you want to blend discovery or retrieval with analysis, plotting, or reporting.
Two common approaches are to call the CLI from R, or to query the local/remote web service directly.

{{< tabs "use-r-script" >}}

{{< tab "CLI" >}}

If `sdmx-dl` is on your `PATH`, R can launch it and then read the generated CSV:

```r
outfile <- tempfile(fileext = ".csv")

system2(
  command = "sdmx-dl",
  args = c("fetch", "data", "ECB", "EXR", "M.CHF.EUR.SP00.A", "--last-n", "12", "-o", outfile)
)

dat <- read.csv(outfile, check.names = FALSE)
head(dat)
```

This is convenient when you already use the CLI interactively and want your R script to reuse the same commands.
{{< /tab >}}

{{< tab "REST" >}}

If the web service is running, R can read its CSV export directly, without any extra package:

```r
url <- paste0(
  "http://localhost:4559/sdmx-dl/v2/ECB/EXR/data:export",
  "?format=csv&key=M.CHF.EUR.SP00.A&lastN=12"
)

dat <- read.csv(url, check.names = FALSE, fileEncoding = "UTF-8")

head(dat)
```

Discovery endpoints such as `sources`, `flows`, or `dimensions` still return JSON:

```r
library(jsonlite)

sources <- fromJSON("http://localhost:4559/sdmx-dl/v2/sources")
head(sources$items)
```
{{< /tab >}}

{{< /tabs >}}

## Generate these scripts

sdmx-dl can [generate]({{< relref "/integration/generate-scripts" >}}) the scripts above for any request:

```shell
sdmx-dl script data ECB EXR M.CHF.EUR.SP00.A --last-n 12 -t r/cli
sdmx-dl script data ECB EXR M.CHF.EUR.SP00.A --last-n 12 -t r/rest
```

## Notes

- Both data examples read CSV. Use `jsonlite::fromJSON(...)` for REST discovery calls.
- The CLI approach is usually simplest when `sdmx-dl` is already installed and configured on the machine running the script.
- The REST approach is often better when the script runs on another machine, or when you want several R processes to share one long-lived sdmx-dl service.
- If you need a richer workflow, combine discovery calls first (for example `list sources`, `list flows`, or `list dimensions`) and then build the final data request in R.

## Related features

- [Discover sources]({{< relref "/usage/discover#sources" >}})
- [Retrieve data]({{< relref "/usage/retrieve#data" >}})
- [Web service]({{< relref "/ws" >}})

