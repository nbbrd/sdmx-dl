package sdmxdl.provider.web;

import java.util.function.Supplier;
import lombok.NonNull;

@lombok.RequiredArgsConstructor
final class LazyRestClientDecorator implements RestClientDecorator {

    private final @NonNull Supplier<RestClient> supplier;

    @lombok.Getter(lazy = true)
    private final @NonNull RestClient decorated = supplier.get();
}
