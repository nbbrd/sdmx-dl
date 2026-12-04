package internal.sdmxdl.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import sdmxdl.DatabaseRef;
import sdmxdl.Flow;
import sdmxdl.FlowRef;
import sdmxdl.Languages;
import sdmxdl.StructureRef;
import sdmxdl.web.FlowEntry;
import sdmxdl.web.Search;
import sdmxdl.web.SourceFailure;
import sdmxdl.web.WebSource;

class FlowIndexCacheTest {

    private static final Duration TTL = Duration.ofHours(3);
    private static final WebSource A = source("A");
    private static final WebSource B = source("B");

    private final MutableClock clock = new MutableClock();

    @Test
    void testLoadMissingOnceThenServeCached() throws IOException {
        CountingLoader loader = new CountingLoader();
        FlowIndexCache cache = new FlowIndexCache(TTL, clock, Runnable::run);

        FlowIndexCache.Snapshot first = cache.load(Arrays.asList(A, B), Languages.ANY, null, loader);
        assertThat(first.getEntries())
                .extracting(o -> o.getSource().getId(), o -> o.getFlow().getName())
                .containsExactly(tuple("A", "A1"), tuple("B", "B1"));
        assertThat(first.getFailures()).isEmpty();

        FlowIndexCache.Snapshot second = cache.load(Arrays.asList(A, B), Languages.ANY, null, loader);
        assertThat(second.getSegments()).containsExactlyElementsOf(first.getSegments());
        assertThat(loader.count).hasValue(2);

        cache.load(Collections.singletonList(A), Languages.parse("fr"), null, loader);
        assertThat(loader.count).describedAs("one segment per languages").hasValue(3);
    }

    @Test
    void testServeStaleWhileRefreshing() throws IOException {
        CountingLoader loader = new CountingLoader();
        FlowIndexCache cache = new FlowIndexCache(TTL, clock, Runnable::run);

        cache.load(Collections.singletonList(A), Languages.ANY, null, loader);

        clock.add(TTL.minusSeconds(1));
        cache.load(Collections.singletonList(A), Languages.ANY, null, loader);
        assertThat(loader.count).describedAs("not expired").hasValue(1);

        clock.add(Duration.ofSeconds(1));
        assertThat(cache.load(Collections.singletonList(A), Languages.ANY, null, loader)
                        .getEntries())
                .describedAs("expired segment served while refreshed")
                .extracting(o -> o.getFlow().getName())
                .containsExactly("A1");
        assertThat(loader.count).hasValue(2);

        assertThat(cache.load(Collections.singletonList(A), Languages.ANY, null, loader)
                        .getEntries())
                .describedAs("refreshed segment")
                .extracting(o -> o.getFlow().getName())
                .containsExactly("A2");
        assertThat(loader.count).hasValue(2);
    }

    @Test
    void testFailures() throws IOException {
        AtomicReference<IOException> error = new AtomicReference<>(new IOException("boom"));
        CountingLoader loader = new CountingLoader(error);
        FlowIndexCache cache = new FlowIndexCache(TTL, clock, Runnable::run);

        assertThat(cache.load(Collections.singletonList(A), Languages.ANY, null, loader))
                .describedAs("failed source reported and not cached")
                .satisfies(o -> assertThat(o.getEntries()).isEmpty())
                .extracting(FlowIndexCache.Snapshot::getFailures)
                .satisfies(o -> assertThat(o)
                        .extracting(SourceFailure::getSource, SourceFailure::getCause)
                        .containsExactly(tuple("A", error.get())));

        error.set(null);
        assertThat(cache.load(Collections.singletonList(A), Languages.ANY, null, loader)
                        .getEntries())
                .describedAs("missing source retried on each request")
                .hasSize(1);
        assertThat(loader.count).hasValue(2);

        error.set(new IOException("boom"));
        clock.add(TTL);
        assertThat(cache.load(Collections.singletonList(A), Languages.ANY, null, loader))
                .describedAs("failed refresh keeps the previous segment")
                .returns(Collections.emptyList(), FlowIndexCache.Snapshot::getFailures)
                .extracting(FlowIndexCache.Snapshot::getEntries)
                .satisfies(o ->
                        assertThat(o).extracting(e -> e.getFlow().getName()).containsExactly("A1"));
        assertThat(loader.count).hasValue(3);

        cache.load(Collections.singletonList(A), Languages.ANY, null, loader);
        assertThat(loader.count).describedAs("no retry before delay").hasValue(3);

        clock.add(FlowIndexCache.RETRY_DELAY);
        cache.load(Collections.singletonList(A), Languages.ANY, null, loader);
        assertThat(loader.count).describedAs("retry after delay").hasValue(4);
    }

    @Test
    void testSegmentWithFailedDatabasesExpiresAfterRetryDelay() throws IOException {
        AtomicInteger count = new AtomicInteger();
        FlowIndexCache.Loader loader = (source, languages) -> {
            count.incrementAndGet();
            return new FlowIndexCache.SourceFlows(
                    Collections.emptyList(),
                    Collections.singletonList(
                            new SourceFailure(source.getId(), DatabaseRef.parse("db"), new IOException())));
        };
        FlowIndexCache cache = new FlowIndexCache(TTL, clock, Runnable::run);

        assertThat(cache.load(Collections.singletonList(A), Languages.ANY, null, loader)
                        .getFailures())
                .hasSize(1);
        assertThat(cache.load(Collections.singletonList(A), Languages.ANY, null, loader)
                        .getFailures())
                .describedAs("failed databases of cached segment still reported")
                .hasSize(1);
        assertThat(count).hasValue(1);

        clock.add(FlowIndexCache.RETRY_DELAY);
        cache.load(Collections.singletonList(A), Languages.ANY, null, loader);
        assertThat(count).hasValue(2);
    }

    @Test
    void testTimeoutAndLateAnswer() throws Exception {
        CountDownLatch release = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(1);
        CountingLoader counting = new CountingLoader();
        FlowIndexCache.Loader loader = (source, languages) -> {
            try {
                release.await();
                return counting.load(source, languages);
            } catch (InterruptedException ex) {
                throw new IOException(ex);
            } finally {
                done.countDown();
            }
        };
        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            FlowIndexCache cache = new FlowIndexCache(TTL, clock, executor);

            assertThat(cache.load(Collections.singletonList(A), Languages.ANY, Duration.ofMillis(10), loader)
                            .getFailures())
                    .extracting(SourceFailure::getSource, o -> o.getCause().getClass())
                    .containsExactly(tuple("A", TimeoutException.class));

            release.countDown();
            assertThat(done.await(10, TimeUnit.SECONDS)).isTrue();
            executor.shutdown();
            assertThat(executor.awaitTermination(10, TimeUnit.SECONDS)).isTrue();

            assertThat(cache.load(Collections.singletonList(A), Languages.ANY, Duration.ofMillis(10), loader)
                            .getEntries())
                    .describedAs("late answer fills the cache")
                    .hasSize(1);
            assertThat(counting.count).hasValue(1);
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void testIndexReuse() throws IOException {
        CountingLoader loader = new CountingLoader();
        FlowIndexCache cache = new FlowIndexCache(TTL, clock, Runnable::run);
        AtomicInteger builds = new AtomicInteger();
        java.util.function.Function<FlowIndexCache.Snapshot, Search<FlowEntry>> factory = snapshot -> {
            builds.incrementAndGet();
            return Search.ofFlowEntries(snapshot.getEntries(), snapshot.getLanguages());
        };

        Search<FlowEntry> first = cache.index(cache.load(Arrays.asList(A, B), Languages.ANY, null, loader), factory);
        assertThat(cache.index(cache.load(Arrays.asList(A, B), Languages.ANY, null, loader), factory))
                .isSameAs(first);
        assertThat(builds).hasValue(1);

        assertThat(cache.index(cache.load(Collections.singletonList(A), Languages.ANY, null, loader), factory))
                .describedAs("one index per set of sources")
                .isNotSameAs(first);
        assertThat(builds).hasValue(2);

        clock.add(TTL);
        cache.load(Arrays.asList(A, B), Languages.ANY, null, loader);
        Search<FlowEntry> refreshed =
                cache.index(cache.load(Arrays.asList(A, B), Languages.ANY, null, loader), factory);
        assertThat(refreshed).describedAs("rebuilt after refresh").isNotSameAs(first);
        assertThat(refreshed.search("A2", 1))
                .extracting(o -> o.getItem().getFlow().getName())
                .containsExactly("A2");
    }

    private static WebSource source(String id) {
        return WebSource.builder()
                .id(id)
                .driver("d")
                .endpointOf("http://localhost")
                .build();
    }

    private static final class CountingLoader implements FlowIndexCache.Loader {

        private final AtomicInteger count = new AtomicInteger();
        private final AtomicReference<IOException> error;

        CountingLoader() {
            this(new AtomicReference<>());
        }

        CountingLoader(AtomicReference<IOException> error) {
            this.error = error;
        }

        @Override
        public FlowIndexCache.SourceFlows load(WebSource source, Languages languages) throws IOException {
            int n = count.incrementAndGet();
            IOException ex = error.get();
            if (ex != null) {
                throw ex;
            }
            Flow flow = Flow.builder()
                    .ref(FlowRef.parse(source.getId() + n))
                    .structureRef(StructureRef.parse("S"))
                    .name(source.getId() + versionOf(source))
                    .build();
            List<FlowEntry> entries = Collections.singletonList(new FlowEntry(source, DatabaseRef.NO_DATABASE, flow));
            return new FlowIndexCache.SourceFlows(entries, Collections.emptyList());
        }

        // per-source version: count of successful loads of that source
        private final java.util.Map<String, AtomicInteger> versions = new java.util.concurrent.ConcurrentHashMap<>();

        private int versionOf(WebSource source) {
            return versions.computeIfAbsent(source.getId(), k -> new AtomicInteger())
                    .incrementAndGet();
        }
    }

    private static final class MutableClock extends Clock {

        private volatile Instant now = Instant.parse("2026-01-01T00:00:00Z");

        void add(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneId.of("UTC");
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}
