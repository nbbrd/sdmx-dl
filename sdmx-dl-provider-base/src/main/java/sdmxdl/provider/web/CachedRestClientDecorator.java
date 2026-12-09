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
package sdmxdl.provider.web;

import static sdmxdl.DataSet.toDataSet;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import lombok.NonNull;
import nbbrd.design.VisibleForTesting;
import sdmxdl.*;
import sdmxdl.ext.Cache;
import sdmxdl.provider.DataRef;
import sdmxdl.provider.Marker;
import sdmxdl.provider.TypedId;
import sdmxdl.provider.caching.DiskCachingSupport;
import sdmxdl.web.WebSource;

/**
 * @author Philippe Charles
 */
@lombok.RequiredArgsConstructor
final class CachedRestClientDecorator implements RestClientDecorator {

    static @NonNull CachedRestClientDecorator of(
            @NonNull RestClient client,
            @NonNull Cache<DataRepository> cache,
            long ttlInMillis,
            long dataTtlInMillis,
            @NonNull WebSource source,
            @NonNull Languages languages) {
        return new CachedRestClientDecorator(
                client,
                cache,
                getBase(source, languages),
                Duration.ofMillis(ttlInMillis),
                Duration.ofMillis(dataTtlInMillis));
    }

    @VisibleForTesting
    static URI getBase(WebSource source, Languages languages) {
        return TypedId.resolveURI(URI.create("cache:rest"), TypedId.getUniqueID(source), languages.toString());
    }

    @lombok.Getter
    @lombok.NonNull private final RestClient decorated;

    @lombok.NonNull private final Cache<DataRepository> cache;

    @lombok.NonNull private final URI base;

    @lombok.NonNull private final Duration ttl;

    @lombok.NonNull private final Duration dataTtl;

    @lombok.Getter(lazy = true)
    private final TypedId<List<Flow>> idOfFlows = initIdOfFlows(base);

    @lombok.Getter(lazy = true)
    private final TypedId<Structure> idOfStruct = initIdOfStruct(base);

    @lombok.Getter(lazy = true)
    private final TypedId<DataSet> idOfSeriesKeysOnly = initIdOfSeriesKeysOnly(base);

    @lombok.Getter(lazy = true)
    private final TypedId<DataSet> idOfNoData = initIdOfNoData(base);

    @lombok.Getter(lazy = true)
    private final TypedId<DataSet> idOfData = initIdOfData(base);

    private static TypedId<List<Flow>> initIdOfFlows(URI base) {
        return TypedId.of(
                        base,
                        DataRepository::getFlows,
                        flows -> DataRepository.builder().flows(flows).build())
                .with("flows");
    }

    private static TypedId<Structure> initIdOfStruct(URI base) {
        return TypedId.of(
                        base,
                        repo -> repo.getStructures().stream().findFirst().orElse(null),
                        struct -> DataRepository.builder().structure(struct).build())
                .with("struct");
    }

    private static TypedId<DataSet> initIdOfSeriesKeysOnly(URI base) {
        return TypedId.of(
                        base,
                        repo -> repo.getDataSets().stream().findFirst().orElse(null),
                        dataSet -> DataRepository.builder().dataSet(dataSet).build())
                .with("seriesKeysOnly");
    }

    private static TypedId<DataSet> initIdOfNoData(URI base) {
        return TypedId.of(
                        base,
                        repo -> repo.getDataSets().stream().findFirst().orElse(null),
                        dataSet -> DataRepository.builder().dataSet(dataSet).build())
                .with("noData");
    }

    private static TypedId<DataSet> initIdOfData(URI base) {
        return TypedId.of(
                        base,
                        repo -> repo.getDataSets().stream().findFirst().orElse(null),
                        dataSet -> DataRepository.builder().dataSet(dataSet).build())
                .with(DiskCachingSupport.DISK_ONLY_KEY_SEGMENT)
                .with("data");
    }

    @Override
    public @NonNull Marker getMarker() {
        return decorated.getMarker();
    }

    @Override
    public @NonNull List<Flow> getFlows() throws IOException {
        return loadDataflowsWithCache();
    }

    @Override
    public @NonNull Structure getStructure(@NonNull StructureRef ref) throws IOException {
        return loadDataStructureWithCache(ref);
    }

    @Override
    public @NonNull Stream<Series> getData(@NonNull DataRef ref, @NonNull Structure dsd) throws IOException {
        if (!ref.getQuery().getDetail().isIgnoreData()) {
            return isDataCacheEnabled() ? loadDataWithCache(ref, dsd).stream() : decorated.getData(ref, dsd);
        }
        DataSet result = ref.getQuery().getDetail().isIgnoreMeta()
                ? loadSeriesKeysOnlyWithCache(ref, dsd)
                : loadNoDataWithCache(ref, dsd);
        return result.getDataStream(ref.getQuery());
    }

    @Override
    public @NonNull Codelist getCodelist(@NonNull CodelistRef ref) throws IOException {
        return decorated.getCodelist(ref);
    }

    @Override
    public @NonNull Set<Feature> getSupportedFeatures() throws IOException {
        return decorated.getSupportedFeatures();
    }

    @Override
    public boolean isTrailingWildcardsSupported() throws IOException {
        return decorated.isTrailingWildcardsSupported();
    }

    @NonNull @Override
    public Optional<URI> testClient() throws IOException {
        return decorated.testClient();
    }

    private List<Flow> loadDataflowsWithCache() throws IOException {
        return getIdOfFlows().load(cache, decorated::getFlows, this::getTtl);
    }

    private Structure loadDataStructureWithCache(StructureRef ref) throws IOException {
        TypedId<Structure> id = getIdOfStruct().with(ref);
        return id.load(cache, () -> decorated.getStructure(ref), this::getTtl);
    }

    private DataSet loadSeriesKeysOnlyWithCache(DataRef ref, Structure dsd) throws IOException {
        TypedId<DataSet> id = getIdOfSeriesKeysOnly().with(ref.getFlowRef());
        return id.load(
                cache,
                () -> copyData(ref, dsd),
                this::getTtl,
                o -> isNarrowerRequest(ref.getQuery().getKey(), o.getQuery()));
    }

    private DataSet loadNoDataWithCache(DataRef ref, Structure dsd) throws IOException {
        TypedId<DataSet> id = getIdOfNoData().with(ref.getFlowRef());
        return id.load(
                cache,
                () -> copyData(ref, dsd),
                this::getTtl,
                o -> isNarrowerRequest(ref.getQuery().getKey(), o.getQuery()));
    }

    private boolean isNarrowerRequest(Key key, Query query) {
        return !key.supersedes(query.getKey()) && query.getKey().contains(key);
    }

    private boolean isDataCacheEnabled() {
        return !dataTtl.isZero() && !dataTtl.isNegative();
    }

    private DataSet loadDataWithCache(DataRef ref, Structure dsd) throws IOException {
        TypedId<DataSet> id = getIdOfData().with(ref.getFlowRef()).with(ref.getQuery());
        return id.load(cache, () -> copyData(ref, dsd), this::getDataTtl, o -> isSameRequest(ref, o));
    }

    // NB: guards against cache file name collisions
    private static boolean isSameRequest(DataRef ref, DataSet dataSet) {
        return ref.getFlowRef().equals(dataSet.getRef()) && ref.getQuery().equals(dataSet.getQuery());
    }

    private DataSet copyData(DataRef ref, Structure structure) throws IOException {
        try (Stream<Series> stream = decorated.getData(ref, structure)) {
            return stream.collect(toDataSet(ref.getFlowRef(), ref.getQuery()));
        } catch (UncheckedIOException ex) {
            throw ex.getCause();
        }
    }

    private Duration getTtl(Object o) {
        return ttl;
    }

    private Duration getDataTtl(Object o) {
        return dataTtl;
    }
}
