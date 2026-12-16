package sdmxdl.provider.px.drivers;

import java.io.IOException;
import java.net.URI;
import java.util.List;
import lombok.NonNull;
import sdmxdl.Database;
import sdmxdl.Flow;
import sdmxdl.Key;
import sdmxdl.Languages;
import sdmxdl.Structure;
import sdmxdl.format.DataCursor;
import sdmxdl.provider.web.Client;

interface PxWebClient extends Client {

    @NonNull URI ping(@NonNull Languages languages) throws IOException;

    @NonNull List<Database> getDataBases(@NonNull Languages languages) throws IOException;

    @NonNull List<Flow> getTables(@NonNull String dbId, @NonNull Languages languages) throws IOException;

    @NonNull Structure getMeta(@NonNull String dbId, @NonNull String tablePath, @NonNull Languages languages)
            throws IOException, IllegalArgumentException;

    @NonNull DataCursor getData(
            @NonNull String dbId,
            @NonNull String tablePath,
            @NonNull Structure dsd,
            @NonNull Key key,
            @NonNull Languages languages)
            throws IOException, IllegalArgumentException;
}
