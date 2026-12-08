package sdmxdl.format.csv;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import nbbrd.io.text.Formatter;
import org.junit.jupiter.api.Test;

public class CsvUtilTest {

    @Test
    public void testFromMap() {
        Formatter<Map<Integer, Boolean>> formatter =
                CsvUtil.fromMap(Formatter.onInteger(), Formatter.onBoolean(), ',', '=');

        Map<Integer, Boolean> data = new HashMap<>();
        data.put(1, true);
        data.put(7, false);
        assertThat(formatter.format(data)).isEqualTo("1=true,7=false");

        assertThat(formatter.format(Collections.emptyMap())).isEqualTo("");
    }

    @Test
    public void testFieldLongerThanDefaultLimit() {
        String longValue = String.join("", Collections.nCopies(10_000, "x"));

        assertThat(CsvUtil.DEFAULT_LIST_FORMATTER.format(Arrays.asList("a", longValue)))
                .isEqualTo("a," + longValue);

        assertThat(CsvUtil.DEFAULT_MAP_FORMATTER.format(Collections.singletonMap("k", longValue)))
                .isEqualTo("k=" + longValue);
    }
}
