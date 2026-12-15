---
title: "Use in Excel"
weight: 4
aliases:
  - /orchestration/use-in-excel/
---

Bring **sdmx-dl** output into Excel when you want lightweight analysis, ad-hoc filtering, or a workbook that non-developers can refresh.
Two common approaches are to import a CSV produced by the CLI, or to connect Excel directly to the REST CSV export.

{{< tabs "use-excel-sheet" >}}

{{< tab "From CLI CSV" >}}

Use the CLI to produce a CSV file, then open or import that file in Excel:

```shell
sdmx-dl fetch data ECB EXR M.CHF.EUR.SP00.A --last-n 12 -o ecb-chf.csv
```

In Excel, open `ecb-chf.csv` directly or use **Data → From Text/CSV**.
To get a workbook with typed dates and numbers instead, add `--format xlsx` and write to `ecb-chf.xlsx`.
This approach works well for scheduled exports, shared folders, or manual refresh workflows.
{{< /tab >}}

{{< tab "From REST" >}}

Excel Power Query can also load CSV directly from the web service.
Create a blank query and use this M script:

```powerquery
let
    Source = Csv.Document(
        Web.Contents(
            "http://localhost:4559",
            [
                RelativePath = "sdmx-dl/v2/ECB/EXR/data:export",
                Query = [format = "csv", key = "M.CHF.EUR.SP00.A", lastN = "12"]
            ]
        ),
        [Delimiter = ",", Encoding = 65001, QuoteStyle = QuoteStyle.Csv]
    ),
    Headers = Table.PromoteHeaders(Source, [PromoteAllScalars = true]),
    TypedColumns = Table.TransformColumnTypes(Headers, {{"ObsValue", type number}}, "en-US")
in
    TypedColumns
```

For discovery endpoints such as `/sources` or `/{source}/flows`, convert the returned JSON list into a table instead.
{{< /tab >}}

{{< /tabs >}}

## Generate this query

sdmx-dl can [generate]({{< relref "/integration/generate-scripts" >}}) the Power Query query above for any request:

```shell
sdmx-dl script data ECB EXR M.CHF.EUR.SP00.A --last-n 12 -t powerquery/rest
```

## Notes

- The CLI route is the simplest option when Excel only needs a file to open or refresh from disk.
- The REST route avoids an intermediate file and lets Power Query refresh directly from a running sdmx-dl service.
- If your workbook is shared, document whether it depends on a local service (`localhost:4559`) or on a remote one available to every user.
- Start with discovery calls if the final dataset is not fixed yet; for example, identify the source and flow first, then wire the final data URL into Excel.

## Related features

- [Discover flows]({{< relref "/usage/discover#flows" >}})
- [Retrieve data]({{< relref "/usage/retrieve#data" >}})
- [Web service]({{< relref "/ws" >}})

