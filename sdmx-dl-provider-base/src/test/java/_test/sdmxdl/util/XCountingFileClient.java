package _test.sdmxdl.util;

import java.io.IOException;
import java.net.URI;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;
import lombok.NonNull;
import sdmxdl.Languages;
import sdmxdl.Series;
import sdmxdl.provider.DataRef;
import sdmxdl.provider.Marker;
import sdmxdl.provider.file.FileClient;
import sdmxdl.provider.file.FileInfo;

@lombok.RequiredArgsConstructor
public final class XCountingFileClient implements FileClient {

    @lombok.NonNull private final FileClient delegate;

    @lombok.NonNull private final AtomicInteger count;

    @Override
    public @NonNull Marker getMarker() {
        return delegate.getMarker();
    }

    @NonNull @Override
    public Optional<URI> testClient(@NonNull Languages languages) throws IOException {
        return delegate.testClient(languages);
    }

    @Override
    public @NonNull FileInfo decode(@NonNull Languages languages) throws IOException {
        count.incrementAndGet();
        return delegate.decode(languages);
    }

    @Override
    public @NonNull Stream<Series> loadData(
            @NonNull FileInfo entry, @NonNull DataRef dataRef, @NonNull Languages languages) throws IOException {
        count.incrementAndGet();
        return delegate.loadData(entry, dataRef, languages);
    }
}
