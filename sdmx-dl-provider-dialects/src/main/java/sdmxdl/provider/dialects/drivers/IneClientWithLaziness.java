package sdmxdl.provider.dialects.drivers;

import java.io.IOException;
import java.net.URI;
import java.util.List;
import java.util.function.Supplier;
import lombok.NonNull;
import sdmxdl.DataRepository;
import sdmxdl.Database;
import sdmxdl.Flow;
import sdmxdl.Languages;
import sdmxdl.provider.Marker;
import sdmxdl.provider.web.ClientDecorator;

@lombok.RequiredArgsConstructor
final class IneClientWithLaziness implements IneClient, ClientDecorator {

    @lombok.NonNull private final Supplier<IneClient> supplier;

    @lombok.Getter(lazy = true)
    private final @lombok.NonNull IneClient decorated = supplier.get();

    @Override
    public @NonNull Marker getMarker() {
        return getDecorated().getMarker();
    }

    @Override
    public @NonNull List<Database> getOperations(@NonNull Languages languages) throws IOException {
        return getDecorated().getOperations(languages);
    }

    @Override
    public @NonNull List<Flow> getTables(@NonNull String opCode, @NonNull Languages languages) throws IOException {
        return getDecorated().getTables(opCode, languages);
    }

    @Override
    public @NonNull DataRepository getTable(@NonNull String tableId, @NonNull Languages languages) throws IOException {
        return getDecorated().getTable(tableId, languages);
    }

    @Override
    public @NonNull URI ping(@NonNull Languages languages) throws IOException {
        return getDecorated().ping(languages);
    }
}
