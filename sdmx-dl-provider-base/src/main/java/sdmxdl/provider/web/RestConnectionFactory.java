package sdmxdl.provider.web;

import static sdmxdl.provider.web.DriverProperties.CACHE_DATA_TTL_PROPERTY;
import static sdmxdl.provider.web.DriverProperties.CACHE_META_TTL_PROPERTY;
import static sdmxdl.provider.web.DriverProperties.MAX_SERIES_PROPERTY;

import java.io.IOException;
import java.util.List;
import lombok.NonNull;
import nbbrd.io.text.BaseProperty;
import sdmxdl.Connection;
import sdmxdl.EventListener;
import sdmxdl.Languages;
import sdmxdl.provider.PropertiesSupport;
import sdmxdl.web.WebSource;
import sdmxdl.web.spi.WebContext;

@lombok.AllArgsConstructor(staticName = "of")
public final class RestConnectionFactory implements ConnectionFactory {

    @lombok.NonNull private final RestClientFactory supplier;

    @Override
    public @NonNull List<BaseProperty> getConnectionProperties() {
        return PropertiesSupport.merge(
                supplier.getRestClientProperties(),
                CACHE_META_TTL_PROPERTY,
                CACHE_DATA_TTL_PROPERTY,
                MAX_SERIES_PROPERTY);
    }

    @Override
    public @NonNull Connection connect(
            @NonNull WebSource source, @NonNull Languages languages, @NonNull WebContext context) throws IOException {
        RestClientDecorator lazyClient =
                new LazyRestClientDecorator(() -> supplier.createRestClient(source, languages, context));

        EventListener eventListener = context.getEventListener(source);
        RestClientDecorator loggedClient =
                eventListener != null ? new EventRestClientDecorator(lazyClient, eventListener) : lazyClient;

        int maxSeries = MAX_SERIES_PROPERTY.get(PropertiesSupport.asFunction(source));
        RestClientDecorator limitedClient =
                maxSeries > 0 ? new MaxSeriesRestClientDecorator(loggedClient, maxSeries) : loggedClient;

        RestClientDecorator cachedClient = CachedRestClientDecorator.of(
                limitedClient,
                context.getDriverCache(source),
                CACHE_META_TTL_PROPERTY.get(source.getProperties()),
                CACHE_DATA_TTL_PROPERTY.get(source.getProperties()),
                source,
                languages);

        return RestConnection.of(cachedClient);
    }
}
