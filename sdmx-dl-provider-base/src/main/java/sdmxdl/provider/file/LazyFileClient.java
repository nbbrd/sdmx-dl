package sdmxdl.provider.file;

import java.io.IOException;
import java.net.URI;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.stream.Stream;
import lombok.NonNull;
import sdmxdl.Languages;
import sdmxdl.Series;
import sdmxdl.provider.DataRef;
import sdmxdl.provider.Marker;

@lombok.RequiredArgsConstructor
public final class LazyFileClient implements FileClient {

    @NonNull private final Supplier<FileClient> supplier;

    @lombok.Getter(value = lombok.AccessLevel.PRIVATE, lazy = true)
    private final @NonNull FileClient delegate = supplier.get();

    @Override
    public @NonNull Marker getMarker() {
        return getDelegate().getMarker();
    }

    @Override
    public @NonNull Optional<URI> testClient(@NonNull Languages languages) throws IOException {
        return getDelegate().testClient(languages);
    }

    @Override
    public @NonNull FileInfo decode(@NonNull Languages languages) throws IOException {
        return getDelegate().decode(languages);
    }

    @Override
    public @NonNull Stream<Series> loadData(
            @NonNull FileInfo info, @NonNull DataRef dataRef, @NonNull Languages languages) throws IOException {
        return getDelegate().loadData(info, dataRef, languages);
    }
}
