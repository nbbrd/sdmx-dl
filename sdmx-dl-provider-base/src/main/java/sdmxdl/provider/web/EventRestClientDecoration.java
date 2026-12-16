package sdmxdl.provider.web;

import java.util.Collections;
import java.util.List;
import lombok.NonNull;
import nbbrd.design.DirectImpl;
import nbbrd.design.ThreadSafe;
import nbbrd.io.text.BaseProperty;
import sdmxdl.EventListener;
import sdmxdl.web.WebSource;
import sdmxdl.web.spi.WebContext;

@ThreadSafe
@DirectImpl
public final class EventRestClientDecoration implements RestClientDecoration {

    @Override
    public @NonNull List<BaseProperty> getDecoratorProperties() {
        return Collections.emptyList();
    }

    @Override
    public @NonNull RestClient decorate(
            @NonNull RestClient client, @NonNull WebSource source, @NonNull WebContext context) {
        EventListener eventListener = context.getEventListener(source);
        return eventListener != null ? new EventRestClientDecorator(client, eventListener) : client;
    }
}
