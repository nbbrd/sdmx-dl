/*
 * Copyright 2026 National Bank of Belgium
 *
 * Licensed under the EUPL, Version 1.1 or - as soon they will be approved
 * by the European Commission - subsequent versions of the EUPL (the "Licence");
 * You may not use this work except in compliance with the Licence.
 * You may obtain a copy of the Licence at:
 *
 * http://ec.europa.eu/idabc/eupl
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the Licence is distributed on an "AS IS" basis,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the Licence for the specific language governing permissions and
 * limitations under the Licence.
 */
package internal.sdmxdl.web;

import java.io.IOException;
import java.io.InterruptedIOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Function;
import lombok.NonNull;
import nbbrd.design.ThreadSafe;
import nbbrd.design.VisibleForTesting;
import org.jspecify.annotations.Nullable;
import sdmxdl.DatabaseRef;
import sdmxdl.Languages;
import sdmxdl.web.FlowEntry;
import sdmxdl.web.Search;
import sdmxdl.web.SourceFailure;
import sdmxdl.web.WebSource;

/**
 * In-memory cache of the flows of web sources and of the search indexes built on them,
 * used to serve cross-source flow searches without reloading every source on each request.
 * <p>
 * The flows of each source are kept as a separate segment per source and languages:
 * <ul>
 *     <li>a missing segment is loaded synchronously, within the request timeout; a late answer
 *     still fills the cache for the next requests</li>
 *     <li>an expired segment is served as is while it is refreshed in the background
 *     (stale-while-revalidate); a segment with failed databases expires after {@link #RETRY_DELAY}</li>
 *     <li>a source that fails to load is not cached and a failed refresh keeps the previous
 *     segment, retrying after {@link #RETRY_DELAY}</li>
 *     <li>concurrent loads of the same segment are shared</li>
 * </ul>
 * Search indexes are built per set of sources and languages, and reused as long as their
 * segments are unchanged.
 */
@ThreadSafe
public final class FlowIndexCache {

    @VisibleForTesting
    static final Duration RETRY_DELAY = Duration.ofMinutes(1);

    @VisibleForTesting
    static final int MAX_INDEXES = 8;

    /**
     * Loads the flows of a single source.
     */
    @FunctionalInterface
    public interface Loader {

        @NonNull SourceFlows load(@NonNull WebSource source, @NonNull Languages languages) throws IOException;
    }

    /**
     * Flows of a single source, with the databases that failed to load.
     */
    @lombok.Value
    public static class SourceFlows {

        @NonNull List<FlowEntry> entries;

        @NonNull List<SourceFailure> failures;
    }

    /**
     * Flows of several sources available at a given time.
     */
    @lombok.Value
    public static class Snapshot {

        @NonNull Languages languages;

        @NonNull List<WebSource> sources;

        @NonNull List<SourceFlows> segments;

        @NonNull List<SourceFailure> failures;

        public @NonNull List<FlowEntry> getEntries() {
            List<FlowEntry> result = new ArrayList<>();
            segments.forEach(segment -> result.addAll(segment.getEntries()));
            return result;
        }
    }

    private final Duration ttl;
    private final Clock clock;
    private final Executor executor;
    private final ConcurrentMap<SlotKey, Slot> slots = new ConcurrentHashMap<>();
    private final Map<IndexKey, Index> indexes = new LinkedHashMap<IndexKey, Index>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<IndexKey, Index> eldest) {
            return size() > MAX_INDEXES;
        }
    };

    public FlowIndexCache(@NonNull Duration ttl, @NonNull Clock clock, @NonNull Executor executor) {
        this.ttl = ttl;
        this.clock = clock;
        this.executor = executor;
    }

    /**
     * Gets the flows of the given sources, loading the missing ones and refreshing the expired ones.
     *
     * @param sources   the sources to get, in order
     * @param languages the languages of the flows
     * @param timeout   the maximum time to wait for missing sources, or null to wait indefinitely
     * @param loader    the loader of a single source
     * @return a non-null snapshot of the available flows and of the failures
     * @throws InterruptedIOException if interrupted while waiting for missing sources
     */
    public @NonNull Snapshot load(
            @NonNull List<WebSource> sources,
            @NonNull Languages languages,
            @Nullable Duration timeout,
            @NonNull Loader loader)
            throws InterruptedIOException {
        long deadline = timeout != null ? System.nanoTime() + timeout.toNanos() : 0;
        Instant now = clock.instant();

        Map<WebSource, Object> segmentOrFutureBySource = new LinkedHashMap<>();
        for (WebSource source : sources) {
            Slot slot = slots.computeIfAbsent(new SlotKey(source, languages), key -> new Slot());
            Loaded current = slot.current;
            if (current == null) {
                segmentOrFutureBySource.put(source, slot.refresh(source, languages, loader));
            } else {
                if (slot.needsRefresh(current, now)) {
                    slot.refresh(source, languages, loader);
                }
                segmentOrFutureBySource.put(source, current.getSegment());
            }
        }

        List<SourceFlows> segments = new ArrayList<>();
        List<SourceFailure> failures = new ArrayList<>();
        for (Map.Entry<WebSource, Object> item : segmentOrFutureBySource.entrySet()) {
            SourceFlows segment = item.getValue() instanceof SourceFlows
                    ? (SourceFlows) item.getValue()
                    : await(item.getKey(), (Future<?>) item.getValue(), timeout, deadline, failures);
            if (segment != null) {
                segments.add(segment);
                failures.addAll(segment.getFailures());
            }
        }

        return new Snapshot(
                languages,
                Collections.unmodifiableList(new ArrayList<>(sources)),
                Collections.unmodifiableList(segments),
                Collections.unmodifiableList(failures));
    }

    /**
     * Gets the search index of a snapshot, reusing the previous one if its segments are unchanged.
     *
     * @param snapshot the snapshot to index
     * @param factory  the factory of a search index from a snapshot
     * @return a non-null search index
     */
    public @NonNull Search<FlowEntry> index(
            @NonNull Snapshot snapshot, @NonNull Function<Snapshot, Search<FlowEntry>> factory) {
        IndexKey key = new IndexKey(snapshot.getSources(), snapshot.getLanguages());
        Index cached;
        synchronized (indexes) {
            cached = indexes.get(key);
        }
        if (cached != null && cached.isBuiltFrom(snapshot.getSegments())) {
            return cached.getSearch();
        }
        Index result = new Index(snapshot.getSegments(), factory.apply(snapshot));
        synchronized (indexes) {
            indexes.put(key, result);
        }
        return result.getSearch();
    }

    private static @Nullable SourceFlows await(
            WebSource source, Future<?> future, @Nullable Duration timeout, long deadline, List<SourceFailure> failures)
            throws InterruptedIOException {
        try {
            return (SourceFlows)
                    (timeout != null
                            ? future.get(Math.max(0, deadline - System.nanoTime()), TimeUnit.NANOSECONDS)
                            : future.get());
        } catch (TimeoutException ex) {
            failures.add(new SourceFailure(
                    source.getId(), DatabaseRef.NO_DATABASE, new TimeoutException("No answer within " + timeout)));
        } catch (ExecutionException ex) {
            failures.add(new SourceFailure(source.getId(), DatabaseRef.NO_DATABASE, unwrap(ex)));
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new InterruptedIOException("Interrupted while searching flows");
        }
        return null;
    }

    private static Exception unwrap(ExecutionException ex) {
        Throwable cause = ex.getCause();
        return cause instanceof Exception ? (Exception) cause : ex;
    }

    @lombok.Value
    private static class SlotKey {
        WebSource source;
        Languages languages;
    }

    @lombok.Value
    private static class IndexKey {
        List<WebSource> sources;
        Languages languages;
    }

    @lombok.Value
    private static class Loaded {
        SourceFlows segment;
        Instant loadedAt;
    }

    @lombok.Value
    private static class Index {
        List<SourceFlows> segments;
        Search<FlowEntry> search;

        boolean isBuiltFrom(List<SourceFlows> others) {
            if (segments.size() != others.size()) return false;
            for (int i = 0; i < segments.size(); i++) {
                if (segments.get(i) != others.get(i)) return false;
            }
            return true;
        }
    }

    private final class Slot {

        volatile @Nullable Loaded current;

        // guarded by this
        private @Nullable CompletableFuture<SourceFlows> pending;

        // guarded by this
        private @Nullable Instant failedAt;

        synchronized boolean needsRefresh(Loaded loaded, Instant now) {
            Duration maxAge =
                    loaded.getSegment().getFailures().isEmpty() || RETRY_DELAY.compareTo(ttl) > 0 ? ttl : RETRY_DELAY;
            return pending == null
                    && !now.isBefore(loaded.getLoadedAt().plus(maxAge))
                    && (failedAt == null || !now.isBefore(failedAt.plus(RETRY_DELAY)));
        }

        synchronized CompletableFuture<SourceFlows> refresh(WebSource source, Languages languages, Loader loader) {
            if (pending != null) {
                return pending;
            }
            CompletableFuture<SourceFlows> result = new CompletableFuture<>();
            pending = result;
            try {
                executor.execute(() -> complete(result, source, languages, loader));
            } catch (RejectedExecutionException ex) {
                onDone(result, null);
                result.completeExceptionally(ex);
            }
            return result;
        }

        private void complete(
                CompletableFuture<SourceFlows> result, WebSource source, Languages languages, Loader loader) {
            try {
                SourceFlows segment = loader.load(source, languages);
                onDone(result, segment);
                result.complete(segment);
            } catch (IOException | RuntimeException ex) {
                onDone(result, null);
                result.completeExceptionally(ex);
            }
        }

        private synchronized void onDone(CompletableFuture<SourceFlows> result, @Nullable SourceFlows segment) {
            if (pending == result) {
                pending = null;
            }
            if (segment != null) {
                current = new Loaded(segment, clock.instant());
                failedAt = null;
            } else {
                failedAt = clock.instant();
            }
        }
    }
}
