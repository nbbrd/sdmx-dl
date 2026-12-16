package sdmxdl.provider.px.drivers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIOException;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static sdmxdl.provider.px.drivers.PxWebDriver.LANGUAGES_PROPERTY;
import static sdmxdl.provider.px.drivers.PxWebDriver.PxWebConnectionFactory.getCachedClientBaseURI;
import static sdmxdl.provider.px.drivers.PxWebDriver.PxWebConnectionFactory.getFullEndpoint;
import static tests.sdmxdl.api.RepoSamples.*;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import lombok.NonNull;
import nbbrd.io.http.HttpClient;
import nbbrd.io.http.HttpHeaders;
import nbbrd.io.http.HttpRequest;
import nbbrd.io.http.HttpResponse;
import nbbrd.io.net.MediaType;
import org.junit.jupiter.api.Test;
import sdmxdl.*;
import sdmxdl.format.DataCursor;
import sdmxdl.provider.Marker;
import sdmxdl.provider.TypedId;
import sdmxdl.provider.caching.MemCache;
import sdmxdl.provider.caching.MemCachingSupport;
import sdmxdl.provider.web.SingleNetworkingSupport;
import sdmxdl.web.WebSource;
import sdmxdl.web.spi.WebContext;

public class PxWebClientLanguagesTest {

    private static final Languages EN = Languages.parse("en");
    private static final Languages FR = Languages.parse("fr");

    private static WebSource source() {
        return WebSource.builder()
                .id("test")
                .driver("PX_PXWEB")
                .endpointOf("https://example.test/_VERSION_/_LANG_")
                .propertyOf(LANGUAGES_PROPERTY, "en,fr")
                .build();
    }

    @Test
    public void cacheUsesRequestLanguageAndForwardsDataAndPing() throws IOException {
        AtomicInteger calls = new AtomicInteger();
        PxWebClient delegate = new PxWebClient() {
            public Marker getMarker() {
                return Marker.parse("test");
            }

            public @org.jspecify.annotations.NonNull URI ping(@org.jspecify.annotations.NonNull Languages languages) {
                return URI.create("https://example.test/" + languages);
            }

            public @org.jspecify.annotations.NonNull List<Database> getDataBases(
                    @org.jspecify.annotations.NonNull Languages languages) {
                calls.incrementAndGet();
                return Collections.singletonList(new Database(DatabaseRef.parse("db"), languages.toString()));
            }

            public @org.jspecify.annotations.NonNull List<Flow> getTables(
                    @org.jspecify.annotations.NonNull String dbId,
                    @org.jspecify.annotations.NonNull Languages languages) {
                assertThat(dbId).isEqualTo("db");
                calls.incrementAndGet();
                return Collections.singletonList(
                        FLOW.toBuilder().name(languages.toString()).build());
            }

            public @org.jspecify.annotations.NonNull Structure getMeta(
                    @org.jspecify.annotations.NonNull String dbId,
                    @org.jspecify.annotations.NonNull String tablePath,
                    @org.jspecify.annotations.NonNull Languages languages) {
                assertThat(dbId).isEqualTo("db");
                assertThat(tablePath).isEqualTo("table");
                calls.incrementAndGet();
                return STRUCT.toBuilder().name(languages.toString()).build();
            }

            public @org.jspecify.annotations.NonNull DataCursor getData(
                    @org.jspecify.annotations.NonNull String dbId,
                    @org.jspecify.annotations.NonNull String tablePath,
                    @org.jspecify.annotations.NonNull Structure dsd,
                    @org.jspecify.annotations.NonNull Key key,
                    @org.jspecify.annotations.NonNull Languages languages)
                    throws IOException {
                assertThat(dbId).isEqualTo("db");
                assertThat(tablePath).isEqualTo("table");
                assertThat(dsd).isSameAs(STRUCT);
                assertThat(key).isEqualTo(Key.ALL);
                throw new IOException(languages.toString());
            }
        };
        WebSource source = source();
        MemCache<DataRepository> cache = MemCache.<DataRepository>builder().build();
        PxWebClient warm = new PxWebClientWithCaching(
                delegate, cache, languages -> getCachedClientBaseURI(source, languages), Duration.ofMinutes(1));
        warm.getDataBases(EN);
        warm.getTables("db", EN);
        warm.getMeta("db", "table", EN);
        AtomicInteger initializations = new AtomicInteger();
        PxWebClient client = new PxWebClientWithCaching(
                new PxWebClientWithLaziness(() -> {
                    initializations.incrementAndGet();
                    return delegate;
                }),
                cache,
                languages -> getCachedClientBaseURI(source, languages),
                Duration.ofMinutes(1));
        client.getDataBases(EN);
        client.getTables("db", EN);
        client.getMeta("db", "table", EN);
        assertThat(initializations).hasValue(0);
        client.getDataBases(FR);
        assertThat(initializations).hasValue(1);
        for (Languages languages : new Languages[] {EN, FR, EN, FR}) {
            assertThat(client.getDataBases(languages))
                    .singleElement()
                    .extracting(Database::getName)
                    .isEqualTo(languages.toString());
            assertThat(client.getTables("db", languages))
                    .singleElement()
                    .extracting(Flow::getName)
                    .isEqualTo(languages.toString());
            assertThat(client.getMeta("db", "table", languages).getName()).isEqualTo(languages.toString());
            assertThat(client.ping(languages)).hasToString("https://example.test/" + languages);
            assertThatIOException()
                    .isThrownBy(() -> client.getData("db", "table", STRUCT, Key.ALL, languages))
                    .withMessage(languages.toString());
        }
        assertThat(calls).hasValue(6);
        assertThat(initializations).hasValue(1);
    }

    @Test
    public void cachedConnectionDoesNotInitializeNetworkOrFetchConfig() throws IOException {
        WebSource source = source();
        MemCachingSupport caching = MemCachingSupport.builder()
                .id("test")
                .repositoriesOf(new ConcurrentHashMap<>())
                .build();
        WebContext context = WebContext.builder()
                .caching(caching)
                .networking(SingleNetworkingSupport.builder()
                        .id("test")
                        .proxySelector(() -> {
                            throw new IllegalStateException("network initialized");
                        })
                        .build())
                .build();
        context.getDriverCache(source)
                .put(
                        TypedId.resolveURI(getCachedClientBaseURI(source, EN), "databases")
                                .toString(),
                        DataRepository.builder()
                                .database(new Database(DatabaseRef.parse("db"), "cached"))
                                .ttl(java.time.Instant.now(), Duration.ofMinutes(1))
                                .build());
        Connection connection = new PxWebDriver.PxWebConnectionFactory().connect(source, EN, context);
        assertThat(connection.getDatabases()).extracting(Database::getName).containsExactly("cached");
        assertThatIllegalStateException().isThrownBy(connection::testConnection).withMessage("network initialized");
    }

    @Test
    public void defaultClientResolvesEndpointPerRequest() throws IOException {
        List<URI> requests = new ArrayList<>();
        HttpClient http = new HttpClient() {
            public @NonNull String getDescription() {
                return "recording";
            }

            public @NonNull HttpResponse send(@NonNull HttpRequest request) {
                requests.add(request.getQuery());
                return new HttpResponse() {
                    public @NonNull MediaType getContentType() {
                        return MediaType.ANY_TYPE;
                    }

                    public long getContentLength() {
                        return 2;
                    }

                    public @NonNull HttpHeaders getHeaders() {
                        return HttpHeaders.EMPTY;
                    }

                    public int getStatusCode() {
                        return 200;
                    }

                    public @NonNull InputStream getBody() {
                        return new ByteArrayInputStream("[]".getBytes(StandardCharsets.UTF_8));
                    }

                    public void close() {}
                };
            }
        };
        WebSource source = source();
        PxWebClient client = new PxWebClientImpl(
                Marker.parse("test"),
                languages -> getFullEndpoint(source, languages),
                http,
                PxWebDriver.TableListing.FLAT);
        assertThat(client.getDataBases(EN)).isEmpty();
        assertThat(client.getDataBases(FR)).isEmpty();
        assertThat(client.ping(FR)).hasToString("https://example.test/v1/fr?config");
        assertThat(requests)
                .extracting(URI::toString)
                .containsExactly(
                        "https://example.test/v1/en",
                        "https://example.test/v1/fr",
                        "https://example.test/v1/fr?config");
    }
}
