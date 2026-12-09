package sdmxdl.provider.web;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Stream;
import lombok.NonNull;
import sdmxdl.*;
import sdmxdl.provider.DataRef;
import sdmxdl.provider.Marker;

/**
 * Decorator that stops a data stream as soon as it exceeds a maximum number of series.
 */
@lombok.RequiredArgsConstructor
final class MaxSeriesRestClientDecorator implements RestClientDecorator {

    @lombok.Getter
    @lombok.NonNull private final RestClient decorated;

    private final long maxSeries;

    @Override
    public @NonNull Marker getMarker() {
        return decorated.getMarker();
    }

    @Override
    public @NonNull List<Flow> getFlows() throws IOException {
        return decorated.getFlows();
    }

    @Override
    public @NonNull Structure getStructure(@NonNull StructureRef ref) throws IOException {
        return decorated.getStructure(ref);
    }

    @Override
    public @NonNull Stream<Series> getData(@NonNull DataRef ref, @NonNull Structure dsd) throws IOException {
        AtomicLong count = new AtomicLong();
        return decorated.getData(ref, dsd).peek(series -> {
            if (count.incrementAndGet() > maxSeries) {
                throw new UncheckedIOException(newTooManySeries(ref));
            }
        });
    }

    private TooManySeriesException newTooManySeries(DataRef ref) {
        return new TooManySeriesException(
                String.format(
                        Locale.ROOT,
                        "Too many series for '%s' with key '%s': more than %d (see property '%s'); narrow the key",
                        ref.getFlowRef(),
                        ref.getQuery().getKey(),
                        maxSeries,
                        DriverProperties.MAX_SERIES_PROPERTY.getKey()),
                maxSeries);
    }

    @Override
    public @NonNull Codelist getCodelist(@NonNull CodelistRef ref) throws IOException {
        return decorated.getCodelist(ref);
    }

    @Override
    public @NonNull Set<Feature> getSupportedFeatures() throws IOException {
        return decorated.getSupportedFeatures();
    }

    @Override
    public boolean isTrailingWildcardsSupported() throws IOException {
        return decorated.isTrailingWildcardsSupported();
    }

    @NonNull @Override
    public Optional<URI> testClient() throws IOException {
        return decorated.testClient();
    }
}
