package sdmxdl.provider.dialects.drivers;

import static nbbrd.io.text.BaseProperty.keysOf;
import static org.assertj.core.api.Assertions.*;
import static sdmxdl.DatabaseRef.NO_DATABASE;
import static sdmxdl.Languages.ANY;
import static sdmxdl.provider.dialects.drivers.StatCanDialectDriver.Converter.*;
import static sdmxdl.provider.ri.http.CachingDecoration.HTTP_CACHING_PROPERTY;
import static sdmxdl.provider.ri.http.CookieDecoration.COOKIE_PROPERTY;
import static sdmxdl.provider.ri.http.DumpingDecoration.DUMP_FOLDER_PROPERTY;
import static sdmxdl.provider.ri.http.RateLimitingDecoration.RATE_LIMITING_PROPERTY;
import static sdmxdl.provider.ri.http.RetryDecoration.MAX_RETRIES_PROPERTY;
import static sdmxdl.provider.web.DriverProperties.*;
import static tests.sdmxdl.api.SdmxConditions.uniqueObs;
import static tests.sdmxdl.api.SdmxConditions.uniqueSeriesKeys;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import nbbrd.io.Resource;
import nbbrd.io.text.TextParser;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;
import sdmxdl.*;
import sdmxdl.provider.caching.MemCachingSupport;
import sdmxdl.provider.ri.networking.RiNetworking;
import sdmxdl.web.WebSource;
import sdmxdl.web.spi.WebContext;
import tests.sdmxdl.web.spi.DriverAssert;

public class StatCanDialectDriverTest {

    @Test
    public void testCompliance() {
        DriverAssert.assertCompliance(new StatCanDialectDriver());
    }

    @Test
    public void testProperties() {
        assertThat(new StatCanDialectDriver().getDriverPropertyNames())
                .containsExactlyInAnyOrderElementsOf(keysOf(
                        CONNECT_TIMEOUT_PROPERTY,
                        READ_TIMEOUT_PROPERTY,
                        USER_AGENT_PROPERTY,
                        AUTH_SCHEME_PROPERTY,
                        MAX_REDIRECTS_PROPERTY,
                        MAX_RETRIES_PROPERTY,
                        DUMP_FOLDER_PROPERTY,
                        COOKIE_PROPERTY,
                        CACHE_META_TTL_PROPERTY,
                        CACHE_DATA_TTL_PROPERTY,
                        HTTP_CACHING_PROPERTY,
                        RATE_LIMITING_PROPERTY));
    }

    @Test
    public void testConnectionArgs() throws IOException {
        StatCanDialectDriver driver = new StatCanDialectDriver();
        WebSource source = driver.getDefaultSources().iterator().next();
        try (Connection connection = driver.connect(source, ANY, DriverAssert.noOpWebContext())) {
            FlowRef badFlowRef = FlowRef.parse("F_10100001");
            String msg = "Expecting DataflowRef id 'F_10100001' to match pattern 'DF_\\d+'";

            assertThatIllegalArgumentException()
                    .isThrownBy(() -> connection.getMeta(NO_DATABASE, badFlowRef))
                    .withMessageContaining(msg);

            assertThatIllegalArgumentException()
                    .isThrownBy(() -> connection.getData(NO_DATABASE, badFlowRef, Query.ALL))
                    .withMessageContaining(msg);

            assertThatIllegalArgumentException()
                    .isThrownBy(() -> connection.getDataStream(NO_DATABASE, badFlowRef, Query.ALL))
                    .withMessageContaining(msg);
        }
    }

    @Test
    public void testDataTableParseAll() throws IOException {
        TextParser<StatCanDialectDriver.DataTable[]> x =
                TextParser.onParsingReader(StatCanDialectDriver.DataTable::parseAll);

        Assertions.assertThat(x.parseResource(
                        StatCanDialectDriverTest.class, "statcan-datatables.json", StandardCharsets.UTF_8))
                .hasSize(2)
                .contains(
                        new StatCanDialectDriver.DataTable(
                                10100001,
                                "Federal public sector employment reconciliation of Treasury Board of Canada Secretariat, Public Service Commission of Canada and Statistics Canada statistical universes, as at December 31",
                                "Emploi du secteur public fédéral rapprochement des univers statistiques du Secrétariat du Conseil du Trésor du Canada, de la Commission de la fonction publique du Canada et de Statistique Canada, au 31 décembre"),
                        atIndex(0));
    }

    @Nested
    class ConverterTest {

        @Test
        public void testToDataflowRef() {
            assertThat(toDataflowRef(1234)).isEqualTo(FlowRef.of("StatCan", "DF_1234", "1.0"));

            assertThatIllegalArgumentException()
                    .isThrownBy(() -> toDataflowRef(-1))
                    .withMessageContaining("Product ID");
        }

        @Test
        public void testFromDataflowRef() {
            assertThat(fromDataflowRef(FlowRef.of("StatCan", "DF_1234", "1.0"))).isEqualTo(1234);

            assertThat(fromDataflowRef(FlowRef.of("all", "DF_1234", "1.0"))).isEqualTo(1234);

            assertThat(fromDataflowRef(FlowRef.of("StatCan", "DF_1234", "latest")))
                    .isEqualTo(1234);

            assertThatNullPointerException().isThrownBy(() -> fromDataflowRef(null));

            assertThatIllegalArgumentException()
                    .isThrownBy(() -> fromDataflowRef(FlowRef.of("StatCan", "F_1234", "1.0")))
                    .withMessage("Expecting DataflowRef id 'F_1234' to match pattern 'DF_\\d+'");

            assertThatIllegalArgumentException()
                    .isThrownBy(() -> fromDataflowRef(FlowRef.of("tatCan", "DF_1234", "1.0")))
                    .withMessage("Expecting DataflowRef agency 'tatCan' to match pattern 'StatCan|all'");

            assertThatIllegalArgumentException()
                    .isThrownBy(() -> fromDataflowRef(FlowRef.of("StatCan", "DF_1234", "1.")))
                    .withMessage("Expecting DataflowRef version '1.' to match pattern '1\\.0|latest'");

            assertThatIllegalArgumentException()
                    .isThrownBy(() -> fromDataflowRef(FlowRef.of("StatCan", "DF_", "1.0")))
                    .withMessage("Expecting DataflowRef id 'DF_' to match pattern 'DF_\\d+'");

            assertThatIllegalArgumentException()
                    .isThrownBy(() -> fromDataflowRef(FlowRef.of("StatCan", "DF_1234X", "1.0")))
                    .withMessage("Expecting DataflowRef id 'DF_1234X' to match pattern 'DF_\\d+'");

            assertThatIllegalArgumentException()
                    .isThrownBy(() -> fromDataflowRef(FlowRef.of("StatCan", "DF_-1234", "1.0")))
                    .withMessage("Expecting DataflowRef id 'DF_-1234' to match pattern 'DF_\\d+'");
        }

        @Test
        public void testToDataStructureRef() {
            assertThat(toDataStructureRef(1234)).isEqualTo(StructureRef.of("StatCan", "Data_Structure_1234", "1.0"));

            assertThatIllegalArgumentException()
                    .isThrownBy(() -> toDataStructureRef(-1))
                    .withMessageContaining("Product ID");
        }

        @Test
        public void testToSdmxRepository(@TempDir File tmp) throws IOException {
            String fileName = "statcan-10100001.zip";
            File x = tmp.toPath().resolve(fileName).toFile();
            Files.copy(StatCanDialectDriverTest.class.getResourceAsStream(fileName), x.toPath());

            Map<Languages, String> labels = new HashMap<>();
            labels.put(ANY, "Data Structure");
            labels.put(Languages.parse("en"), "Data Structure");
            labels.put(Languages.parse("fr"), "Structure de données");

            for (Map.Entry<Languages, String> label : labels.entrySet()) {
                assertThat(toSdmxRepository(x, 10100001, label.getKey(), NO_EVENT))
                        .satisfies(repo -> {
                            assertThat(repo.getStructures()).singleElement().satisfies(dsd -> {
                                assertThat(dsd.getDimensions()).hasSize(2);
                                assertThat(dsd.getAttributes()).hasSize(8);
                                assertThat(dsd.getName()).startsWith(label.getValue());
                                assertThat(dsd.getRef()).isEqualTo(toDataStructureRef(10100001));
                            });
                            assertThat(repo.getDataSets()).singleElement().satisfies(dataSet -> {
                                assertThat(dataSet.getData()).hasSize(14);
                                assertThat(dataSet.getRef()).isEqualTo(toDataflowRef(10100001));
                            });
                        });
            }
        }

        @Test
        public void testRevisions(@TempDir File tmp) throws IOException {
            String fileName = "statcan-34100158.zip";
            File x = tmp.toPath().resolve(fileName).toFile();
            try (InputStream stream = Resource.newInputStream(StatCanDialectDriverTest.class, fileName)) {
                Files.copy(stream, x.toPath());
            }

            assertThat(toSdmxRepository(x, 34100158, ANY, NO_EVENT)
                            .getDataSets()
                            .get(0)
                            .getData())
                    .has(uniqueSeriesKeys())
                    .have(uniqueObs())
                    .filteredOn(Series::getKey, Key.parse("1"))
                    .singleElement()
                    .satisfies(series -> assertThat(series.getObs())
                            .hasSize(388)
                            .startsWith(obsOf("1990-01-01", "P1M", 276.428))
                            .endsWith(obsOf("2022-04-01", "P1M", 267.330))
                            .filteredOn(Obs::getPeriod, periodOf("2021-07-01", "P1M"))
                            .singleElement()
                            .isEqualTo(obsOf("2021-07-01", "P1M", 274.067)));
        }

        @Test
        public void testRevisionWithPrefixedDimension(@TempDir File tmp) throws IOException {
            File x = copyResource(tmp, "statcan-16100044.zip");
            List<String> events = new ArrayList<>();

            assertThat(toSdmxRepository(x, 16100044, ANY, events::add).getDataSets())
                    .singleElement()
                    .satisfies(dataSet -> assertThat(dataSet.getData())
                            .has(uniqueSeriesKeys())
                            .filteredOn(Series::getKey, Key.parse("1.1.1"))
                            .singleElement()
                            .satisfies(series -> assertThat(series.getObs())
                                    .extracting(Obs::getPeriod)
                                    .containsExactly(
                                            periodOf("2024-01-01", "P1M"),
                                            periodOf("2024-02-01", "P1M"),
                                            periodOf("2024-03-01", "P1M"))));
            assertThat(events).isEmpty();
        }

        @Test
        public void testUnreadableRevision(@TempDir File tmp) throws IOException {
            File x = copyResource(tmp, "statcan-10100001.zip");
            try (FileSystem zip = FileSystems.newFileSystem(x.toPath(), (ClassLoader) null)) {
                Files.write(zip.getPath("10100001_2.xml"), "<Series".getBytes(StandardCharsets.UTF_8));
            }
            List<String> events = new ArrayList<>();

            assertThat(toSdmxRepository(x, 10100001, ANY, events::add).getDataSets())
                    .singleElement()
                    .satisfies(dataSet -> assertThat(dataSet.getData()).hasSize(14));
            assertThat(events).singleElement().asString().startsWith("Skipping unreadable revision '10100001_2.xml'");
        }

        @Test
        public void testStructureOnlyArchive(@TempDir File tmp) throws IOException {
            File x = copyResource(tmp, "statcan-10100001.zip");
            try (FileSystem zip = FileSystems.newFileSystem(x.toPath(), (ClassLoader) null)) {
                Files.delete(zip.getPath("10100001_1.xml"));
            }

            assertThat(toSdmxRepository(x, 10100001, ANY, NO_EVENT)).satisfies(repo -> {
                assertThat(repo.getStructures()).hasSize(1);
                assertThat(repo.getDataSets()).isEmpty();
            });
        }

        @Test
        public void testFixPrefixedDimensions() {
            Structure dsd = Structure.builder()
                    .ref(toDataStructureRef(1))
                    .dimension(Dimension.builder().id("A").name("A").build())
                    .dimension(Dimension.builder().id("B").name("B").build())
                    .primaryMeasureId("OBS_VALUE")
                    .name("dsd")
                    .build();

            assertThat(fixPrefixedDimensions(dsd, Collections.singletonMap("UOM", "1")))
                    .isEmpty();

            assertThat(fixPrefixedDimensions(dsd, Collections.singletonMap("CON_B", "1")))
                    .hasValueSatisfying(fixed -> assertThat(fixed.getDimensions())
                            .extracting(Dimension::getId)
                            .containsExactly("A", "CON_B"));
        }
    }

    private static final Consumer<String> NO_EVENT = ignore -> {};

    private static File copyResource(File tmp, String fileName) throws IOException {
        File result = tmp.toPath().resolve(fileName).toFile();
        try (InputStream stream = Resource.newInputStream(StatCanDialectDriverTest.class, fileName)) {
            Files.copy(stream, result.toPath());
        }
        return result;
    }

    @ParameterizedTest
    @CsvFileSource(resources = "StatCanDialectDriverTest.csv", useHeadersInDisplayName = true)
    @Tag("webQueries")
    public void testBuiltinSources(
            String source,
            String flow,
            String key,
            int minFlowCount,
            int dimCount,
            int minSeriesCount,
            int minObsCount,
            String details)
            throws IOException {
        DriverAssert.assertBuiltinSource(
                new StatCanDialectDriver(),
                DriverAssert.SourceQuery.builder()
                        .source(source)
                        .dataRequest(
                                DataRequest.builder().flowOf(flow).keyOf(key).build())
                        .minFlowCount(minFlowCount)
                        .dimCount(dimCount)
                        .minSeriesCount(minSeriesCount)
                        .minObsCount(minObsCount)
                        .build(),
                context);
    }

    private final WebContext context = WebContext.builder()
            .caching(MemCachingSupport.builder().id("local").build())
            .networking(new RiNetworking())
            .onEvent(source -> DriverAssert.eventOf(source, System.out::println))
            .build();

    private static TimeInterval periodOf(String localDate, String duration) {
        return TimeInterval.of(LocalDate.parse(localDate).atStartOfDay(), Duration.parse(duration));
    }

    private static Obs obsOf(String localDate, String duration, double value) {
        return Obs.builder().period(periodOf(localDate, duration)).value(value).build();
    }
}
