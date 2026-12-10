package sdmxdl.provider.dialects.drivers;

import static java.util.Collections.singletonMap;
import static nbbrd.io.text.BaseProperty.keysOf;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIOException;
import static org.assertj.core.api.Assertions.entry;
import static org.assertj.core.api.Assertions.tuple;
import static sdmxdl.provider.dialects.drivers.UisDialectDriver.*;
import static sdmxdl.provider.ri.http.CachingDecoration.HTTP_CACHING_PROPERTY;
import static sdmxdl.provider.ri.http.CookieDecoration.COOKIE_PROPERTY;
import static sdmxdl.provider.ri.http.DumpingDecoration.DUMP_FOLDER_PROPERTY;
import static sdmxdl.provider.ri.http.RateLimitingDecoration.RATE_LIMITING_PROPERTY;
import static sdmxdl.provider.ri.http.RetryDecoration.MAX_RETRIES_PROPERTY;
import static sdmxdl.provider.web.DriverProperties.*;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;
import sdmxdl.*;
import sdmxdl.provider.caching.MemCachingSupport;
import sdmxdl.provider.ri.networking.RiNetworking;
import sdmxdl.web.spi.WebContext;
import tests.sdmxdl.web.spi.DriverAssert;

public class UisDialectDriverTest {

    @Test
    public void testCompliance() {
        DriverAssert.assertCompliance(new UisDialectDriver());
    }

    @Test
    public void testProperties() {
        assertThat(new UisDialectDriver().getDriverPropertyNames())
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
    public void testFlows() throws IOException {
        List<Flow> flows;
        try (Reader reader = open("uis-indicators.json")) {
            flows = Converter.toFlows(Indicator.parseAll(reader));
        }
        assertThat(flows)
                .extracting(Flow::getRef, Flow::getStructureRef, Flow::getName)
                .containsExactly(
                        tuple(
                                FlowRef.of(AGENCY, "20222", VERSION),
                                STRUCTURE_REF,
                                "Technicians (FTE) - Not specified sectors"),
                        tuple(
                                FlowRef.of(AGENCY, "CR.1", VERSION),
                                STRUCTURE_REF,
                                "Completion rate, primary education, both sexes (%)"));
    }

    @Test
    public void testStructure() throws IOException {
        Structure structure;
        try (Reader reader = open("uis-geounits.json")) {
            structure = Converter.toStructure(GeoUnit.parseAll(reader));
        }
        assertThat(structure.getDimensions()).singleElement().satisfies(dimension -> {
            assertThat(dimension.getId()).isEqualTo(GEO_UNIT_ID);
            assertThat(dimension.getCodelist().getCodes())
                    .containsExactly(
                            entry("BEL", "Belgium"),
                            entry("FRA", "France"),
                            entry("GPE: Low income WB FY27, August 2026", "Low income WB FY27, August 2026"));
        });
        assertThat(structure.getAttributes()).extracting(Attribute::getId).containsExactly(MAGNITUDE_ID, QUALIFIER_ID);
        assertThat(structure.getTimeDimensionId()).isEqualTo(TIME_PERIOD_ID);
    }

    @Test
    public void testData() throws IOException {
        FlowRef ref = FlowRef.of(AGENCY, "CR.1", VERSION);
        DataSet dataSet;
        try (Reader reader = open("uis-data.json")) {
            dataSet =
                    Converter.toDataSet(ref, IndicatorDataResponse.parse(reader).getRecordsOrThrow("CR.1"));
        }
        assertThat(dataSet.getData()).extracting(Series::getKey).containsExactly(Key.of("FRA"), Key.of("JAM"));
        assertThat(dataSet.getData())
                .element(1)
                .satisfies(series -> assertThat(series.getObs())
                        .extracting(Obs::getValue, Obs::getMeta)
                        .containsExactly(
                                tuple(0.0, singletonMap(MAGNITUDE_ID, "LOWREL")),
                                tuple(Double.NaN, singletonMap(QUALIFIER_ID, "UIS_EST"))));
    }

    @Test
    public void testDataHint() throws IOException {
        IndicatorDataResponse response;
        try (Reader reader = open("uis-data-hint.json")) {
            response = IndicatorDataResponse.parse(reader);
        }
        assertThatIOException()
                .isThrownBy(() -> response.getRecordsOrThrow("NOPE_XYZ"))
                .withMessage("UIS provides no data for indicator 'NOPE_XYZ': "
                        + "UIS::HINT::001: The indicator could not be found, NOPE_XYZ");
    }

    private static Reader open(String resource) {
        return new InputStreamReader(UisDialectDriverTest.class.getResourceAsStream(resource), StandardCharsets.UTF_8);
    }

    @ParameterizedTest
    @CsvFileSource(resources = "UisDialectDriverTest.csv", useHeadersInDisplayName = true)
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
                new UisDialectDriver(),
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
