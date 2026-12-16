/*
 * Copyright 2015 National Bank of Belgium
 *
 * Licensed under the EUPL, Version 1.1 or - as soon they will be approved
 * by the European Commission - subsequent versions of the EUPL (the "Licence");
 * You may not use this work except in compliance with the Licence.
 * You may obtain a copy of the Licence at:
 *
 * http://ec.europa.eu/idabc/eupl
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the Licence is distributed on an "AS IS" basis,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the Licence for the specific language governing permissions and
 * limitations under the Licence.
 */
package sdmxdl.provider.file;

import static sdmxdl.DataSet.toDataSet;

import java.io.IOException;
import java.net.URI;
import java.time.Duration;
import java.util.Optional;
import java.util.stream.Stream;
import lombok.NonNull;
import nbbrd.io.net.MediaType;
import sdmxdl.*;
import sdmxdl.ext.Cache;
import sdmxdl.file.FileSource;
import sdmxdl.provider.DataRef;
import sdmxdl.provider.Marker;
import sdmxdl.provider.TypedId;

/**
 * @author Philippe Charles
 */
@lombok.RequiredArgsConstructor
public final class CachedFileClient implements FileClient {

    public static @NonNull CachedFileClient of(
            @NonNull FileClient client, @NonNull Cache<DataRepository> cache, @NonNull FileSource source) {
        return new CachedFileClient(client, cache, getBase(source));
    }

    private static URI getBase(FileSource source) {
        String structure = source.getStructure() != null ? "file:" + source.getStructure() : "none";
        return TypedId.resolveURI(URI.create("cache:file"), source.getData().toString(), structure);
    }

    // TODO: replace ttl with file last modification time
    public static final Duration DEFAULT_CACHE_TTL = Duration.ofMinutes(5);

    @lombok.NonNull private final FileClient delegate;

    @lombok.NonNull private final Cache<DataRepository> cache;

    @lombok.NonNull private final URI base;

    private URI getLanguageBase(Languages languages) {
        return TypedId.resolveURI(base, languages.toString());
    }

    private static TypedId<FileInfo> initIdOfDecode(URI base) {
        return TypedId.of(
                        base,
                        repo -> FileInfo.of(
                                MediaType.parse(repo.getName()),
                                repo.getStructures().stream().findFirst().orElse(null)),
                        info -> DataRepository.builder()
                                .name(info.getDataType().toString())
                                .structure(info.getStructure())
                                .build())
                .with("decode");
    }

    private static TypedId<DataSet> initIdOfLoadData(URI base) {
        return TypedId.of(
                        base,
                        repo -> repo.getDataSets().stream().findFirst().orElse(null),
                        data -> DataRepository.builder().dataSet(data).build())
                .with("loadData");
    }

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
        return initIdOfDecode(getLanguageBase(languages)).load(cache, () -> delegate.decode(languages), this::getTtl);
    }

    @Override
    public @NonNull Stream<Series> loadData(
            @NonNull FileInfo entry, @NonNull DataRef dataRef, @NonNull Languages languages) throws IOException {
        return dataRef.getQuery().getDetail().isIgnoreData()
                ? initIdOfLoadData(getLanguageBase(languages))
                        .load(cache, () -> copyAllNoData(entry, dataRef.getFlowRef(), languages), this::getTtl)
                        .getDataStream(dataRef.getQuery())
                : delegate.loadData(entry, dataRef, languages);
    }

    private Duration getTtl(Object o) {
        return DEFAULT_CACHE_TTL;
    }

    private DataSet copyAllNoData(FileInfo entry, FlowRef flowRef, Languages languages) throws IOException {
        DataRef ref = DataRef.of(
                flowRef, Query.builder().key(Key.ALL).detail(Detail.NO_DATA).build());
        try (Stream<Series> stream = delegate.loadData(entry, ref, languages)) {
            return stream.collect(toDataSet(ref.getFlowRef(), ref.getQuery()));
        }
    }
}
