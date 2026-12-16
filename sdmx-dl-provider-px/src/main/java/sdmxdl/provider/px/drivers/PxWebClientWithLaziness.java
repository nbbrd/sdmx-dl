package sdmxdl.provider.px.drivers;

import java.io.IOException;
import java.net.URI;
import java.util.List;
import java.util.function.Supplier;
import lombok.NonNull;
import sdmxdl.*;
import sdmxdl.format.DataCursor;
import sdmxdl.provider.Marker;
import sdmxdl.provider.web.ClientDecorator;

@lombok.RequiredArgsConstructor
final class PxWebClientWithLaziness implements PxWebClient, ClientDecorator {

    @NonNull private final Supplier<PxWebClient> supplier;

    @lombok.Getter(lazy = true)
    private final @NonNull PxWebClient decorated = supplier.get();

    @Override
    public @NonNull Marker getMarker() {
        return getDecorated().getMarker();
    }

    @Override
    public @NonNull URI ping(@NonNull Languages languages) throws IOException {
        return getDecorated().ping(languages);
    }

    @Override
    public @NonNull List<Database> getDataBases(@NonNull Languages languages) throws IOException {
        return getDecorated().getDataBases(languages);
    }

    @Override
    public @NonNull List<Flow> getTables(@NonNull String dbId, @NonNull Languages languages) throws IOException {
        return getDecorated().getTables(dbId, languages);
    }

    @Override
    public @NonNull Structure getMeta(@NonNull String dbId, @NonNull String tablePath, @NonNull Languages languages)
            throws IOException {
        return getDecorated().getMeta(dbId, tablePath, languages);
    }

    @Override
    public @NonNull DataCursor getData(
            @NonNull String dbId,
            @NonNull String tablePath,
            @NonNull Structure dsd,
            @NonNull Key key,
            @NonNull Languages languages)
            throws IOException {
        return getDecorated().getData(dbId, tablePath, dsd, key, languages);
    }
}
