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
package sdmxdl.provider.dialects.drivers;

import static nbbrd.io.text.BaseProperty.keysOf;
import static org.assertj.core.api.Assertions.assertThat;
import static sdmxdl.Detail.FULL;
import static sdmxdl.Detail.SERIES_KEYS_ONLY;
import static sdmxdl.provider.ri.http.CachingDecoration.HTTP_CACHING_PROPERTY;
import static sdmxdl.provider.ri.http.CookieDecoration.COOKIE_PROPERTY;
import static sdmxdl.provider.ri.http.DumpingDecoration.DUMP_FOLDER_PROPERTY;
import static sdmxdl.provider.ri.http.RateLimitingDecoration.RATE_LIMITING_PROPERTY;
import static sdmxdl.provider.ri.http.RetryDecoration.MAX_RETRIES_PROPERTY;
import static sdmxdl.provider.web.DriverProperties.*;

import java.io.IOException;
import java.net.URI;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;
import sdmxdl.*;
import sdmxdl.provider.DataRef;
import sdmxdl.provider.caching.MemCachingSupport;
import sdmxdl.provider.ri.networking.RiNetworking;
import sdmxdl.web.spi.WebContext;
import tests.sdmxdl.web.spi.DriverAssert;

/**
 * @author Philippe Charles
 */
public class BbkDialectDriverTest {

    @Test
    public void testCompliance() {
        DriverAssert.assertCompliance(new BbkDialectDriver());
    }

    @Test
    public void testProperties() {
        assertThat(new BbkDialectDriver().getDriverPropertyNames())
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
                        RATE_LIMITING_PROPERTY));
    }

    @Test
    public void testQueries() {
        URI endpoint = URI.create("https://api.statistiken.bundesbank.de/rest");

        BbkDialectDriver.BbkQueries queries = BbkDialectDriver.BbkQueries.INSTANCE;

        assertThat(queries.getFlowsQuery(endpoint).build())
                .describedAs("SdmxFix#1 + SdmxFix#2 + SdmxFix#3")
                .hasToString("https://api.statistiken.bundesbank.de/rest/metadata/dataflow/BBK");

        assertThat(queries.getStructureQuery(endpoint, StructureRef.parse("BBK_ERX"))
                        .build())
                .describedAs("SdmxFix#1 + SdmxFix#2")
                .hasToString(
                        "https://api.statistiken.bundesbank.de/rest/metadata/datastructure/BBK/BBK_ERX?references=descendants");

        assertThat(queries.getDataQuery(
                                endpoint,
                                DataRef.of(
                                        FlowRef.parse("BBEX3"),
                                        Query.builder()
                                                .key(Key.parse("M.ISK.EUR+USD.CA.AC.A01"))
                                                .detail(FULL)
                                                .build()),
                                StructureRef.parse("abc"))
                        .build())
                .describedAs("SdmxFix#4")
                .hasToString("https://api.statistiken.bundesbank.de/rest/data/BBEX3/M.ISK.EUR%2BUSD.CA.AC.A01");

        assertThat(queries.getDataQuery(
                                endpoint,
                                DataRef.of(
                                        FlowRef.parse("BBEX3"),
                                        Query.builder()
                                                .key(Key.parse("M.ISK.EUR+USD.CA.AC.A01"))
                                                .detail(SERIES_KEYS_ONLY)
                                                .build()),
                                StructureRef.parse("abc"))
                        .build())
                .describedAs("SdmxFix#5")
                .hasToString(
                        "https://api.statistiken.bundesbank.de/rest/data/BBEX3/M.ISK.EUR%2BUSD.CA.AC.A01?detail=serieskeyonly");

        assertThat(queries.getDataQuery(
                                endpoint,
                                DataRef.of(
                                        FlowRef.parse("BBEX3"),
                                        Query.builder()
                                                .key(Key.parse("M.ISK.EUR+USD.CA.AC.A01"))
                                                .startPeriod(LocalDateTime.of(2025, 1, 1, 0, 0))
                                                .endPeriod(LocalDateTime.of(2025, 6, 1, 0, 0))
                                                .lastNObservations(3)
                                                .build()),
                                StructureRef.parse("abc"))
                        .build())
                .describedAs("SdmxFix#7")
                .hasToString(
                        "https://api.statistiken.bundesbank.de/rest/data/BBEX3/M.ISK.EUR%2BUSD.CA.AC.A01?startPeriod=2025-01-01&endPeriod=2025-06-01&lastNObservations=3");
    }

    @ParameterizedTest
    @CsvFileSource(resources = "BbkDialectDriverTest.csv", useHeadersInDisplayName = true)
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
                new BbkDialectDriver(),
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
