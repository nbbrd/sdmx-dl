package sdmxdl.cli;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.data.Index.atIndex;

import _test.CommandWatcher;
import _test.FileSample;
import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import picocli.CommandLine;

public class ListFormatsCommandTest {

    @Test
    public void testContent(@TempDir Path temp) throws IOException {
        CommandLine cmd = new CommandLine(new ListFormatsCommand());
        CommandWatcher watcher = CommandWatcher.on(cmd);

        File out = temp.resolve("out.csv").toFile();

        assertThat(cmd.execute("--no-log", "-o", out.getPath())).isEqualTo(CommandLine.ExitCode.OK);
        assertThat(watcher.getOut()).isEmpty();
        assertThat(watcher.getErr()).isEmpty();

        assertThat(FileSample.readAll(out))
                .contains("Format,MediaType,Extension,Properties,Description", atIndex(0))
                .contains(
                        "csv,text/csv,.csv,sdmxdl.persistence.csv.ignoreHeader,\"One row per observation, for spreadsheets\"")
                .anyMatch(line -> line.startsWith("json,application/json,.json"))
                .noneMatch(line -> line.startsWith("kryo,"));
    }
}
