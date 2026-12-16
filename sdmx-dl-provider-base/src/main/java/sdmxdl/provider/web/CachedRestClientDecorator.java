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
import java.util.stream.Stream;
import lombok.NonNull;
import nbbrd.design.DirectImpl;
import nbbrd.design.NotThreadSafe;
import nbbrd.design.VisibleForTesting;
import sdmxdl.*;
import sdmxdl.ext.Cache;
import sdmxdl.provider.DataRef;
import sdmxdl.provider.TypedId;
import sdmxdl.provider.caching.DiskCachingSupport;
import sdmxdl.web.WebSource;

/**
 * @author Philippe Charles
 */
@DirectImpl
@NotThreadSafe
@lombok.RequiredArgsConstructor
final class CachedRestClientDecorator implements RestClientDecorator {

    @VisibleForTesting
    static URI getBase(WebSource source) {
        return TypedId.resolveURI(URI.create("cache:rest"), TypedId.getUniqueID(source));
    }

    @lombok.Getter
    @lombok.NonNull private final RestClient decorated;

    @lombok.NonNull private final Cache<DataRepository> cache;

    @lombok.NonNull private final URI base;

    @lombok.NonNull private final Duration ttl;

    @lombok.NonNull private final Duration dataTtl;

    private URI getLanguageBase(Languages languages) {
        return TypedId.resolveURI(base, languages.toString());
    }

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
    public @NonNull List<Flow> getFlows(@NonNull Languages languages) throws IOException {
        return initIdOfFlows(getLanguageBase(languages)).load(cache, () -> decorated.getFlows(languages), this::getTtl);
    }

    @Override
    public @NonNull Structure getStructure(@NonNull StructureRef ref, @NonNull Languages languages) throws IOException {
        TypedId<Structure> id = initIdOfStruct(getLanguageBase(languages)).with(ref);
        return id.load(cache, () -> decorated.getStructure(ref, languages), this::getTtl);
    }

    @Override
    public @NonNull Stream<Series> getData(@NonNull DataRef ref, @NonNull Structure dsd, @NonNull Languages languages)
            throws IOException {
        if (!ref.getQuery().getDetail().isIgnoreData()) {
            return isDataCacheEnabled()
                    ? loadDataWithCache(ref, dsd, languages).stream()
                    : decorated.getData(ref, dsd, languages);
        }
        DataSet result = ref.getQuery().getDetail().isIgnoreMeta()
                ? loadSeriesKeysOnlyWithCache(ref, dsd, languages)
                : loadNoDataWithCache(ref, dsd, languages);
        return result.getDataStream(ref.getQuery());
    }

    private DataSet loadSeriesKeysOnlyWithCache(DataRef ref, Structure dsd, Languages languages) throws IOException {
        TypedId<DataSet> id = initIdOfSeriesKeysOnly(getLanguageBase(languages)).with(ref.getFlowRef());
        return id.load(
                cache,
                () -> copyData(ref, dsd, languages),
                this::getTtl,
                o -> ref.getFlowRef().equals(o.getRef()) && isNarrowerRequest(ref.getQuery(), o.getQuery()));
    }

    private DataSet loadNoDataWithCache(DataRef ref, Structure dsd, Languages languages) throws IOException {
        TypedId<DataSet> id = initIdOfNoData(getLanguageBase(languages)).with(ref.getFlowRef());
        return id.load(
                cache,
                () -> copyData(ref, dsd, languages),
                this::getTtl,
                o -> ref.getFlowRef().equals(o.getRef()) && isNarrowerRequest(ref.getQuery(), o.getQuery()));
    }

    private boolean isNarrowerRequest(Query request, Query cached) {
        Key key = request.getKey();
        return cached.toBuilder().key(key).build().equals(request)
                && !key.supersedes(cached.getKey())
                && cached.getKey().contains(key);
    }

    private boolean isDataCacheEnabled() {
        return !dataTtl.isZero() && !dataTtl.isNegative();
    }

    private DataSet loadDataWithCache(DataRef ref, Structure dsd, Languages languages) throws IOException {
        TypedId<DataSet> id =
                initIdOfData(getLanguageBase(languages)).with(ref.getFlowRef()).with(ref.getQuery());
        return id.load(cache, () -> copyData(ref, dsd, languages), this::getDataTtl, o -> isSameRequest(ref, o));
    }

    // NB: guards against cache file name collisions
    private static boolean isSameRequest(DataRef ref, DataSet dataSet) {
        return ref.getFlowRef().equals(dataSet.getRef()) && ref.getQuery().equals(dataSet.getQuery());
    }

    private DataSet copyData(DataRef ref, Structure structure, Languages languages) throws IOException {
        try (Stream<Series> stream = decorated.getData(ref, structure, languages)) {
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
