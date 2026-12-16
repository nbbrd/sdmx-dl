package sdmxdl.provider.dialects.drivers;

import java.io.IOException;
import java.net.URI;
import java.util.List;
import lombok.NonNull;
import sdmxdl.DataSet;
import sdmxdl.Flow;
import sdmxdl.Languages;
import sdmxdl.Structure;
import sdmxdl.provider.web.Client;

interface UisClient extends Client {

    @NonNull List<Flow> getIndicators(@NonNull Languages languages) throws IOException;

    @NonNull Structure getStructure(@NonNull Languages languages) throws IOException;

    @NonNull DataSet getData(@NonNull String indicatorCode, @NonNull Languages languages) throws IOException;

    @NonNull URI ping(@NonNull Languages languages) throws IOException;
}
