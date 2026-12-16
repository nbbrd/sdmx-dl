package sdmxdl.provider.web;

import java.util.List;
import java.util.function.BiFunction;
import lombok.NonNull;
import nbbrd.design.DirectImpl;
import nbbrd.design.ThreadSafe;
import nbbrd.io.text.BaseProperty;
import sdmxdl.Connection;
import sdmxdl.Languages;
import sdmxdl.provider.PropertiesSupport;
import sdmxdl.web.WebSource;
import sdmxdl.web.spi.WebContext;

@DirectImpl
@ThreadSafe
@lombok.Builder
public final class ConnectionFactorySupport<T extends Client> implements ConnectionFactory {

    private final @NonNull ClientFactory<T> factory;

    @lombok.Singular
    private final List<ClientDecoration<T>> decorations;

    private final @NonNull BiFunction<T, Languages, Connection> adapter;

    @Override
    public @NonNull List<BaseProperty> getConnectionProperties() {
        return PropertiesSupport.merge(factory.getClientProperties(), ClientDecoration.mergeProperties(decorations));
    }

    @Override
    public @NonNull Connection connect(
            @NonNull WebSource source, @NonNull Languages languages, @NonNull WebContext context) {
        T client = factory.createClient(source, context);
        T decoratedClient = ClientDecoration.applyDecorations(client, source, context, decorations);
        return adapter.apply(decoratedClient, languages);
    }
}
