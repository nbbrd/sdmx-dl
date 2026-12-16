package sdmxdl.provider.web;

import java.io.IOException;
import java.util.List;
import lombok.NonNull;
import nbbrd.design.ThreadSafe;
import nbbrd.io.text.BaseProperty;
import sdmxdl.Connection;
import sdmxdl.Languages;
import sdmxdl.web.WebSource;
import sdmxdl.web.spi.WebContext;

@ThreadSafe
public interface ConnectionFactory {

    @NonNull List<BaseProperty> getConnectionProperties();

    @NonNull Connection connect(@NonNull WebSource source, @NonNull Languages languages, @NonNull WebContext context)
            throws IOException;
}
