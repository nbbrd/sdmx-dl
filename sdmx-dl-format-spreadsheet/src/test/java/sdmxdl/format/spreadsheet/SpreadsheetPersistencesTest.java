package sdmxdl.format.spreadsheet;

import static java.nio.charset.StandardCharsets.UTF_8;
import static java.util.Collections.emptyMap;
import static java.util.Collections.singletonList;
import static java.util.Collections.singletonMap;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIOException;
import static tests.sdmxdl.api.RepoSamples.DATA_SET;
import static tests.sdmxdl.api.RepoSamples.FLOW_REF;
import static tests.sdmxdl.api.RepoSamples.META_SET;
import static tests.sdmxdl.api.RepoSamples.OBS1;
import static tests.sdmxdl.api.RepoSamples.S1;
import static tests.sdmxdl.api.RepoSamples.S3;

import ec.util.spreadsheet.Book;
import ec.util.spreadsheet.BookFactoryLoader;
import ec.util.spreadsheet.Sheet;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.ZoneId;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import sdmxdl.DataSet;
import sdmxdl.Series;
import sdmxdl.ext.FileFormat;
import sdmxdl.ext.Persistence;
import tests.sdmxdl.ext.PersistenceAssert;

public class SpreadsheetPersistencesTest {

    private static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    @Test
    public void testCompliance() {
        assertThat(getProviders()).allSatisfy(PersistenceAssert::assertCompliance);
    }

    @Test
    public void testProviders() {
        assertThat(getProviders())
                .extracting(Persistence::getPersistenceId)
                .containsExactlyInAnyOrder("XLSX", "ODS", "XMLSS", "HTML", "MD");

        assertThat(getProviders())
                .extracting(Persistence::getDataSetFormatInfoOrNull)
                .allSatisfy(info -> {
                    assertThat(info.isFormattingSupported()).isTrue();
                    assertThat(info.isParsingSupported()).isFalse();
                });
    }

    @Test
    public void testPersistenceId() {
        assertThat(SpreadsheetPersistences.getPersistenceId(XLSX, ".xlsx")).isEqualTo("XLSX");
        assertThat(SpreadsheetPersistences.getPersistenceId("text/markdown", ".md"))
                .isEqualTo("MD");
        assertThat(SpreadsheetPersistences.getPersistenceId("application/xml", ".xml"))
                .isEqualTo("XMLSS");
        assertThat(SpreadsheetPersistences.getPersistenceId("x/y", ".a-b")).isEqualTo("A_B");
    }

    @Test
    public void testXlsxContent(@TempDir Path temp) throws IOException {
        DataSet data = DATA_SET.toBuilder()
                .clearData()
                .series(S3)
                .series(S1)
                .series(Series.builder()
                        .key(S3.getKey())
                        .obs(OBS1.toBuilder()
                                .value(Double.NaN)
                                .meta("OBS_STATUS", "M")
                                .build())
                        .build())
                .build();

        Path file = temp.resolve("data.xlsx");
        Files.write(file, format(getProvider("XLSX"), data));

        try (Book book = getXlsxReader().load(file)) {
            Sheet sheet = book.getSheet(0);
            assertThat(sheet.getName()).isEqualTo(FLOW_REF.getId());
            assertThat(sheet.getRowCount()).isEqualTo(5);
            assertThat(sheet.getCellValue(0, 0)).isEqualTo("Series");
            assertThat(sheet.getCellValue(0, 3)).isEqualTo("ObsValue");
            assertThat(sheet.getCellValue(1, 0)).isEqualTo("M.BE.INDUSTRY");
            assertThat(sheet.getCellValue(1, 2))
                    .isEqualTo(Date.from(OBS1.getPeriod()
                            .getStart()
                            .atZone(ZoneId.systemDefault())
                            .toInstant()));
            assertThat(sheet.getCellValue(1, 3)).isEqualTo(Math.PI);
            assertThat(sheet.getCellValue(4, 1)).isEqualTo("OBS_STATUS=M");
            assertThat(sheet.getCell(4, 3)).isNull();
        }
    }

    @Test
    public void testTextContent() throws IOException {
        assertThat(new String(format(getProvider("MD"), DATA_SET), UTF_8))
                .contains("Series", "ObsAttributes", "ObsPeriod", "ObsValue")
                .contains("2010-01-01T00:00:00", "3.141592653589793")
                .containsSubsequence("M.BE.INDUSTRY", "M.FR.INDUSTRY");
    }

    @Test
    public void testStoreFailure() {
        Persistence persistence = SpreadsheetPersistences.create("x/y", new FailingFactory());
        assertThatIOException()
                .isThrownBy(() -> format(persistence, DATA_SET))
                .withCauseInstanceOf(IllegalStateException.class);
    }

    private static List<Persistence> getProviders() {
        return new SpreadsheetPersistences().getProviders().collect(Collectors.toList());
    }

    private static Persistence getProvider(String id) {
        return getProviders().stream()
                .filter(persistence -> persistence.getPersistenceId().equals(id))
                .findFirst()
                .orElseThrow(IllegalStateException::new);
    }

    private static byte[] format(Persistence persistence, DataSet data) throws IOException {
        FileFormat<DataSet> format = persistence.getDataSetFormat(META_SET, emptyMap());
        ByteArrayOutputStream result = new ByteArrayOutputStream();
        format.formatStream(data, result);
        return result.toByteArray();
    }

    // loads from a file because streaming fails on zip data descriptors
    private static Book.Factory getXlsxReader() {
        return BookFactoryLoader.load().stream()
                .filter(Book.Factory::canLoad)
                .filter(factory -> factory.getExtensionsByMediaType().containsKey(XLSX))
                .findFirst()
                .orElseThrow(IllegalStateException::new);
    }

    private static final class FailingFactory extends Book.Factory {

        @Override
        public String getName() {
            return "Failing";
        }

        @Override
        public boolean canStore() {
            return true;
        }

        @Override
        public Map<String, List<String>> getExtensionsByMediaType() {
            return singletonMap("x/y", singletonList(".xy"));
        }

        @Override
        public boolean accept(File pathname) {
            return false;
        }

        @Override
        public Book load(InputStream stream) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void store(OutputStream stream, Book book) {
            throw new IllegalStateException("Too many rows");
        }
    }
}
