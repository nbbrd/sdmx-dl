package internal.sdmxdl.cli.ext;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.function.Function;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

public class CsvTableTest {

    @Test
    public void testWriteFieldLongerThanDefaultLimit(@TempDir Path temp) throws IOException {
        String longValue = String.join("", Collections.nCopies(10_000, "x"));

        RFC4180OutputOptions output = new RFC4180OutputOptions();
        output.setFile(temp.resolve("out.csv"));
        output.setEncoding(UTF_8);

        CsvTable.builderOf(String.class)
                .columnOf("Value", Function.identity())
                .build()
                .write(output, Collections.singletonList(longValue));

        assertThat(Files.readAllLines(output.getFile(), UTF_8)).containsExactly("Value", longValue);
    }
}
