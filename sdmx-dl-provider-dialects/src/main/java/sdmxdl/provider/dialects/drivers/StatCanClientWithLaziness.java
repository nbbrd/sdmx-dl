package sdmxdl.provider.dialects.drivers;

import java.io.IOException;
import java.net.URI;
import java.util.List;
import java.util.function.Supplier;
import lombok.NonNull;
import sdmxdl.DataRepository;
import sdmxdl.Flow;
import sdmxdl.Languages;
import sdmxdl.provider.Marker;
import sdmxdl.provider.web.ClientDecorator;

@lombok.RequiredArgsConstructor
final class StatCanClientWithLaziness implements StatCanClient, ClientDecorator {

    @lombok.NonNull private final Supplier<StatCanClient> supplier;

    @lombok.Getter(lazy = true)
    private final @lombok.NonNull StatCanClient decorated = supplier.get();

    @Override
    public @NonNull Marker getMarker() {
        return getDecorated().getMarker();
    }

    @Override
    public @NonNull List<Flow> getFlows(@NonNull Languages languages) throws IOException {
        return getDecorated().getFlows(languages);
    }

    @Override
    public @NonNull DataRepository getStructAndData(int productId, @NonNull Languages languages) throws IOException {
        return getDecorated().getStructAndData(productId, languages);
    }

    @Override
    public @NonNull URI ping(@NonNull Languages languages) throws IOException {
        return getDecorated().ping(languages);
    }
}
