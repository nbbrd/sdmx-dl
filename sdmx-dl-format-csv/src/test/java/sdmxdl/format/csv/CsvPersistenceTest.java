package sdmxdl.format.csv;

import static java.nio.charset.StandardCharsets.UTF_8;
import static java.util.Collections.singletonMap;
import static org.assertj.core.api.Assertions.assertThat;
import static sdmxdl.format.csv.CsvPersistence.IGNORE_HEADER_PROPERTY;
import static tests.sdmxdl.api.RepoSamples.DATA_SET;
import static tests.sdmxdl.api.RepoSamples.META_SET;
import static tests.sdmxdl.api.RepoSamples.S1;
import static tests.sdmxdl.api.RepoSamples.S3;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Collections;
import org.junit.jupiter.api.Test;
import sdmxdl.DataSet;
import sdmxdl.ext.FileFormat;
import tests.sdmxdl.ext.PersistenceAssert;

public class CsvPersistenceTest {

    @Test
    public void testCompliance() {
        PersistenceAssert.assertCompliance(new CsvPersistence());
    }

    @Test
    public void testDataFormat() throws IOException {
        FileFormat<DataSet> x = new CsvPersistence().getDataSetFormat(META_SET, Collections.emptyMap());

        assertThat(x.isFormattingSupported()).isTrue();
        assertThat(x.isParsingSupported()).isFalse();
        assertThat(x.getMediaType()).isEqualTo("text/csv");
        assertThat(x.getFileExtension()).isEqualTo(".csv");

        ByteArrayOutputStream output = new ByteArrayOutputStream();
        x.formatStream(DATA_SET, output);
        assertThat(new String(output.toByteArray(), UTF_8))
                .startsWith("Series,ObsAttributes,ObsPeriod,ObsValue\r\n")
                .contains("M.BE.INDUSTRY,,2010-01-01T00:00:00,3.141592653589793");
    }

    @Test
    public void testIgnoreHeaderProperty() throws IOException {
        CsvPersistence persistence = new CsvPersistence();
        assertThat(persistence.getPersistencePropertyNames()).contains(IGNORE_HEADER_PROPERTY.getKey());

        ByteArrayOutputStream output = new ByteArrayOutputStream();
        persistence
                .getDataSetFormat(META_SET, singletonMap(IGNORE_HEADER_PROPERTY.getKey(), "true"))
                .formatStream(DATA_SET, output);
        assertThat(new String(output.toByteArray(), UTF_8))
                .startsWith("M.BE.INDUSTRY,,2010-01-01T00:00:00,3.141592653589793")
                .doesNotContain("Series,ObsAttributes,ObsPeriod,ObsValue");

        output.reset();
        persistence
                .getDataSetFormat(META_SET, singletonMap(IGNORE_HEADER_PROPERTY.getKey(), "invalid"))
                .formatStream(DATA_SET, output);
        assertThat(new String(output.toByteArray(), UTF_8)).startsWith("Series,ObsAttributes,ObsPeriod,ObsValue\r\n");
    }

    @Test
    public void testSeriesAreSortedByKey() throws IOException {
        DataSet data = DATA_SET.toBuilder().clearData().series(S3).series(S1).build();
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        new CsvPersistence().getDataSetFormat(META_SET, Collections.emptyMap()).formatStream(data, output);

        assertThat(new String(output.toByteArray(), UTF_8)).containsSubsequence("M.BE.INDUSTRY,", "M.FR.INDUSTRY,");
    }

    @Test
    public void testMissingTimeDimensionId() throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        new CsvPersistence()
                .getDataSetFormat(
                        META_SET.toBuilder()
                                .structure(META_SET.getStructure().toBuilder()
                                        .timeDimensionId(null)
                                        .build())
                                .build(),
                        Collections.emptyMap())
                .formatStream(DATA_SET, output);

        assertThat(new String(output.toByteArray(), UTF_8))
                .startsWith("Series,ObsAttributes,ObsPeriod,ObsValue\r\n")
                .contains("M.BE.INDUSTRY,,2010-01-01T00:00:00,3.141592653589793");
    }
}
