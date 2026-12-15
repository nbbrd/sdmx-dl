package sdmxdl.cli;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.data.Index.atIndex;

import _test.CommandWatcher;
import _test.FileSample;
import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Collectors;
import java.util.zip.GZIPInputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junitpioneer.jupiter.SetSystemProperty;
import picocli.CommandLine;

public class FetchDataCommandTest {

    @Test
    public void testHelp() {
        CommandLine cmd = new CommandLine(new FetchDataCommand());
        CommandWatcher watcher = CommandWatcher.on(cmd);

        assertThat(cmd.execute()).isEqualTo(CommandLine.ExitCode.USAGE);
        assertThat(watcher.getOut()).isEmpty();
        assertThat(watcher.getErr()).isNotEmpty();
    }

    @SetSystemProperty(key = "enableFileDriver", value = "true")
    @Test
    public void testContent(@TempDir Path temp) throws IOException {
        CommandLine cmd = new CommandLine(new FetchDataCommand());
        CommandWatcher watcher = CommandWatcher.on(cmd);

        File src = FileSample.create(temp);
        File out = temp.resolve("out.csv").toFile();

        assertThat(cmd.execute("sample", "data&struct", "all", "--no-log", "-s", src.getPath(), "-o", out.getPath()))
                .isEqualTo(CommandLine.ExitCode.OK);
        assertThat(watcher.getOut()).isEmpty();
        assertThat(watcher.getErr()).isEmpty();

        assertThat(FileSample.readAll(out))
                .contains("Series,ObsAttributes,ObsPeriod,ObsValue", atIndex(0))
                .contains("A.DEU.1.0.319.0.UBLGE,OBS_STATUS=A,2015-01-01T00:00:00,-.1420473", atIndex(25))
                .hasSize(26);
    }

    @SetSystemProperty(key = "enableRngDriver", value = "true")
    @Test
    public void testDoublePrecisionFormatting(@TempDir Path temp) throws IOException {
        CommandLine cmd = new CommandLine(new FetchDataCommand());
        CommandWatcher watcher = CommandWatcher.on(cmd);

        File out = temp.resolve("out.csv").toFile();

        assertThat(cmd.execute("RNG", "RNG", "all", "--no-log", "-o", out.getPath()))
                .isEqualTo(CommandLine.ExitCode.OK);
        assertThat(watcher.getOut()).isEmpty();
        assertThat(watcher.getErr()).isEmpty();

        assertThat(FileSample.readAll(out))
                .contains("Series,ObsAttributes,ObsPeriod,ObsValue", atIndex(0))
                .contains("D.0,,2010-01-13T00:00:00,4.710274297101627", atIndex(25))
                .hasSize(4540);

        File export = temp.resolve("export.csv").toFile();
        CommandLine exportCmd = new CommandLine(new FetchDataCommand());
        assertThat(exportCmd.execute("RNG", "RNG", "all", "--no-log", "-o", export.getPath(), "--format", "CSV"))
                .isEqualTo(CommandLine.ExitCode.OK);
        assertThat(Files.readAllBytes(export.toPath())).isEqualTo(Files.readAllBytes(out.toPath()));
    }

    @SetSystemProperty(key = "enableFileDriver", value = "true")
    @Test
    public void testPartialKey(@TempDir Path temp) throws IOException {
        File src = FileSample.create(temp);

        assertThat(fetch(temp, src, "A.DEU"))
                .isEqualTo(fetch(temp, src, "A.DEU....."))
                .contains("Series,ObsAttributes,ObsPeriod,ObsValue", atIndex(0))
                .hasSizeGreaterThan(1)
                .allMatch(line -> line.startsWith("Series,") || line.startsWith("A.DEU."));
    }

    @SetSystemProperty(key = "enableFileDriver", value = "true")
    @Test
    public void testAppendAndEncoding(@TempDir Path temp) throws IOException {
        File src = FileSample.create(temp);
        Path out = Files.createFile(temp.resolve("out.csv"));
        String[] args = {
            "sample",
            "data&struct",
            "all",
            "--no-log",
            "-s",
            src.getPath(),
            "-o",
            out.toString(),
            "--append",
            "--encoding",
            "UTF-16LE"
        };

        assertThat(new CommandLine(new FetchDataCommand()).execute(args)).isEqualTo(CommandLine.ExitCode.OK);
        assertThat(new CommandLine(new FetchDataCommand()).execute(args)).isEqualTo(CommandLine.ExitCode.OK);

        List<String> lines = Files.readAllLines(out, StandardCharsets.UTF_16LE);
        assertThat(lines).hasSize(51);
        assertThat(lines.get(0)).isEqualTo("Series,ObsAttributes,ObsPeriod,ObsValue");
        assertThat(lines).filteredOn(line -> line.equals(lines.get(0))).hasSize(1);
    }

    @SetSystemProperty(key = "enableFileDriver", value = "true")
    @Test
    public void testGzipAppend(@TempDir Path temp) throws IOException {
        File src = FileSample.create(temp);
        Path out = temp.resolve("out.csv.gz");
        String[] args = {
            "sample", "data&struct", "all", "--no-log", "-s", src.getPath(), "-o", out.toString(), "--append"
        };

        assertThat(new CommandLine(new FetchDataCommand()).execute(args)).isEqualTo(CommandLine.ExitCode.OK);
        assertThat(new CommandLine(new FetchDataCommand()).execute(args)).isEqualTo(CommandLine.ExitCode.OK);

        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(new GZIPInputStream(Files.newInputStream(out)), StandardCharsets.UTF_8))) {
            List<String> lines = reader.lines().collect(Collectors.toList());
            assertThat(lines).hasSize(51);
            assertThat(lines.get(0)).isEqualTo("Series,ObsAttributes,ObsPeriod,ObsValue");
            assertThat(lines).filteredOn(line -> line.equals(lines.get(0))).hasSize(1);
        }
    }

    @SetSystemProperty(key = "enableFileDriver", value = "true")
    @Test
    public void testExportFormatAppend(@TempDir Path temp) throws IOException {
        File src = FileSample.create(temp);
        Path out = temp.resolve("out.csv");
        String[] args = {
            "sample",
            "data&struct",
            "all",
            "--no-log",
            "-s",
            src.getPath(),
            "-o",
            out.toString(),
            "--append",
            "--format",
            "csv"
        };

        assertThat(new CommandLine(new FetchDataCommand()).execute(args)).isEqualTo(CommandLine.ExitCode.OK);
        assertThat(new CommandLine(new FetchDataCommand()).execute(args)).isEqualTo(CommandLine.ExitCode.OK);

        List<String> lines = Files.readAllLines(out, StandardCharsets.UTF_8);
        assertThat(lines).hasSize(51);
        assertThat(lines.get(0)).isEqualTo("Series,ObsAttributes,ObsPeriod,ObsValue");
        assertThat(lines).filteredOn(line -> line.equals(lines.get(0))).hasSize(1);
    }

    @SetSystemProperty(key = "enableFileDriver", value = "true")
    @Test
    public void testExportFormat(@TempDir Path temp) throws IOException {
        CommandLine cmd = new CommandLine(new FetchDataCommand());
        CommandWatcher watcher = CommandWatcher.on(cmd);

        File src = FileSample.create(temp);
        File out = temp.resolve("out.csv").toFile();
        File defaultOut = temp.resolve("default.csv").toFile();

        assertThat(cmd.execute(
                        "sample", "data&struct", "all", "--no-log", "-s", src.getPath(), "-o", defaultOut.getPath()))
                .isEqualTo(CommandLine.ExitCode.OK);
        assertThat(cmd.execute(
                        "sample",
                        "data&struct",
                        "all",
                        "--no-log",
                        "-s",
                        src.getPath(),
                        "-o",
                        out.getPath(),
                        "--format",
                        "CSV"))
                .isEqualTo(CommandLine.ExitCode.OK);
        assertThat(watcher.getOut()).isEmpty();
        assertThat(watcher.getErr()).isEmpty();

        assertThat(Files.readAllBytes(out.toPath())).isEqualTo(Files.readAllBytes(defaultOut.toPath()));

        File noHeader = temp.resolve("no-header.csv").toFile();
        assertThat(new CommandLine(new FetchDataCommand())
                        .execute(
                                "sample",
                                "data&struct",
                                "all",
                                "--no-log",
                                "-s",
                                src.getPath(),
                                "-o",
                                noHeader.getPath(),
                                "--format",
                                "CSV",
                                "-P",
                                "sdmxdl.persistence.csv.ignoreHeader=true"))
                .isEqualTo(CommandLine.ExitCode.OK);
        assertThat(FileSample.readAll(noHeader))
                .isEqualTo(FileSample.readAll(defaultOut).stream().skip(1).collect(Collectors.toList()));
    }

    @SetSystemProperty(key = "enableFileDriver", value = "true")
    @Test
    public void testSpreadsheetExportFormat(@TempDir Path temp) throws IOException {
        CommandLine cmd = new CommandLine(new FetchDataCommand());
        CommandWatcher watcher = CommandWatcher.on(cmd);

        File src = FileSample.create(temp);
        File out = temp.resolve("out.xlsx").toFile();

        assertThat(cmd.execute(
                        "sample",
                        "data&struct",
                        "all",
                        "--no-log",
                        "-s",
                        src.getPath(),
                        "-o",
                        out.getPath(),
                        "--format",
                        "xlsx"))
                .isEqualTo(CommandLine.ExitCode.OK);
        assertThat(watcher.getErr()).isEmpty();
        assertThat(Files.readAllBytes(out.toPath())).startsWith((byte) 'P', (byte) 'K');
    }

    @SetSystemProperty(key = "enableFileDriver", value = "true")
    @Test
    public void testUnknownExportFormat(@TempDir Path temp) throws IOException {
        CommandLine cmd = new CommandLine(new FetchDataCommand());
        CommandWatcher watcher = CommandWatcher.on(cmd);

        File src = FileSample.create(temp);
        File out = temp.resolve("out.csv").toFile();

        assertThat(cmd.execute(
                        "sample",
                        "data&struct",
                        "all",
                        "--no-log",
                        "-s",
                        src.getPath(),
                        "-o",
                        out.getPath(),
                        "--format",
                        "pdf"))
                .isEqualTo(CommandLine.ExitCode.SOFTWARE);
        assertThat(watcher.getExecutionException())
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("pdf")
                .hasMessageContaining("csv");
    }

    private static List<String> fetch(Path temp, File src, String key) throws IOException {
        CommandLine cmd = new CommandLine(new FetchDataCommand());
        CommandWatcher watcher = CommandWatcher.on(cmd);

        File out = Files.createTempFile(temp, "out", ".csv").toFile();

        assertThat(cmd.execute("sample", "data&struct", key, "--no-log", "-s", src.getPath(), "-o", out.getPath()))
                .isEqualTo(CommandLine.ExitCode.OK);
        assertThat(watcher.getOut()).isEmpty();
        assertThat(watcher.getErr()).isEmpty();

        return FileSample.readAll(out);
    }
}
