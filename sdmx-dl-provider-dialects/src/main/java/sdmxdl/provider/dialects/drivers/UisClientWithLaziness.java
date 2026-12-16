package sdmxdl.provider.dialects.drivers;

import java.io.IOException;
import java.net.URI;
import java.util.List;
import java.util.function.Supplier;
import lombok.NonNull;
import sdmxdl.DataSet;
import sdmxdl.Flow;
import sdmxdl.Languages;
import sdmxdl.Structure;
import sdmxdl.provider.Marker;
import sdmxdl.provider.web.ClientDecorator;

@lombok.RequiredArgsConstructor
final class UisClientWithLaziness implements UisClient, ClientDecorator {

    @lombok.NonNull private final Supplier<UisClient> supplier;

    @lombok.Getter(lazy = true)
    private final @lombok.NonNull UisClient decorated = supplier.get();

    @Override
    public @NonNull Marker getMarker() {
        return getDecorated().getMarker();
    }

    @Override
    public @NonNull List<Flow> getIndicators(@NonNull Languages languages) throws IOException {
        return getDecorated().getIndicators(languages);
    }

    @Override
    public @NonNull Structure getStructure(@NonNull Languages languages) throws IOException {
        return getDecorated().getStructure(languages);
    }

    @Override
    public @NonNull DataSet getData(@NonNull String indicatorCode, @NonNull Languages languages) throws IOException {
        return getDecorated().getData(indicatorCode, languages);
    }

    @Override
    public @NonNull URI ping(@NonNull Languages languages) throws IOException {
        return getDecorated().ping(languages);
    }
}
