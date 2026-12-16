package sdmxdl.provider.web;

import static org.assertj.core.api.Assertions.assertThat;
import static tests.sdmxdl.api.RepoSamples.REPO;

import _test.sdmxdl.util.XRepoRestClient;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import nbbrd.io.text.BaseProperty;
import nbbrd.io.text.IntProperty;
import org.jspecify.annotations.NonNull;
import org.junit.jupiter.api.Test;
import sdmxdl.Connection;
import sdmxdl.DatabaseRef;
import sdmxdl.Flow;
import sdmxdl.Languages;
import sdmxdl.web.WebSource;
import sdmxdl.web.spi.WebContext;

public class RestConnectionFactoryTest {

    private static final BaseProperty FACTORY_PROPERTY = IntProperty.of("test.factory", 1);
    private static final BaseProperty OUTER_PROPERTY = IntProperty.of("test.outer", 2);
    private static final BaseProperty INNER_PROPERTY = IntProperty.of("test.inner", 3);

    @Test
    public void testConnectionPropertiesPreserveFactoryAndDecorationOrder() {
        RestConnectionFactory factory = RestConnectionFactory.builder()
                .factory(restClientFactory(new AtomicInteger()))
                .decoration(decoration("outer", OUTER_PROPERTY, new ArrayList<>()))
                .decoration(decoration("inner", INNER_PROPERTY, new ArrayList<>()))
                .build();

        assertThat(factory.getConnectionProperties()).containsExactly(FACTORY_PROPERTY, OUTER_PROPERTY, INNER_PROPERTY);
    }

    @Test
    public void testConnectCreatesClientLazilyAndAppliesDecorationsOutermostFirst() throws IOException {
        AtomicInteger created = new AtomicInteger();
        List<String> calls = new ArrayList<>();
        RestConnectionFactory factory = RestConnectionFactory.builder()
                .factory(restClientFactory(created))
                .laziness(true)
                .decoration(decoration("outer", OUTER_PROPERTY, calls))
                .decoration(decoration("inner", INNER_PROPERTY, calls))
                .build();

        try (Connection connection =
                factory.connect(source(), Languages.ANY, WebContext.builder().build())) {
            assertThat(created).hasValue(0);
            assertThat(connection.getDatabases()).isEmpty();
            assertThat(created).hasValue(0);

            assertThat(connection.getFlows(DatabaseRef.NO_DATABASE)).containsExactlyElementsOf(REPO.getFlows());

            assertThat(created).hasValue(1);
            assertThat(calls).containsExactly("outer", "inner");
        }
    }

    @Test
    public void testConnectCreatesClientEagerlyByDefault() throws IOException {
        AtomicInteger created = new AtomicInteger();
        RestConnectionFactory factory = RestConnectionFactory.builder()
                .factory(restClientFactory(created))
                .build();

        try (Connection connection =
                factory.connect(source(), Languages.ANY, WebContext.builder().build())) {
            assertThat(created).hasValue(1);
            assertThat(connection.getDatabases()).isEmpty();
            assertThat(created).hasValue(1);
        }
    }

    private static RestClientFactory restClientFactory(AtomicInteger created) {
        return new RestClientFactory() {
            @Override
            public @NonNull List<BaseProperty> getClientProperties() {
                return Collections.singletonList(FACTORY_PROPERTY);
            }

            @Override
            public @NonNull RestClient createClient(@NonNull WebSource source, @NonNull WebContext context) {
                created.incrementAndGet();
                return XRepoRestClient.of(REPO);
            }
        };
    }

    private static RestClientDecoration decoration(String name, BaseProperty property, List<String> calls) {
        return new RestClientDecoration() {
            @Override
            public @NonNull List<BaseProperty> getDecoratorProperties() {
                return Collections.singletonList(property);
            }

            @Override
            public @NonNull RestClient decorate(
                    @NonNull RestClient client, @NonNull WebSource source, @NonNull WebContext context) {
                return new RestClientDecorator() {
                    @Override
                    public @NonNull RestClient getDecorated() {
                        return client;
                    }

                    @Override
                    public @NonNull List<Flow> getFlows(@NonNull Languages languages) throws IOException {
                        calls.add(name);
                        return client.getFlows(languages);
                    }
                };
            }
        };
    }

    private static WebSource source() {
        return WebSource.builder()
                .id("test")
                .driver("TEST")
                .endpointOf("https://example.test")
                .build();
    }
}
