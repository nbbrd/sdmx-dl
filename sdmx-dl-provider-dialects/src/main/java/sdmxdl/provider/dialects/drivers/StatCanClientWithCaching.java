package sdmxdl.provider.dialects.drivers;

import static java.util.function.Function.identity;

import java.io.IOException;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import lombok.NonNull;
import sdmxdl.DataRepository;
import sdmxdl.Flow;
import sdmxdl.Languages;
import sdmxdl.ext.Cache;
import sdmxdl.provider.Marker;
import sdmxdl.provider.TypedId;
import sdmxdl.provider.caching.DiskCachingSupport;
import sdmxdl.provider.web.ClientDecorator;
import sdmxdl.web.WebSource;

@lombok.AllArgsConstructor
final class StatCanClientWithCaching implements StatCanClient, ClientDecorator {

    static @NonNull StatCanClientWithCaching of(
            @NonNull StatCanClient client,
            @NonNull Cache<DataRepository> cache,
            long metaTtlInMillis,
            long dataTtlInMillis,
            @NonNull WebSource source) {
        return new StatCanClientWithCaching(
                client, cache, getBase(source), Duration.ofMillis(metaTtlInMillis), Duration.ofMillis(dataTtlInMillis));
    }

    private static URI getBase(WebSource source) {
        return TypedId.resolveURI(URI.create("cache:statcan"), TypedId.getUniqueID(source));
    }

    @lombok.Getter
    @lombok.NonNull private final StatCanClient decorated;

    @lombok.NonNull private final Cache<DataRepository> cache;

    @lombok.NonNull private final URI base;

    @lombok.NonNull private final Duration metaTtl;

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

    private static TypedId<DataRepository> initIdOfRepo(URI base) {
        return TypedId.of(base, identity(), identity())
                .with(DiskCachingSupport.DISK_ONLY_KEY_SEGMENT)
                .with("structAndData");
    }

    @Override
    public @NonNull Marker getMarker() {
        return decorated.getMarker();
    }

    @Override
    public @NonNull List<Flow> getFlows(@NonNull Languages languages) throws IOException {
        return initIdOfFlows(getLanguageBase(languages)).load(cache, () -> decorated.getFlows(languages), o -> metaTtl);
    }

    @Override
    public @NonNull DataRepository getStructAndData(int productId, @NonNull Languages languages) throws IOException {
        return isDataCacheEnabled()
                ? initIdOfRepo(getLanguageBase(languages))
                        .with(productId)
                        .load(cache, () -> decorated.getStructAndData(productId, languages), o -> dataTtl)
                : decorated.getStructAndData(productId, languages);
    }

    private boolean isDataCacheEnabled() {
        return !dataTtl.isZero() && !dataTtl.isNegative();
    }

    @Override
    public @NonNull URI ping(@NonNull Languages languages) throws IOException {
        return decorated.ping(languages);
    }
}
