/*
 * Copyright 2018 National Bank of Belgium
 *
 * Licensed under the EUPL, Version 1.1 or - as soon they will be approved
 * by the European Commission - subsequent versions of the EUPL (the "Licence");
 * You may not use this work except in compliance with the Licence.
 * You may obtain a copy of the Licence at:
 *
 * http://ec.europa.eu/idabc/eupl
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the Licence is distributed on an "AS IS" basis,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the Licence for the specific language governing permissions and
 * limitations under the Licence.
 */
package sdmxdl.provider.ri.drivers;

import static nbbrd.io.text.BaseProperty.keysOf;
import static org.assertj.core.api.Assertions.assertThat;
import static sdmxdl.Feature.*;
import static sdmxdl.provider.ri.http.CachingDecoration.HTTP_CACHING_PROPERTY;
import static sdmxdl.provider.ri.http.CookieDecoration.COOKIE_PROPERTY;
import static sdmxdl.provider.ri.http.DumpingDecoration.DUMP_FOLDER_PROPERTY;
import static sdmxdl.provider.ri.http.RateLimitingDecoration.RATE_LIMITING_PROPERTY;
import static sdmxdl.provider.ri.http.RetryDecoration.MAX_RETRIES_PROPERTY;
import static sdmxdl.provider.web.DriverProperties.*;

import java.io.IOException;
import java.util.Set;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;
import sdmxdl.Connection;
import sdmxdl.DataRequest;
import sdmxdl.Feature;
import sdmxdl.Languages;
import sdmxdl.provider.caching.MemCachingSupport;
import sdmxdl.provider.ri.networking.RiNetworking;
import sdmxdl.web.WebSource;
import sdmxdl.web.spi.WebContext;
import tests.sdmxdl.web.spi.DriverAssert;

/**
 * @author Philippe Charles
 */
public class Sdmx21RiDriverTest {

    @Test
    public void testCompliance() {
        DriverAssert.assertCompliance(new Sdmx21RiDriver());
    }

    @Test
    public void testProperties() {
        assertThat(new Sdmx21RiDriver().getDriverPropertyNames())
                .containsExactlyInAnyOrderElementsOf(keysOf(
                        CONNECT_TIMEOUT_PROPERTY,
                        READ_TIMEOUT_PROPERTY,
                        USER_AGENT_PROPERTY,
                        AUTH_SCHEME_PROPERTY,
                        MAX_REDIRECTS_PROPERTY,
                        MAX_RETRIES_PROPERTY,
                        DUMP_FOLDER_PROPERTY,
                        DETAIL_SUPPORTED_PROPERTY,
                        TRAILING_SLASH_PROPERTY,
                        TIME_RANGE_SUPPORTED_PROPERTY,
                        OBS_COUNT_SUPPORTED_PROPERTY,
                        CACHE_META_TTL_PROPERTY,
                        CACHE_DATA_TTL_PROPERTY,
                        MAX_SERIES_PROPERTY,
                        RATE_LIMITING_PROPERTY,
                        HTTP_CACHING_PROPERTY,
                        COOKIE_PROPERTY));
    }

    @Test
    public void testSupportedFeatures() throws IOException {
        Sdmx21RiDriver driver = new Sdmx21RiDriver();
        WebSource base = WebSource.builder()
                .id("x")
                .driver(driver.getDriverId())
                .endpointOf("http://localhost")
                .build();

        assertThat(supportedFeaturesOf(driver, base))
                .containsExactlyInAnyOrder(DATA_QUERY_ALL_KEYWORD, DATA_QUERY_TIME_RANGE, DATA_QUERY_OBS_COUNT);

        assertThat(supportedFeaturesOf(
                        driver,
                        base.toBuilder()
                                .propertyOf(DETAIL_SUPPORTED_PROPERTY, true)
                                .propertyOf(TIME_RANGE_SUPPORTED_PROPERTY, false)
                                .propertyOf(OBS_COUNT_SUPPORTED_PROPERTY, false)
                                .build()))
                .containsExactlyInAnyOrder(DATA_QUERY_ALL_KEYWORD, DATA_QUERY_DETAIL);
    }

    private Set<Feature> supportedFeaturesOf(Sdmx21RiDriver driver, WebSource source) throws IOException {
        try (Connection connection = driver.connect(source, Languages.ANY, context)) {
            return connection.getSupportedFeatures();
        }
    }

    @ParameterizedTest
    @CsvFileSource(resources = "Sdmx21RiDriverTest.csv", useHeadersInDisplayName = true)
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
                new Sdmx21RiDriver(),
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
