package sdmxdl.provider.web;

import java.util.List;
import lombok.NonNull;
import nbbrd.design.ThreadSafe;
import nbbrd.io.text.BaseProperty;
import sdmxdl.web.WebSource;
import sdmxdl.web.spi.WebContext;

@ThreadSafe
public interface ClientFactory<T extends Client> {

    @NonNull List<BaseProperty> getClientProperties();

    @NonNull T createClient(@NonNull WebSource source, @NonNull WebContext context);
}
