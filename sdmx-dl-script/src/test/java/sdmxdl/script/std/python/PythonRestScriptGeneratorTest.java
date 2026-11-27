package sdmxdl.script.std.python;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import org.junit.jupiter.api.Test;
import sdmxdl.CodesRequest;
import sdmxdl.DataRequest;
import sdmxdl.Detail;
import sdmxdl.FlowsRequest;
import sdmxdl.script.Script;
import sdmxdl.script.ScriptManager;
import sdmxdl.script.ScriptOptions;
import sdmxdl.script.ScriptTarget;

public class PythonRestScriptGeneratorTest {

    private final PythonRestScriptGenerator x = new PythonRestScriptGenerator();

    @Test
    public void testServiceLoader() {
        assertThat(ScriptManager.ofServiceLoader().getTargets()).contains(ScriptTarget.parse("python/rest"));
    }

    @Test
    public void testDataWithSeriesPaging() {
        DataRequest request = DataRequest.builder()
                .flowOf("EXR")
                .seriesOffset(20)
                .seriesLimit(10)
                .build();

        Script script = x.generateScript("ECB", request, ScriptOptions.DEFAULT);

        assertThat(script.getWarnings()).isEmpty();
        assertThat(script.getContent())
                .contains(
                        "params = urllib.parse.urlencode({\"format\": \"csv\", \"seriesOffset\": 20, \"seriesLimit\": 10})\n");
    }

    @Test
    public void testData() {
        DataRequest request = DataRequest.builder()
                .flowOf("EXR")
                .keyOf("M.CHF.EUR.SP00.A")
                .lastNObservations(12)
                .build();

        Script script = x.generateScript("ECB", request, ScriptOptions.DEFAULT);

        assertThat(script.getTarget()).isEqualTo(ScriptTarget.of("python", "rest"));
        assertThat(script.getWarnings()).isEmpty();
        assertThat(script.getContent())
                .isEqualTo("import contextlib\n"
                        + "import shutil\n"
                        + "import sys\n"
                        + "import urllib.parse\n"
                        + "import urllib.request\n"
                        + "\n"
                        + "params = urllib.parse.urlencode({\"format\": \"csv\", \"key\": \"M.CHF.EUR.SP00.A\", \"lastN\": 12})\n"
                        + "with urllib.request.urlopen(f\"http://localhost:4559/sdmx-dl/v2/ECB/EXR/data:export?{params}\") as response:\n"
                        + "    with contextlib.nullcontext(sys.stdout.buffer) as output:\n"
                        + "        shutil.copyfileobj(response, output)\n");
    }

    @Test
    public void testDataWithAllOptions() {
        DataRequest request = DataRequest.builder()
                .databaseOf("db")
                .flowOf("ECB,EXR,1.0")
                .languagesOf("fr")
                .startPeriodOf("2020-02")
                .endPeriodOf("2021")
                .firstNObservations(3)
                .detail(Detail.DATA_ONLY)
                .build();
        ScriptOptions options = ScriptOptions.builder()
                .restEndpointOf("http://example.com/api/")
                .build();

        Script script = x.generateScript("my source", request, options);

        assertThat(script.getWarnings()).isEmpty();
        assertThat(script.getContent())
                .contains(
                        "params = urllib.parse.urlencode({\"format\": \"csv\", \"database\": \"db\", \"languages\": \"fr\", \"start\": \"2020-02\", \"end\": \"2021\", \"firstN\": 3, \"detail\": \"DATA_ONLY\"})\n")
                .contains(
                        "with urllib.request.urlopen(f\"http://example.com/api/my%20source/ECB%2CEXR%2C1.0/data:export?{params}\") as response:\n");
    }

    @Test
    public void testDataOutputFile() {
        Script script = x.generateScript(
                "ECB",
                DataRequest.builder().flowOf("EXR").build(),
                ScriptOptions.builder().outputFile("out\\it's.csv").build());

        assertThat(script.getContent())
                .contains("params = urllib.parse.urlencode({\"format\": \"csv\"})")
                .contains("    with open(\"out\\\\it's.csv\", \"wb\") as output:\n")
                .contains("        shutil.copyfileobj(response, output)\n")
                .doesNotContain("import csv", "import json", "import sys", "import contextlib");
    }

    @Test
    public void testFlows() {
        FlowsRequest request =
                FlowsRequest.builder().plainText(true).truncate(80).build();

        Script script = x.generateScript(
                "ECB", request, ScriptOptions.builder().outputFile("flows.csv").build());

        assertThat(script.getWarnings()).isEmpty();
        assertThat(script.getContent())
                .contains("params = urllib.parse.urlencode({\"plainText\": \"true\", \"truncate\": 80})\n")
                .contains(
                        "with urllib.request.urlopen(f\"http://localhost:4559/sdmx-dl/v2/ECB/flows?{params}\") as response:\n")
                .contains("with open(\"flows.csv\", \"w\", newline=\"\", encoding=\"utf-8\") as output:\n")
                .contains("    writer.writerow([\"Ref\", \"Name\", \"Description\"])\n")
                .contains(
                        "        writer.writerow([item.get(\"ref\", \"\"), item.get(\"name\", \"\"), item.get(\"description\", \"\")])\n");
    }

    @Test
    public void testUnsupported() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> x.generateScript(
                        "ECB",
                        CodesRequest.builder().flowOf("EXR").concept("FREQ").build(),
                        ScriptOptions.DEFAULT));
    }
}
