package sdmxdl.provider.web;

import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Stream;
import lombok.NonNull;
import nbbrd.design.DirectImpl;
import nbbrd.design.NotThreadSafe;
import sdmxdl.*;
import sdmxdl.provider.DataRef;

/**
 * Decorator that emits execution plan events for query operations and result summaries.
 */
@DirectImpl
@NotThreadSafe
@lombok.RequiredArgsConstructor
final class EventRestClientDecorator implements RestClientDecorator {

    private static final String QUERY_MARKER = "QUERY";
    private static final int DEPTH = 0;

    @lombok.Getter
    @lombok.NonNull private final RestClient decorated;

    @lombok.NonNull private final EventListener onEvent;

    @Override
    public @NonNull List<Flow> getFlows(@NonNull Languages languages) throws IOException {
        onEvent.accept(QUERY_MARKER, WebEvents.onFlowsQuery(), DEPTH);
        long start = System.currentTimeMillis();
        List<Flow> result = decorated.getFlows(languages);
        long elapsed = System.currentTimeMillis() - start;
        onEvent.accept(QUERY_MARKER, String.format(Locale.ROOT, "Got %d flows (%dms)", result.size(), elapsed), DEPTH);
        return result;
    }

    @Override
    public @NonNull Structure getStructure(@NonNull StructureRef ref, @NonNull Languages languages) throws IOException {
        onEvent.accept(QUERY_MARKER, WebEvents.onStructureQuery(ref), DEPTH);
        long start = System.currentTimeMillis();
        Structure result = decorated.getStructure(ref, languages);
        long elapsed = System.currentTimeMillis() - start;
        onEvent.accept(
                QUERY_MARKER,
                String.format(
                        Locale.ROOT,
                        "Got structure with %d dimensions (%dms)",
                        result.getDimensions().size(),
                        elapsed),
                DEPTH);
        return result;
    }

    @Override
    public @NonNull Stream<Series> getData(@NonNull DataRef ref, @NonNull Structure dsd, @NonNull Languages languages)
            throws IOException {
        onEvent.accept(QUERY_MARKER, WebEvents.onDataQuery(ref), DEPTH);
        long start = System.currentTimeMillis();
        Stream<Series> result = decorated.getData(ref, dsd, languages);
        AtomicLong seriesCount = new AtomicLong();
        AtomicLong obsCount = new AtomicLong();
        return result.peek(series -> {
                    seriesCount.incrementAndGet();
                    obsCount.addAndGet(series.getObs().size());
                })
                .onClose(() -> {
                    long elapsed = System.currentTimeMillis() - start;
                    onEvent.accept(
                            QUERY_MARKER, WebEvents.onDataReceived(seriesCount.get(), obsCount.get(), elapsed), DEPTH);
                });
    }
}
