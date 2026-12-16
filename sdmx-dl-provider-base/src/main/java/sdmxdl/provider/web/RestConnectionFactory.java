package sdmxdl.provider.web;

import java.io.IOException;
import java.util.List;
import lombok.NonNull;
import nbbrd.design.DirectImpl;
import nbbrd.design.ThreadSafe;
import nbbrd.io.text.BaseProperty;
import sdmxdl.Connection;
import sdmxdl.Languages;
import sdmxdl.provider.PropertiesSupport;
import sdmxdl.web.WebSource;
import sdmxdl.web.spi.WebContext;

/**
 * Creates REST connections by combining a {@link RestClientFactory} with an ordered
 * set of {@link RestClientDecoration}s.
 * <p>
 * Decorations are listed from outermost to innermost and applied in reverse order.
 * When laziness is enabled, the underlying REST client is created only when the
 * connection first uses it.
 * </p>
 */
@ThreadSafe
@DirectImpl
@lombok.Builder
public final class RestConnectionFactory implements ConnectionFactory {

    private final boolean laziness;

    @lombok.NonNull private final RestClientFactory factory;

    @lombok.Singular
    private final List<RestClientDecoration> decorations;

    /**
     * Returns the REST-client properties together with properties contributed by
     * each decoration, preserving factory and decoration order.
     */
    @Override
    public @NonNull List<BaseProperty> getConnectionProperties() {
        return PropertiesSupport.merge(factory.getClientProperties(), ClientDecoration.mergeProperties(decorations));
    }

    /**
     * Creates a connection for the source and wraps its REST client with the
     * configured decorations.
     *
     * @param source source to connect to
     * @param languages preferred languages for returned metadata
     * @param context runtime networking, caching and listener configuration
     * @return a connection backed by the decorated REST client
     * @throws IOException if the REST client fails during connection operations
     */
    @Override
    public @NonNull Connection connect(
            @NonNull WebSource source, @NonNull Languages languages, @NonNull WebContext context) throws IOException {

        RestClient client = laziness
                ? new LazyRestClientDecorator(() -> factory.createClient(source, context))
                : factory.createClient(source, context);

        client = ClientDecoration.applyDecorations(client, source, context, decorations);

        return RestConnection.of(client, languages);
    }
}
