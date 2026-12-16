package sdmxdl.provider.dialects.drivers;

import static sdmxdl.Confidentiality.PUBLIC;
import static sdmxdl.provider.web.DriverProperties.CACHE_DATA_TTL_PROPERTY;
import static sdmxdl.provider.web.DriverProperties.CACHE_META_TTL_PROPERTY;

import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import lombok.NonNull;
import nbbrd.design.DirectImpl;
import nbbrd.design.ThreadSafe;
import nbbrd.design.VisibleForTesting;
import nbbrd.io.text.BaseProperty;
import nbbrd.service.ServiceProvider;
import sdmxdl.provider.HasMarker;
import sdmxdl.provider.ri.http.HttpFactory;
import sdmxdl.provider.ri.http.HttpManager;
import sdmxdl.provider.web.ClientDecoration;
import sdmxdl.provider.web.ClientFactory;
import sdmxdl.provider.web.ConnectionFactorySupport;
import sdmxdl.provider.web.DriverSupport;
import sdmxdl.web.WebSource;
import sdmxdl.web.spi.Driver;
import sdmxdl.web.spi.WebContext;

@DirectImpl
@ServiceProvider
public final class StatCanDialectDriver implements Driver {

    private static final String DIALECTS_STATCAN = "DIALECTS_STATCAN";

    @lombok.experimental.Delegate
    private final DriverSupport support = DriverSupport.builder()
            .id(DIALECTS_STATCAN)
            .rank(NATIVE_DRIVER_RANK)
            .connector(ConnectionFactorySupport.<StatCanClient>builder()
                    .factory(new StatCanClientOnLaziness(new StatCanClientOnImpl()))
                    .decoration(new StatCanClientOnCaching())
                    .adapter(StatCanConnection::new)
                    .build())
            .source(WebSource.builder()
                    .id("STATCAN")
                    .name("en", "Statistics Canada")
                    .name("fr", "Statistique Canada")
                    .driver(DIALECTS_STATCAN)
                    .confidentiality(PUBLIC)
                    .iconOf("sdmx-dl:icon/STATCAN")
                    .endpointOf("https://www150.statcan.gc.ca/t1/wds/rest")
                    .websiteOf("https://www150.statcan.gc.ca/n1/en/type/data?MM=1")
                    .propertyOf(
                            CACHE_DATA_TTL_PROPERTY,
                            Long.toString(Duration.ofHours(1).toMillis()))
                    .monitorOf("upptime:/nbbrd/sdmx-upptime/STATCAN")
                    .monitorWebsiteOf("https://nbbrd.github.io/sdmx-upptime/history/statcan")
                    .build())
            .build();

    @ThreadSafe
    @DirectImpl
    @lombok.AllArgsConstructor
    static final class StatCanClientOnLaziness implements ClientFactory<StatCanClient> {

        private final @NonNull ClientFactory<StatCanClient> delegate;

        @Override
        public @NonNull List<BaseProperty> getClientProperties() {
            return delegate.getClientProperties();
        }

        @Override
        public @NonNull StatCanClient createClient(@NonNull WebSource source, @NonNull WebContext context) {
            return new StatCanClientWithLaziness(() -> delegate.createClient(source, context));
        }
    }

    @VisibleForTesting
    @ThreadSafe
    @DirectImpl
    static final class StatCanClientOnImpl implements ClientFactory<StatCanClient> {

        private final HttpFactory transport = HttpManager.getHttpFactory();

        @Override
        public @NonNull List<BaseProperty> getClientProperties() {
            return transport.getHttpClientProperties();
        }

        @Override
        public @NonNull StatCanClient createClient(@NonNull WebSource source, @NonNull WebContext context) {
            return new StatCanClientImpl(
                    HasMarker.of(source),
                    source.getEndpoint(),
                    transport.createHttpClient(source, context),
                    context.getEventListener(source));
        }
    }

    @VisibleForTesting
    @ThreadSafe
    @DirectImpl
    static final class StatCanClientOnCaching implements ClientDecoration<StatCanClient> {

        @Override
        public @NonNull List<BaseProperty> getDecoratorProperties() {
            return Arrays.asList(CACHE_META_TTL_PROPERTY, CACHE_DATA_TTL_PROPERTY);
        }

        @Override
        public @NonNull StatCanClient decorate(
                @NonNull StatCanClient client, @NonNull WebSource source, @NonNull WebContext context) {
            return StatCanClientWithCaching.of(
                    client,
                    context.getDriverCache(source),
                    CACHE_META_TTL_PROPERTY.get(source.getProperties()),
                    CACHE_DATA_TTL_PROPERTY.get(source.getProperties()),
                    source);
        }
    }
}
