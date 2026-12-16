package sdmxdl.provider.dialects.drivers;

import java.io.IOException;
import java.net.URI;
import java.util.List;
import lombok.NonNull;
import sdmxdl.DataRepository;
import sdmxdl.Database;
import sdmxdl.Flow;
import sdmxdl.Languages;
import sdmxdl.ext.Cache;
import sdmxdl.provider.Marker;
import sdmxdl.provider.TypedId;
import sdmxdl.provider.caching.DiskCachingSupport;
import sdmxdl.provider.web.ClientDecorator;
import sdmxdl.web.WebSource;

@lombok.AllArgsConstructor
final class IneClientWithCaching implements IneClient, ClientDecorator {

    static @NonNull IneClientWithCaching of(
            @NonNull IneClient client,
            @NonNull Cache<DataRepository> cache,
            long metaTtlInMillis,
            long dataTtlInMillis,
            @NonNull WebSource source) {
        return new IneClientWithCaching(
                client,
                cache,
                getBase(source),
                java.time.Duration.ofMillis(metaTtlInMillis),
                java.time.Duration.ofMillis(dataTtlInMillis));
    }

    private static URI getBase(WebSource source) {
        return TypedId.resolveURI(URI.create("cache:ine"), TypedId.getUniqueID(source));
    }

    @lombok.Getter
    @NonNull private final IneClient decorated;

    @NonNull private final Cache<DataRepository> cache;

    @NonNull private final URI base;

    @NonNull private final java.time.Duration metaTtl;

    @NonNull private final java.time.Duration dataTtl;

    private URI getLanguageBase(Languages languages) {
        return TypedId.resolveURI(base, languages.toString());
    }

    private static TypedId<List<Database>> initIdOfOperations(URI base) {
        return TypedId.of(
                        base,
                        DataRepository::getDatabases,
                        databases ->
                                DataRepository.builder().databases(databases).build())
                .with("operations");
    }

    private static TypedId<List<Flow>> initIdOfTables(URI base) {
        return TypedId.of(
                        base,
                        DataRepository::getFlows,
                        flows -> DataRepository.builder().flows(flows).build())
                .with("tables");
    }

    private static TypedId<DataRepository> initIdOfTable(URI base) {
        // The whole table (structure + dataset) is cached as a single entry so that both are always
        // served from the exact same fetch.
        return TypedId.of(base, repo -> repo, repo -> repo)
                .with(DiskCachingSupport.DISK_ONLY_KEY_SEGMENT)
                .with("table");
    }

    @Override
    public @NonNull Marker getMarker() {
        return decorated.getMarker();
    }

    @Override
    public @NonNull List<Database> getOperations(@NonNull Languages languages) throws IOException {
        return initIdOfOperations(getLanguageBase(languages))
                .load(cache, () -> decorated.getOperations(languages), o -> metaTtl);
    }

    @Override
    public @NonNull List<Flow> getTables(@NonNull String opCode, @NonNull Languages languages) throws IOException {
        return initIdOfTables(getLanguageBase(languages))
                .with(opCode)
                .load(cache, () -> decorated.getTables(opCode, languages), o -> metaTtl);
    }

    @Override
    public @NonNull DataRepository getTable(@NonNull String tableId, @NonNull Languages languages) throws IOException {
        return isDataCacheEnabled()
                ? initIdOfTable(getLanguageBase(languages))
                        .with(tableId)
                        .load(cache, () -> decorated.getTable(tableId, languages), o -> dataTtl)
                : decorated.getTable(tableId, languages);
    }

    private boolean isDataCacheEnabled() {
        return !dataTtl.isZero() && !dataTtl.isNegative();
    }

    @Override
    public @NonNull URI ping(@NonNull Languages languages) throws IOException {
        return decorated.ping(languages);
    }
}
