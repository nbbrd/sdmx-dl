package sdmxdl.provider.px.drivers;

import internal.sdmxdl.provider.px.drivers.PxConfig;
import java.io.IOException;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.function.Function;
import lombok.NonNull;
import sdmxdl.*;
import sdmxdl.ext.Cache;
import sdmxdl.format.DataCursor;
import sdmxdl.provider.Marker;
import sdmxdl.provider.TypedId;
import sdmxdl.provider.web.ClientDecorator;

@lombok.AllArgsConstructor
final class PxWebClientWithCaching implements PxWebClient, ClientDecorator {

    @lombok.Getter
    @lombok.NonNull private final PxWebClient decorated;

    @lombok.NonNull private final Cache<DataRepository> cache;

    @lombok.NonNull private final Function<Languages, URI> base;

    @lombok.NonNull private final Duration ttl;

    public static TypedId<PxConfig> initIdOfConfig(URI base) {
        return TypedId.of(
                        base,
                        repo -> PxConfig.JSON_PARSER.asParser().parse(repo.getName()),
                        config -> DataRepository.builder()
                                .name(PxConfig.JSON_FORMATTER
                                        .asFormatter()
                                        .formatValueAsString(config)
                                        .orElse(""))
                                .build())
                .with("config");
    }

    private static TypedId<List<Database>> initIdOfDatabases(URI base) {
        return TypedId.of(
                        base,
                        DataRepository::getDatabases,
                        databases ->
                                DataRepository.builder().databases(databases).build())
                .with("databases");
    }

    private static TypedId<List<Flow>> initIdOfTables(URI base) {
        return TypedId.of(
                        base,
                        DataRepository::getFlows,
                        flows -> DataRepository.builder().flows(flows).build())
                .with("tables");
    }

    private static TypedId<Structure> initIdOfMeta(URI base) {
        return TypedId.of(
                        base,
                        repo -> repo.getStructures().stream().findFirst().orElse(null),
                        struct -> DataRepository.builder().structure(struct).build())
                .with("meta");
    }

    @Override
    public @NonNull Marker getMarker() {
        return decorated.getMarker();
    }

    @Override
    public @NonNull URI ping(@NonNull Languages languages) throws IOException {
        return decorated.ping(languages);
    }

    @Override
    public @NonNull List<Database> getDataBases(@NonNull Languages languages) throws IOException {
        return initIdOfDatabases(base.apply(languages))
                .load(cache, () -> decorated.getDataBases(languages), ignore -> ttl);
    }

    @Override
    public @NonNull List<Flow> getTables(@NonNull String dbId, @NonNull Languages languages) throws IOException {
        return initIdOfTables(base.apply(languages))
                .with(dbId)
                .load(cache, () -> decorated.getTables(dbId, languages), ignore -> ttl);
    }

    @Override
    public @NonNull Structure getMeta(@NonNull String dbId, @NonNull String tableId, @NonNull Languages languages)
            throws IOException, IllegalArgumentException {
        return initIdOfMeta(base.apply(languages))
                .with(dbId)
                .with(tableId)
                .load(cache, () -> decorated.getMeta(dbId, tableId, languages), ignore -> ttl);
    }

    @Override
    public @NonNull DataCursor getData(
            @NonNull String dbId,
            @NonNull String tableId,
            @NonNull Structure dsd,
            @NonNull Key key,
            @NonNull Languages languages)
            throws IOException, IllegalArgumentException {
        return decorated.getData(dbId, tableId, dsd, key, languages);
    }
}
