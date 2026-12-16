package sdmxdl.provider.dialects.drivers;

import java.io.IOException;
import java.net.URI;
import java.util.List;
import lombok.NonNull;
import nbbrd.design.VisibleForTesting;
import sdmxdl.DataRepository;
import sdmxdl.Database;
import sdmxdl.Flow;
import sdmxdl.Languages;
import sdmxdl.provider.web.Client;

@VisibleForTesting
interface IneClient extends Client {

    @NonNull List<Database> getOperations(@NonNull Languages languages) throws IOException;

    @NonNull List<Flow> getTables(@NonNull String opCode, @NonNull Languages languages) throws IOException;

    // Structure and data are built from ONE response so that getMeta and getData can never disagree
    // on the dimension set/order. This matters because INE may return different variable labels for
    // the same table between two calls (e.g. nult=1 vs full, or different backend nodes).
    @NonNull DataRepository getTable(@NonNull String tableId, @NonNull Languages languages) throws IOException;

    @NonNull URI ping(@NonNull Languages languages) throws IOException;
}
