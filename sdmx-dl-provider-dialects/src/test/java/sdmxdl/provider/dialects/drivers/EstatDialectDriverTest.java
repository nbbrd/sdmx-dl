package sdmxdl.provider.dialects.drivers;

import static java.nio.charset.StandardCharsets.UTF_8;
import static nbbrd.io.text.BaseProperty.keysOf;
import static org.assertj.core.api.Assertions.assertThat;
import static sdmxdl.provider.dialects.drivers.EstatDialectDriver.AsyncDecoration.ASYNC_MAX_RETRIES_PROPERTY;
import static sdmxdl.provider.dialects.drivers.EstatDialectDriver.AsyncDecoration.ASYNC_SLEEP_TIME_PROPERTY;
import static sdmxdl.provider.dialects.drivers.EstatDialectDriver.AsyncDecoration.decompressUndeclaredGzip;
import static sdmxdl.provider.ri.http.CachingDecoration.HTTP_CACHING_PROPERTY;
import static sdmxdl.provider.ri.http.CookieDecoration.COOKIE_PROPERTY;
import static sdmxdl.provider.ri.http.DumpingDecoration.DUMP_FOLDER_PROPERTY;
import static sdmxdl.provider.ri.http.RateLimitingDecoration.RATE_LIMITING_PROPERTY;
import static sdmxdl.provider.ri.http.RetryDecoration.MAX_RETRIES_PROPERTY;
import static sdmxdl.provider.web.DriverProperties.*;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.zip.GZIPOutputStream;
import lombok.NonNull;
import nbbrd.io.http.HttpHeaders;
import nbbrd.io.http.HttpResponse;
import nbbrd.io.net.MediaType;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;
import sdmxdl.DataRequest;
import sdmxdl.format.xml.XmlMediaTypes;
import sdmxdl.provider.caching.MemCachingSupport;
import sdmxdl.provider.ri.networking.RiNetworking;
import sdmxdl.web.spi.WebContext;
import tests.sdmxdl.web.spi.DriverAssert;

public class EstatDialectDriverTest {

    @Test
    public void testCompliance() {
        DriverAssert.assertCompliance(new EstatDialectDriver());
    }

    @Test
    public void testProperties() {
        assertThat(new EstatDialectDriver().getDriverPropertyNames())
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
                        ASYNC_MAX_RETRIES_PROPERTY,
                        ASYNC_SLEEP_TIME_PROPERTY));
    }

    @Test
    public void testTrailingWildcardsSupported() throws IOException {
        assertThat(new EstatDialectDriver.EstatRestClientFactory()
                        .createClient(
                                new EstatDialectDriver()
                                        .getDefaultSources()
                                        .iterator()
                                        .next(),
                                context)
                        .isTrailingWildcardsSupported())
                .isTrue();
    }

    @Test
    public void testDecompressUndeclaredGzip() throws IOException {
        byte[] xml = "<?xml version=\"1.0\"?><root/>".getBytes(UTF_8);
        ByteArrayOutputStream gzip = new ByteArrayOutputStream();
        try (GZIPOutputStream out = new GZIPOutputStream(gzip)) {
            out.write(xml);
        }

        assertThat(readBody(decompressUndeclaredGzip(responseOf(gzip.toByteArray()))))
                .isEqualTo(xml);
        assertThat(readBody(decompressUndeclaredGzip(responseOf(xml)))).isEqualTo(xml);
        assertThat(readBody(decompressUndeclaredGzip(responseOf(new byte[0])))).isEmpty();
    }

    private static byte[] readBody(HttpResponse response) throws IOException {
        try (InputStream body = response.getBody()) {
            ByteArrayOutputStream result = new ByteArrayOutputStream();
            byte[] buffer = new byte[1024];
            int n;
            while ((n = body.read(buffer)) != -1) {
                result.write(buffer, 0, n);
            }
            return result.toByteArray();
        }
    }

    private static HttpResponse responseOf(byte[] body) {
        return new HttpResponse() {
            @Override
            public @NonNull MediaType getContentType() {
                return XmlMediaTypes.GENERIC_DATA_21;
            }

            @Override
            public long getContentLength() {
                return body.length;
            }

            @Override
            public @NonNull HttpHeaders getHeaders() {
                return HttpHeaders.EMPTY;
            }

            @Override
            public int getStatusCode() {
                return 200;
            }

            @Override
            public @NonNull InputStream getBody() {
                return new ByteArrayInputStream(body);
            }

            @Override
            public void close() {}
        };
    }

    @ParameterizedTest
    @CsvFileSource(resources = "EstatDialectDriverTest.csv", useHeadersInDisplayName = true)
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
                new EstatDialectDriver(),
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
