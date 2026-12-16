package sdmxdl.provider.file;

import java.io.IOException;
import java.net.URI;
import java.util.Optional;
import java.util.stream.Stream;
import lombok.NonNull;
import sdmxdl.Languages;
import sdmxdl.Series;
import sdmxdl.provider.DataRef;
import sdmxdl.provider.web.Client;

public interface FileClient extends Client {

    @NonNull Optional<URI> testClient(@NonNull Languages languages) throws IOException;

    @NonNull FileInfo decode(@NonNull Languages languages) throws IOException;

    @NonNull Stream<Series> loadData(@NonNull FileInfo info, @NonNull DataRef dataRef, @NonNull Languages languages)
            throws IOException;
}
