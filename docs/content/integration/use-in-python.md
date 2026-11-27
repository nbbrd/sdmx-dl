---
title: "Use in Python"
weight: 6
---

Automate **sdmx-dl** from a plain Python script, using only the standard library.
This is a good fit for scheduled jobs and data pipelines; for interactive analysis with pandas, see [Use in Jupyter]({{< relref "/integration/use-in-jupyter" >}}).

{{< tabs "use-in-python" >}}

{{< tab "CLI" >}}

If `sdmx-dl` is on your `PATH`, a script can run it with `subprocess` and forward its CSV output directly:

```python
import subprocess

subprocess.run(
    ["sdmx-dl", "fetch", "data", "ECB", "EXR", "M.CHF.EUR.SP00.A", "--last-n", "12"],
    check=True,
)
```
{{< /tab >}}

{{< tab "REST" >}}

If the web service is running, a script can download the same CSV with `urllib`:

```python
import contextlib
import shutil
import sys
import urllib.parse
import urllib.request

params = urllib.parse.urlencode({"format": "csv", "key": "M.CHF.EUR.SP00.A", "lastN": 12})
with urllib.request.urlopen(f"http://localhost:4559/sdmx-dl/v2/ECB/EXR/data:export?{params}") as response:
    with contextlib.nullcontext(sys.stdout.buffer) as output:
        shutil.copyfileobj(response, output)
```
{{< /tab >}}

{{< /tabs >}}

## Generate these scripts

sdmx-dl can [generate]({{< relref "/integration/generate-scripts" >}}) the scripts above for any request:

```shell
sdmx-dl script data ECB EXR M.CHF.EUR.SP00.A --last-n 12 -t python/cli
sdmx-dl script data ECB EXR M.CHF.EUR.SP00.A --last-n 12 -t python/rest
```

## Notes

- Both examples use only the standard library; swap in `requests` or `pandas` if they're already part of your project.
- `check=True` raises `subprocess.CalledProcessError` when `sdmx-dl` fails, and `urlopen` raises `urllib.error.HTTPError` on HTTP errors, so failures stop the script instead of producing empty output.
- **Windows launcher**: `subprocess` doesn't resolve `.bat`/`.cmd` launchers from a bare command name; use the full path to the launcher, or call the jar with `["java", "-jar", "path/to/sdmx-dl-cli-bin.jar", ...]`.
- The REST approach is often better when the script runs on another machine than sdmx-dl, or when several scripts share one long-lived service and its cache.

## Related features

- [Retrieve data]({{< relref "/usage/retrieve#data" >}})
- [Use in Jupyter]({{< relref "/integration/use-in-jupyter" >}})
- [Web service]({{< relref "/ws" >}})
