package sdmxdl.provider.dialects.drivers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static sdmxdl.provider.web.DriverProperties.CACHE_DATA_TTL_PROPERTY;
import static sdmxdl.provider.web.DriverProperties.CACHE_META_TTL_PROPERTY;
import static tests.sdmxdl.api.RepoSamples.*;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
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
import sdmxdl.provider.Marker;
import sdmxdl.provider.caching.MemCachingSupport;
import sdmxdl.provider.web.SingleNetworkingSupport;
import sdmxdl.web.WebSource;
import sdmxdl.web.spi.WebContext;
import tests.sdmxdl.ext.FakeClock;

public class DialectClientLanguagesTest {

    private static final Languages EN = Languages.parse("en");
    private static final Languages FR = Languages.parse("fr");

    @Test
    public void defaultIneClientUsesLanguageInEachRequestPath() throws IOException {
        List<URI> requests = new ArrayList<>();
        IneClient client =
                new IneClientImpl(Marker.parse("test"), URI.create("https://example.test"), http(requests, "[]"));
        Languages spanish = Languages.parse("es");
        client.getOperations(EN);
        client.getTables("IPC", spanish);
        client.ping(spanish);
        assertThat(requests)
                .extracting(URI::toString)
                .containsExactly(
                        "https://example.test/EN/OPERACIONES_DISPONIBLES",
                        "https://example.test/ES/TABLAS_OPERACION/IPC?tip=A",
                        "https://example.test/ES/OPERACIONES_DISPONIBLES");
    }

    @Test
    public void defaultStatCanClientSelectsLanguagePerRequest() throws IOException {
        String json = "[{\"productId\":10100001,\"cubeTitleEn\":\"English\",\"cubeTitleFr\":\"French\"}]";
        StatCanClient client = new StatCanClientImpl(
                Marker.parse("test"), URI.create("https://example.test"), http(new ArrayList<>(), json), null);
        assertThat(client.getFlows(EN))
                .singleElement()
                .extracting(Flow::getName)
                .isEqualTo("English");
        assertThat(client.getFlows(FR))
                .singleElement()
                .extracting(Flow::getName)
                .isEqualTo("French");
    }

    @Test
    public void ineCacheUsesRequestLanguages() throws IOException {
        AtomicInteger calls = new AtomicInteger();
        IneClient delegate = new IneClient() {
            public Marker getMarker() {
                return Marker.parse("test");
            }

            public @org.jspecify.annotations.NonNull List<Database> getOperations(
                    @org.jspecify.annotations.NonNull Languages languages) {
                calls.incrementAndGet();
                return Collections.singletonList(new Database(DatabaseRef.parse("db"), languages.toString()));
            }

            public @org.jspecify.annotations.NonNull List<Flow> getTables(
                    @org.jspecify.annotations.NonNull String opCode,
                    @org.jspecify.annotations.NonNull Languages languages) {
                assertThat(opCode).isEqualTo("db");
                calls.incrementAndGet();
                return Collections.singletonList(
                        FLOW.toBuilder().name(languages.toString()).build());
            }

            public @org.jspecify.annotations.NonNull DataRepository getTable(
                    @org.jspecify.annotations.NonNull String tableId,
                    @org.jspecify.annotations.NonNull Languages languages) {
                assertThat(tableId).isEqualTo("table");
                calls.incrementAndGet();
                return DataRepository.builder().name(languages.toString()).build();
            }

            public @org.jspecify.annotations.NonNull URI ping(@org.jspecify.annotations.NonNull Languages languages) {
                return URI.create("https://example.test/" + languages);
            }
        };
        FakeClock clock = new FakeClock().set(0);
        WebContext context = cachingContext(clock);
        IneDialectDriver driver = new IneDialectDriver();
        WebSource source =
                cachingSource().toBuilder().driver(driver.getDriverId()).build();
        IneDialectDriver.IneClientOnCaching decoration = new IneDialectDriver.IneClientOnCaching();
        IneClient warm = decoration.decorate(delegate, source, context);
        warm.getOperations(EN);
        warm.getTables("db", EN);
        warm.getTable("table", EN);
        try (Connection connection = driver.connect(source, EN, context)) {
            assertThat(connection.getDatabases())
                    .singleElement()
                    .extracting(Database::getName)
                    .isEqualTo(EN.toString());
            assertThatIllegalStateException()
                    .isThrownBy(connection::testConnection)
                    .withMessage("network initialized");
        }
        AtomicInteger initializations = new AtomicInteger();
        IneClient client = decoration.decorate(
                new IneClientWithLaziness(() -> {
                    initializations.incrementAndGet();
                    return delegate;
                }),
                source,
                context);
        client.getOperations(EN);
        client.getTables("db", EN);
        client.getTable("table", EN);
        assertThat(initializations).hasValue(0);
        client.getOperations(FR);
        assertThat(initializations).hasValue(1);
        for (Languages languages : new Languages[] {EN, FR, EN, FR}) {
            assertThat(client.getOperations(languages))
                    .singleElement()
                    .extracting(Database::getName)
                    .isEqualTo(languages.toString());
            assertThat(client.getTables("db", languages))
                    .singleElement()
                    .extracting(Flow::getName)
                    .isEqualTo(languages.toString());
            assertThat(client.getTable("table", languages).getName()).isEqualTo(languages.toString());
            assertThat(client.ping(languages)).hasToString("https://example.test/" + languages);
        }
        assertThat(calls).hasValue(6);
        assertThat(initializations).hasValue(1);
        clock.plus(60000);
        client.getOperations(EN);
        client.getTable("table", EN);
        assertThat(calls).hasValue(7);
        clock.plus(60000);
        client.getTable("table", EN);
        assertThat(calls).hasValue(8);
    }

    @Test
    public void statCanCacheUsesRequestLanguages() throws IOException {
        AtomicInteger calls = new AtomicInteger();
        StatCanClient delegate = new StatCanClient() {
            public Marker getMarker() {
                return Marker.parse("test");
            }

            public @org.jspecify.annotations.NonNull List<Flow> getFlows(
                    @org.jspecify.annotations.NonNull Languages languages) {
                calls.incrementAndGet();
                return Collections.singletonList(
                        FLOW.toBuilder().name(languages.toString()).build());
            }

            public @org.jspecify.annotations.NonNull DataRepository getStructAndData(
                    int productId, @org.jspecify.annotations.NonNull Languages languages) {
                assertThat(productId).isEqualTo(1);
                calls.incrementAndGet();
                return DataRepository.builder().name(languages.toString()).build();
            }

            public @org.jspecify.annotations.NonNull URI ping(@org.jspecify.annotations.NonNull Languages languages) {
                return URI.create("https://example.test/" + languages);
            }
        };
        FakeClock clock = new FakeClock().set(0);
        WebContext context = cachingContext(clock);
        WebSource source = cachingSource();
        StatCanDialectDriver.StatCanClientOnCaching decoration = new StatCanDialectDriver.StatCanClientOnCaching();
        StatCanClient warm = decoration.decorate(delegate, source, context);
        warm.getFlows(EN);
        warm.getStructAndData(1, EN);
        AtomicInteger initializations = new AtomicInteger();
        StatCanClient client = decoration.decorate(
                new StatCanClientWithLaziness(() -> {
                    initializations.incrementAndGet();
                    return delegate;
                }),
                source,
                context);
        client.getFlows(EN);
        client.getStructAndData(1, EN);
        assertThat(initializations).hasValue(0);
        client.getFlows(FR);
        assertThat(initializations).hasValue(1);
        for (Languages languages : new Languages[] {EN, FR, EN, FR}) {
            assertThat(client.getFlows(languages))
                    .singleElement()
                    .extracting(Flow::getName)
                    .isEqualTo(languages.toString());
            assertThat(client.getStructAndData(1, languages).getName()).isEqualTo(languages.toString());
            assertThat(client.ping(languages)).hasToString("https://example.test/" + languages);
        }
        assertThat(calls).hasValue(4);
        assertThat(initializations).hasValue(1);
        clock.plus(60000);
        client.getFlows(EN);
        client.getStructAndData(1, EN);
        assertThat(calls).hasValue(5);
        clock.plus(60000);
        client.getStructAndData(1, EN);
        assertThat(calls).hasValue(6);
    }

    @Test
    public void uisCacheUsesRequestLanguages() throws IOException {
        AtomicInteger calls = new AtomicInteger();
        UisClient delegate = new UisClient() {
            public Marker getMarker() {
                return Marker.parse("test");
            }

            public @org.jspecify.annotations.NonNull List<Flow> getIndicators(
                    @org.jspecify.annotations.NonNull Languages languages) {
                calls.incrementAndGet();
                return Collections.singletonList(
                        FLOW.toBuilder().name(languages.toString()).build());
            }

            public @org.jspecify.annotations.NonNull Structure getStructure(
                    @org.jspecify.annotations.NonNull Languages languages) {
                calls.incrementAndGet();
                return STRUCT.toBuilder().name(languages.toString()).build();
            }

            public @org.jspecify.annotations.NonNull DataSet getData(
                    @org.jspecify.annotations.NonNull String indicatorCode,
                    @org.jspecify.annotations.NonNull Languages languages) {
                assertThat(indicatorCode).isEqualTo("indicator");
                calls.incrementAndGet();
                return DataSet.builder()
                        .ref(FlowRef.of("test", languages.toString(), "1.0"))
                        .build();
            }

            public @org.jspecify.annotations.NonNull URI ping(@org.jspecify.annotations.NonNull Languages languages) {
                return URI.create("https://example.test/" + languages);
            }
        };
        WebContext context = cachingContext(new FakeClock().set(0));
        UisDialectDriver driver = new UisDialectDriver();
        WebSource source =
                cachingSource().toBuilder().driver(driver.getDriverId()).build();
        UisDialectDriver.UisClientOnCaching decoration = new UisDialectDriver.UisClientOnCaching();
        UisClient warm = decoration.decorate(delegate, source, context);
        warm.getIndicators(EN);
        warm.getStructure(EN);
        warm.getData("indicator", EN);
        try (Connection connection = driver.connect(source, EN, context)) {
            assertThat(connection.getFlows(DatabaseRef.NO_DATABASE))
                    .singleElement()
                    .extracting(Flow::getName)
                    .isEqualTo(EN.toString());
            assertThatIllegalStateException()
                    .isThrownBy(connection::testConnection)
                    .withMessage("network initialized");
        }
        AtomicInteger initializations = new AtomicInteger();
        UisClient client = decoration.decorate(
                new UisClientWithLaziness(() -> {
                    initializations.incrementAndGet();
                    return delegate;
                }),
                source,
                context);
        client.getIndicators(EN);
        client.getStructure(EN);
        client.getData("indicator", EN);
        assertThat(initializations).hasValue(0);
        client.getIndicators(FR);
        assertThat(initializations).hasValue(1);
        for (Languages languages : new Languages[] {EN, FR, EN, FR}) {
            assertThat(client.getIndicators(languages))
                    .singleElement()
                    .extracting(Flow::getName)
                    .isEqualTo(languages.toString());
            assertThat(client.getStructure(languages).getName()).isEqualTo(languages.toString());
            assertThat(client.getData("indicator", languages).getRef().getId()).isEqualTo(languages.toString());
            assertThat(client.ping(languages)).hasToString("https://example.test/" + languages);
        }
        assertThat(calls).hasValue(6);
        assertThat(initializations).hasValue(1);
    }

    private static WebContext cachingContext(FakeClock clock) {
        return WebContext.builder()
                .caching(MemCachingSupport.builder()
                        .id("test")
                        .repositoriesOf(new ConcurrentHashMap<>())
                        .clock(clock)
                        .build())
                .networking(SingleNetworkingSupport.builder()
                        .id("test")
                        .proxySelector(() -> {
                            throw new IllegalStateException("network initialized");
                        })
                        .build())
                .build();
    }

    private static WebSource cachingSource() {
        return BASIC_SOURCE.toBuilder()
                .propertyOf(CACHE_META_TTL_PROPERTY, 60000L)
                .propertyOf(CACHE_DATA_TTL_PROPERTY, 120000L)
                .build();
    }

    private static HttpClient http(List<URI> requests, String json) {
        byte[] body = json.getBytes(StandardCharsets.UTF_8);
        return new HttpClient() {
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
                        return body.length;
                    }

                    public @NonNull HttpHeaders getHeaders() {
                        return HttpHeaders.EMPTY;
                    }

                    public int getStatusCode() {
                        return 200;
                    }

                    public @NonNull InputStream getBody() {
                        return new ByteArrayInputStream(body);
                    }

                    public void close() {}
                };
            }
        };
    }
}
