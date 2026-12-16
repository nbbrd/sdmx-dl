package sdmxdl.provider.web;

import java.util.List;
import lombok.NonNull;
import nbbrd.design.ThreadSafe;
import nbbrd.io.text.BaseProperty;
import sdmxdl.web.WebSource;
import sdmxdl.web.spi.WebContext;

/**
 * Decorator interface for enhancing {@link RestClient} with additional capabilities.
 * <p>
 * Implementations provide a way to wrap an existing RestClient with additional
 * behavior such as caching, logging, or other cross-cutting concerns.
 * Each decorator exposes its own set of configurable properties.
 * </p>
 */
@ThreadSafe
public interface RestClientDecoration extends ClientDecoration<RestClient> {

    /**
     * Gets the list of configurable properties for this decorator.
     *
     * @return list of properties supported by this decorator, never null
     */
    @NonNull List<BaseProperty> getDecoratorProperties();

    /**
     * Decorates the given {@link RestClient} with this decorator's functionality.
     * <p>
     * Returns a new client that wraps the provided client, adding additional behavior
     * while preserving the original client's functionality.
     * </p>
     *
     * @param client the client to decorate
     * @param source the web source associated with the client
     * @param context the web context for the client
     * @return a decorated client combining both the original and decorator behavior, never null
     */
    @NonNull RestClient decorate(@NonNull RestClient client, @NonNull WebSource source, @NonNull WebContext context);
}
