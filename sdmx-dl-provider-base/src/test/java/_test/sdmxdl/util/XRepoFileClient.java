package _test.sdmxdl.util;

import java.io.IOException;
import java.net.URI;
import java.util.Optional;
import java.util.stream.Stream;
import lombok.NonNull;
import nbbrd.io.net.MediaType;
import sdmxdl.DataRepository;
import sdmxdl.Languages;
import sdmxdl.Series;
import sdmxdl.provider.DataRef;
import sdmxdl.provider.HasMarker;
import sdmxdl.provider.Marker;
import sdmxdl.provider.file.FileClient;
import sdmxdl.provider.file.FileInfo;

@lombok.RequiredArgsConstructor
public final class XRepoFileClient implements FileClient {

    @lombok.NonNull private final DataRepository repository;

    @Override
    public @NonNull Marker getMarker() {
        return HasMarker.of(repository);
    }

    @NonNull @Override
    public Optional<URI> testClient(@NonNull Languages languages) {
        return Optional.empty();
    }

    @Override
    public @NonNull FileInfo decode(@NonNull Languages languages) {
        return infoOf(repository);
    }

    @Override
    public @NonNull Stream<Series> loadData(
            @NonNull FileInfo entry, @NonNull DataRef dataRef, @NonNull Languages languages) throws IOException {
        return repository
                .getDataSet(dataRef.getFlowRef())
                .map(dataSet -> dataSet.getDataStream(dataRef.getQuery()))
                .orElseThrow(IOException::new);
    }

    public static FileInfo infoOf(DataRepository data) {
        return FileInfo.of(
                MediaType.parse("repo/" + data.getName()), data.getStructures().get(0));
    }
}
