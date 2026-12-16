package sdmxdl.provider.dialects.drivers;

import java.io.IOException;
import java.net.URI;
import java.util.List;
import lombok.NonNull;
import sdmxdl.DataRepository;
import sdmxdl.Flow;
import sdmxdl.Languages;
import sdmxdl.provider.web.Client;

interface StatCanClient extends Client {

    @NonNull List<Flow> getFlows(@NonNull Languages languages) throws IOException;

    @NonNull DataRepository getStructAndData(int productId, @NonNull Languages languages) throws IOException;

    @NonNull URI ping(@NonNull Languages languages) throws IOException;
}
