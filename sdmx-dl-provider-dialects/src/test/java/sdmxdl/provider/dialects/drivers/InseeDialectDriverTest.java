package sdmxdl.provider.dialects.drivers;

import static java.nio.charset.StandardCharsets.UTF_8;
import static nbbrd.io.text.BaseProperty.keysOf;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIOException;
import static sdmxdl.format.time.StandardReportingFormat.REPORTING_QUARTER;
import static sdmxdl.format.time.StandardReportingFormat.REPORTING_SEMESTER;
import static sdmxdl.format.time.TimeFormats.IGNORE_ERROR;
import static sdmxdl.provider.dialects.drivers.InseeDialectDriver.NO_COMMA_ENCODING_PROPERTY;
import static sdmxdl.provider.dialects.drivers.InseeDialectDriver.REPORTING_TWO_MONTH;
import static sdmxdl.provider.ri.http.CachingDecoration.HTTP_CACHING_PROPERTY;
import static sdmxdl.provider.ri.http.CookieDecoration.COOKIE_PROPERTY;
import static sdmxdl.provider.ri.http.DumpingDecoration.DUMP_FOLDER_PROPERTY;
import static sdmxdl.provider.ri.http.RateLimitingDecoration.RATE_LIMITING_PROPERTY;
import static sdmxdl.provider.ri.http.RetryDecoration.MAX_RETRIES_PROPERTY;
import static sdmxdl.provider.web.DriverProperties.*;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.time.Year;
import java.time.YearMonth;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;
import lombok.NonNull;
import nbbrd.io.FileParser;
import nbbrd.io.Resource;
import nbbrd.io.text.Parser;
import nbbrd.io.xml.Xml;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;
import sdmxdl.*;
import sdmxdl.format.DataCursor;
import sdmxdl.format.ObsParser;
import sdmxdl.format.time.*;
import sdmxdl.provider.DataRef;
import sdmxdl.provider.Marker;
import sdmxdl.provider.caching.MemCachingSupport;
import sdmxdl.provider.ri.networking.RiNetworking;
import sdmxdl.provider.web.RestClient;
import sdmxdl.web.spi.WebContext;
import tests.sdmxdl.api.RepoSamples;
import tests.sdmxdl.web.spi.DriverAssert;

public class InseeDialectDriverTest {

    @Test
    public void testCompliance() {
        DriverAssert.assertCompliance(new InseeDialectDriver());
    }

    @Test
    public void testProperties() {
        assertThat(new InseeDialectDriver().getDriverPropertyNames())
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
                        MAX_SERIES_PROPERTY,
                        HTTP_CACHING_PROPERTY,
                        RATE_LIMITING_PROPERTY,
                        NO_COMMA_ENCODING_PROPERTY));
    }

    @Test
    public void testPeriodParser() {
        Parser<ObservationalTimePeriod> x = InseeDialectDriver.EXTENDED_TIME_PARSER;
        assertThat(x.parse("2013")).isEqualTo(GregorianTimePeriod.Year.of(Year.of(2013)));
        assertThat(x.parse("1990-09")).isEqualTo(GregorianTimePeriod.YearMonth.of(YearMonth.of(1990, 9)));
        assertThat(x.parse("2014-Q3"))
                .isEqualTo(ReportingTimePeriod.of(REPORTING_QUARTER, StandardReportingPeriod.parse("2014-Q3")));
        assertThat(x.parse("2012-S2"))
                .isEqualTo(ReportingTimePeriod.of(REPORTING_SEMESTER, StandardReportingPeriod.parse("2012-S2")));
        assertThat(x.parse("2012-B2"))
                .isEqualTo(ReportingTimePeriod.of(REPORTING_TWO_MONTH, StandardReportingPeriod.parse("2012-B2")));
    }

    @Test
    public void testReportingTwoMonth() {
        Parser<ObservationalTimePeriod> x = TimeFormats.onReportingFormat(REPORTING_TWO_MONTH, IGNORE_ERROR);
        assertThat(x.parse("2012-B2"))
                .isEqualTo(ReportingTimePeriod.of(REPORTING_TWO_MONTH, StandardReportingPeriod.parse("2012-B2")))
                .extracting(o -> o.toStartTime(null), Assertions.LOCAL_DATE_TIME)
                .isEqualTo("2012-03-01T00:00:00");
    }

    @Test
    public void testCheckErrorMessage() throws IOException {
        String error = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                + "<mes:Error xmlns:mes=\"m\"><mes:ErrorMessage code=\"510\">"
                + "<com:Text xmlns:com=\"c\">La réponse est trop volumineuse.</com:Text>"
                + "<com:Text xmlns:com=\"c\">/data/IPPI-2005/M...CPF_08-12.INDICE.FM.SO.BRUT.2005</com:Text>"
                + "</mes:ErrorMessage></mes:Error>";
        assertThatIOException()
                .isThrownBy(() -> InseeDialectDriver.checkErrorMessage(streamOf(error)))
                .withMessage("SDMX error 510: La réponse est trop volumineuse.");

        String data = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                + "<message:StructureSpecificData xmlns:message=\"m\"><message:Header/></message:StructureSpecificData>";
        try (InputStream stream = InseeDialectDriver.checkErrorMessage(streamOf(data))) {
            assertThat(new String(Resource.readAllBytes(stream), UTF_8)).isEqualTo(data);
        }
    }

    @Test
    public void testClientDecorator() throws IOException {
        Flow own = RepoSamples.FLOW.toBuilder()
                .ref(FlowRef.of("FR1", "own", "1.0"))
                .build();
        Flow other = RepoSamples.FLOW.toBuilder()
                .ref(FlowRef.of("OTHER", "other", "1.0"))
                .build();
        Codelist empty = Codelist.builder().ref(RepoSamples.CL_REF1).build();
        Structure structure = RepoSamples.STRUCT.toBuilder()
                .clearDimensions()
                .dimension(RepoSamples.DIM1.toBuilder().codelist(empty).build())
                .dimension(RepoSamples.DIM2)
                .build();
        Languages french = Languages.parse("fr");
        AtomicInteger codelistCalls = new AtomicInteger();
        RestClient delegate = new RestClient() {
            @Override
            public @NonNull Marker getMarker() {
                return Marker.parse("test");
            }

            @Override
            public @NonNull List<Flow> getFlows(@NonNull Languages languages) {
                assertThat(languages).isEqualTo(french);
                return Arrays.asList(own, other);
            }

            @Override
            public @NonNull Structure getStructure(@NonNull StructureRef ref, @NonNull Languages languages) {
                assertThat(languages).isEqualTo(french);
                return structure;
            }

            @Override
            public @NonNull Codelist getCodelist(@NonNull CodelistRef ref, @NonNull Languages languages) {
                codelistCalls.incrementAndGet();
                assertThat(ref).isEqualTo(RepoSamples.CL_REF1);
                assertThat(languages).isEqualTo(french);
                return RepoSamples.CL1;
            }

            @Override
            public @NonNull Stream<Series> getData(
                    @NonNull DataRef ref, @NonNull Structure dsd, @NonNull Languages languages) {
                return Stream.empty();
            }

            @Override
            public @NonNull Set<Feature> getSupportedFeatures() {
                return Collections.emptySet();
            }

            @Override
            public boolean isTrailingWildcardsSupported() {
                return true;
            }

            @Override
            public @NonNull Optional<URI> testClient(@NonNull Languages languages) {
                return Optional.empty();
            }
        };
        RestClient client = new InseeDialectDriver.InseeRestClientDecorator(delegate);

        assertThat(client.getFlows(french)).containsExactly(own);
        assertThat(client.getStructure(structure.getRef(), french).getDimensions())
                .containsExactly(RepoSamples.DIM1, RepoSamples.DIM2);
        assertThat(codelistCalls).hasValue(1);
        assertThat(client.isTrailingWildcardsSupported()).isTrue();
    }

    @Test
    public void testDataParserDecorator() throws IOException {
        FileParser<DataCursor> parser = InseeDialectDriver.InseeRestParsers.INSTANCE.getDataParser(
                Xml.APPLICATION_XML_UTF_8, RepoSamples.STRUCT, ObsParser::newDefault);
        String error = "<Error><ErrorMessage code=\"510\"><Text>Too large</Text></ErrorMessage></Error>";
        assertThatIOException()
                .isThrownBy(() -> parser.parseStream(streamOf(error)))
                .withMessage("SDMX error 510: Too large");
        assertThatIOException()
                .isThrownBy(() -> parser.parseStream(() -> streamOf(error)))
                .withMessage("SDMX error 510: Too large");

        String compact =
                "<message:StructureSpecificData xmlns:message=\"http://www.sdmx.org/resources/sdmxml/schemas/v2_1/message\">"
                        + "<message:DataSet><Series FREQ=\"M\" REGION=\"BE\" SECTOR=\"INDUSTRY\">"
                        + "<Obs TIME=\"2020-01\" OBS_VALUE=\"1\"/></Series></message:DataSet></message:StructureSpecificData>";
        try (Stream<Series> series = parser.parseStream(streamOf(compact)).asCloseableStream()) {
            assertThat(series).hasSize(1);
        }
    }

    private static InputStream streamOf(String text) {
        return new ByteArrayInputStream(text.getBytes(UTF_8));
    }

    @ParameterizedTest
    @CsvFileSource(resources = "InseeDialectDriverTest.csv", useHeadersInDisplayName = true)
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
                new InseeDialectDriver(),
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
}
