package sdmxdl.provider.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static tests.sdmxdl.api.RepoSamples.REPO;

import _test.sdmxdl.util.XRepoRestClient;
import java.io.IOException;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import nbbrd.io.text.BaseProperty;
import org.jspecify.annotations.NonNull;
import org.junit.jupiter.api.Test;
import sdmxdl.Connection;
import sdmxdl.DatabaseRef;
import sdmxdl.Languages;
import sdmxdl.web.WebSource;
import sdmxdl.web.spi.Driver;
import sdmxdl.web.spi.WebContext;

public class DriverSupportTest {

    @Test
    public void testConnectValidatesSourceAndDelegates() throws IOException {
        WebSource source = source("TEST");
        Languages languages = Languages.ANY;
        WebContext context = WebContext.builder().build();
        AtomicInteger connects = new AtomicInteger();
        AtomicReference<WebSource> connectedSource = new AtomicReference<>();
        AtomicReference<Languages> connectedLanguages = new AtomicReference<>();
        AtomicReference<WebContext> connectedContext = new AtomicReference<>();
        ConnectionFactory connector = new ConnectionFactory() {
            @Override
            public @NonNull List<BaseProperty> getConnectionProperties() {
                return Collections.emptyList();
            }

            @Override
            public @NonNull Connection connect(
                    @NonNull WebSource source, @NonNull Languages languages, @NonNull WebContext context) {
                connects.incrementAndGet();
                connectedSource.set(source);
                connectedLanguages.set(languages);
                connectedContext.set(context);
                return RestConnection.of(XRepoRestClient.of(REPO), languages);
            }
        };
        DriverSupport driver = DriverSupport.builder()
                .id("TEST")
                .connector(connector)
                .source(source)
                .build();

        try (Connection connection = driver.connect(source, languages, context)) {
            assertThat(connection).isNotNull();
        }
        assertThat(connects).hasValue(1);
        assertThat(connectedSource.get()).isSameAs(source);

        assertThatIllegalArgumentException()
                .isThrownBy(() -> driver.connect(source("MISMATCH"), languages, context))
                .withMessage("Expecting driver name 'MISMATCH' to be 'TEST'");
        assertThat(connects).hasValue(1);
        assertThat(connectedLanguages.get()).isSameAs(languages);
        assertThat(connectedContext.get()).isSameAs(context);
    }

    @Test
    public void testDefaultsAndRestConnectorConfiguration() throws IOException {
        AtomicInteger created = new AtomicInteger();
        RestClientFactory restFactory = new RestClientFactory() {
            @Override
            public @NonNull List<BaseProperty> getClientProperties() {
                return Collections.emptyList();
            }

            @Override
            public @NonNull RestClient createClient(@NonNull WebSource source, @NonNull WebContext context) {
                created.incrementAndGet();
                return XRepoRestClient.of(REPO);
            }
        };
        WebSource source = source("TEST");
        DriverSupport driver = DriverSupport.builder()
                .id("TEST")
                .connectorOf(restFactory)
                .source(source)
                .build();

        assertThat(driver.getDriverRank()).isEqualTo(Driver.UNKNOWN_DRIVER_RANK);
        assertThat(driver.isDriverAvailable()).isTrue();
        assertThat(driver.getDefaultSources()).containsExactly(source);
        assertThat(driver.getDriverPropertyNames())
                .contains(
                        DriverProperties.CACHE_META_TTL_PROPERTY.toString(),
                        DriverProperties.CACHE_DATA_TTL_PROPERTY.toString(),
                        DriverProperties.MAX_SERIES_PROPERTY.toString());

        try (Connection connection =
                driver.connect(source, Languages.ANY, WebContext.builder().build())) {
            assertThat(created).hasValue(0);
            assertThat(connection.getDatabases()).isEmpty();
            assertThat(created).hasValue(0);
            assertThat(connection.getFlows(DatabaseRef.NO_DATABASE)).containsExactlyElementsOf(REPO.getFlows());
            assertThat(created).hasValue(1);
        }
    }

    private static WebSource source(String driver) {
        return WebSource.builder()
                .id("test")
                .driver(driver)
                .endpointOf("https://example.test")
                .build();
    }
}
