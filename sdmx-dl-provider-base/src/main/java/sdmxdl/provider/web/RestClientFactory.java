package sdmxdl.provider.web;

import lombok.NonNull;
import nbbrd.design.ThreadSafe;
import sdmxdl.web.WebSource;
import sdmxdl.web.spi.WebContext;

@ThreadSafe
public interface RestClientFactory extends ClientFactory<RestClient> {

    @Override
    @NonNull RestClient createClient(@NonNull WebSource source, @NonNull WebContext context);
}
