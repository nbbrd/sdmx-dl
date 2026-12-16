package sdmxdl.provider.dialects.drivers;

import java.io.IOException;
import java.net.URI;
import java.util.List;
import lombok.NonNull;
import sdmxdl.*;
import sdmxdl.ext.Cache;
import sdmxdl.provider.Marker;
import sdmxdl.provider.TypedId;
import sdmxdl.provider.caching.DiskCachingSupport;
import sdmxdl.provider.web.ClientDecorator;
import sdmxdl.web.WebSource;

@lombok.AllArgsConstructor
final class UisClientWithCaching implements UisClient, ClientDecorator {

    static @NonNull UisClientWithCaching of(
            @NonNull UisClient client,
            @NonNull Cache<DataRepository> cache,
            long metaTtlInMillis,
            long dataTtlInMillis,
            @NonNull WebSource source) {
        return new UisClientWithCaching(
                client,
                cache,
                getBase(source),
                java.time.Duration.ofMillis(metaTtlInMillis),
                java.time.Duration.ofMillis(dataTtlInMillis));
    }

    private static URI getBase(WebSource source) {
        return TypedId.resolveURI(URI.create("cache:uis"), TypedId.getUniqueID(source));
    }

    @lombok.Getter
    @lombok.NonNull private final UisClient decorated;

    @lombok.NonNull private final Cache<DataRepository> cache;

    @lombok.NonNull private final URI base;

    @lombok.NonNull private final java.time.Duration metaTtl;

    @lombok.NonNull private final java.time.Duration dataTtl;

    private URI getLanguageBase(Languages languages) {
        return TypedId.resolveURI(base, languages.toString());
    }

    private static TypedId<List<Flow>> initIdOfIndicators(URI base) {
        return TypedId.of(
                        base,
                        DataRepository::getFlows,
                        flows -> DataRepository.builder().flows(flows).build())
                .with("indicators");
    }

    private static TypedId<DataRepository> initIdOfStructure(URI base) {
        return TypedId.of(base, repo -> repo, repo -> repo).with("structure");
    }

    private static TypedId<DataSet> initIdOfData(URI base) {
        return TypedId.of(
                        base,
                        repo -> repo.getDataSets().isEmpty()
                                ? null
                                : repo.getDataSets().get(0),
                        dataSet -> DataRepository.builder().dataSet(dataSet).build())
                .with(DiskCachingSupport.DISK_ONLY_KEY_SEGMENT)
                .with("data");
    }

    @Override
    public @NonNull Marker getMarker() {
        return decorated.getMarker();
    }

    @Override
    public @NonNull List<Flow> getIndicators(@NonNull Languages languages) throws IOException {
        return initIdOfIndicators(getLanguageBase(languages))
                .load(cache, () -> decorated.getIndicators(languages), o -> metaTtl);
    }

    @Override
    public @NonNull Structure getStructure(@NonNull Languages languages) throws IOException {
        DataRepository repo = initIdOfStructure(getLanguageBase(languages))
                .load(
                        cache,
                        () -> DataRepository.builder()
                                .structure(decorated.getStructure(languages))
                                .build(),
                        o -> metaTtl);
        return repo.getStructures().get(0);
    }

    @Override
    public @NonNull DataSet getData(@NonNull String indicatorCode, @NonNull Languages languages) throws IOException {
        return isDataCacheEnabled()
                ? initIdOfData(getLanguageBase(languages))
                        .with(indicatorCode)
                        .load(cache, () -> decorated.getData(indicatorCode, languages), o -> dataTtl)
                : decorated.getData(indicatorCode, languages);
    }

    private boolean isDataCacheEnabled() {
        return !dataTtl.isZero() && !dataTtl.isNegative();
    }

    @Override
    public @NonNull URI ping(@NonNull Languages languages) throws IOException {
        return decorated.ping(languages);
    }
}
