package sdmxdl.provider.web;

import static sdmxdl.provider.web.DriverProperties.MAX_SERIES_PROPERTY;

import java.util.Collections;
import java.util.List;
import lombok.NonNull;
import nbbrd.design.DirectImpl;
import nbbrd.design.ThreadSafe;
import nbbrd.io.text.BaseProperty;
import sdmxdl.provider.PropertiesSupport;
import sdmxdl.web.WebSource;
import sdmxdl.web.spi.WebContext;

@ThreadSafe
@DirectImpl
public final class MaxSeriesRestClientDecoration implements RestClientDecoration {

    @Override
    public @NonNull List<BaseProperty> getDecoratorProperties() {
        return Collections.singletonList(MAX_SERIES_PROPERTY);
    }

    @Override
    public @NonNull RestClient decorate(
            @NonNull RestClient client, @NonNull WebSource source, @NonNull WebContext context) {
        int maxSeries = MAX_SERIES_PROPERTY.get(PropertiesSupport.asFunction(source));
        return maxSeries > 0 ? new MaxSeriesRestClientDecorator(client, maxSeries) : client;
    }
}
