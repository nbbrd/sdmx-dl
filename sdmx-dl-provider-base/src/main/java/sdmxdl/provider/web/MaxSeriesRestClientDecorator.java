package sdmxdl.provider.web;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Stream;
import lombok.NonNull;
import nbbrd.design.DirectImpl;
import nbbrd.design.NotThreadSafe;
import sdmxdl.*;
import sdmxdl.provider.DataRef;

/**
 * Decorator that stops a data stream as soon as it exceeds a maximum number of series.
 */
@DirectImpl
@NotThreadSafe
@lombok.RequiredArgsConstructor
final class MaxSeriesRestClientDecorator implements RestClientDecorator {

    @lombok.Getter
    @lombok.NonNull private final RestClient decorated;

    private final long maxSeries;

    @Override
    public @NonNull Stream<Series> getData(@NonNull DataRef ref, @NonNull Structure dsd, @NonNull Languages languages)
            throws IOException {
        AtomicLong count = new AtomicLong();
        return decorated.getData(ref, dsd, languages).peek(series -> {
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
}
