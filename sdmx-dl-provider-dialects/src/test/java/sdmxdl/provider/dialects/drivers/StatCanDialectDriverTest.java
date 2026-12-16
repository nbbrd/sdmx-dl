package sdmxdl.provider.dialects.drivers;

import static nbbrd.io.text.BaseProperty.keysOf;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static sdmxdl.DatabaseRef.NO_DATABASE;
import static sdmxdl.Languages.ANY;
import static sdmxdl.provider.ri.http.CachingDecoration.HTTP_CACHING_PROPERTY;
import static sdmxdl.provider.ri.http.CookieDecoration.COOKIE_PROPERTY;
import static sdmxdl.provider.ri.http.DumpingDecoration.DUMP_FOLDER_PROPERTY;
import static sdmxdl.provider.ri.http.RateLimitingDecoration.RATE_LIMITING_PROPERTY;
import static sdmxdl.provider.ri.http.RetryDecoration.MAX_RETRIES_PROPERTY;
import static sdmxdl.provider.web.DriverProperties.*;

import java.io.IOException;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;
import sdmxdl.Connection;
import sdmxdl.DataRequest;
import sdmxdl.FlowRef;
import sdmxdl.Query;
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
}
