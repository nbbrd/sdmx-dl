package sdmxdl.provider.web;

import static sdmxdl.provider.web.DriverProperties.CACHE_DATA_TTL_PROPERTY;
import static sdmxdl.provider.web.DriverProperties.CACHE_META_TTL_PROPERTY;

import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import lombok.NonNull;
import nbbrd.design.DirectImpl;
import nbbrd.design.ThreadSafe;
import nbbrd.io.text.BaseProperty;
import sdmxdl.web.WebSource;
import sdmxdl.web.spi.WebContext;

@ThreadSafe
@DirectImpl
public final class CachedRestClientDecoration implements RestClientDecoration {

    @Override
    public @NonNull List<BaseProperty> getDecoratorProperties() {
        return Arrays.asList(CACHE_META_TTL_PROPERTY, CACHE_DATA_TTL_PROPERTY);
    }

    @Override
    public @NonNull RestClient decorate(
            @NonNull RestClient client, @NonNull WebSource source, @NonNull WebContext context) {
        return new CachedRestClientDecorator(
                client,
                context.getDriverCache(source),
                CachedRestClientDecorator.getBase(source),
                Duration.ofMillis(CACHE_META_TTL_PROPERTY.get(source.getProperties())),
                Duration.ofMillis(CACHE_DATA_TTL_PROPERTY.get(source.getProperties())));
    }
}
