/*
 * Copyright 2015 National Bank of Belgium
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
package sdmxdl.web;

import static java.util.Comparator.comparing;
import static java.util.stream.Collectors.groupingBy;
import static java.util.stream.Collectors.toList;

import internal.sdmxdl.SearchSupport;
import internal.sdmxdl.ext.PersistenceLoader;
import internal.sdmxdl.web.FlowIndexCache;
import internal.sdmxdl.web.FlowIndexCache.SourceFlows;
import internal.sdmxdl.web.HybridSearch;
import internal.sdmxdl.web.SourceIcons;
import internal.sdmxdl.web.spi.*;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.net.URI;
import java.time.Clock;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;
import java.util.stream.Collector;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.AccessLevel;
import lombok.NonNull;
import nbbrd.design.StaticFactoryMethod;
import org.jspecify.annotations.Nullable;
import sdmxdl.*;
import sdmxdl.EventListener;
import sdmxdl.ext.Persistence;
import sdmxdl.web.spi.*;

/**
 * @author Philippe Charles
 */
@lombok.Value
@lombok.Builder(toBuilder = true)
@lombok.EqualsAndHashCode(callSuper = false)
public class SdmxWebManager extends SdmxManager<WebSource> {

    @StaticFactoryMethod
    public static @NonNull SdmxWebManager ofServiceLoader() {
        return SdmxWebManager.builder()
                .drivers(DriverLoader.load())
                .monitors(MonitorLoader.load())
                .networking(NetworkingLoader.load())
                .caching(WebCachingLoader.load())
                .persistences(PersistenceLoader.load())
                .authenticators(AuthenticatorLoader.load())
                .registry(RegistryLoader.load())
                .iconProviders(IconProviderLoader.load())
                .scoringProviders(SearchScoringProviderLoader.load())
                .build();
    }

    @StaticFactoryMethod
    public static @NonNull SdmxWebManager noOp() {
        return SdmxWebManager.builder().build();
    }

    @lombok.Singular
    @NonNull List<Driver> drivers;

    @lombok.Singular
    @NonNull List<Monitor> monitors;

    @lombok.Builder.Default
    @NonNull Networking networking = Networking.getDefault();

    @lombok.Builder.Default
    @NonNull WebCaching caching = WebCaching.noOp();

    @Nullable Function<? super WebSource, EventListener> onEvent;

    @Nullable Function<? super WebSource, ErrorListener> onError;

    @lombok.Singular
    @NonNull List<Persistence> persistences;

    @lombok.Singular
    @NonNull List<Authenticator> authenticators;

    @lombok.Builder.Default
    @NonNull Registry registry = Registry.noOp();

    @Nullable EventListener onRegistryEvent;

    @Nullable ErrorListener onRegistryError;

    @lombok.Singular
    @NonNull List<IconProvider> iconProviders;

    @lombok.Singular
    @NonNull List<SearchScoringProvider> scoringProviders;

    /**
     * Whether {@link #searchFlows(WebFlowsRequest)} keeps the flows of the sources and their search
     * indexes in memory instead of loading the sources on each request.
     * Cached flows are served while they are refreshed in the background once older than
     * {@link #getFlowIndexTtl()}. Disabled by default.
     */
    boolean flowIndexEnabled;

    /**
     * Time after which the flows kept by {@link #isFlowIndexEnabled()} are refreshed. Defaults to 3 hours.
     */
    @lombok.Builder.Default
    java.time.@NonNull Duration flowIndexTtl = DEFAULT_FLOW_INDEX_TTL;

    @lombok.Getter(lazy = true, value = AccessLevel.PRIVATE)
    @lombok.EqualsAndHashCode.Exclude
    @lombok.ToString.Exclude
    @NonNull FlowIndexCache flowIndexCache = initLazyFlowIndexCache();

    @lombok.Getter(lazy = true)
    @NonNull List<WebSource> customSources =
            initLazyCustomSources(getRegistry(), getPersistences(), getOnRegistryEvent(), getOnRegistryError());

    @lombok.Getter(lazy = true)
    @NonNull List<WebSource> defaultSources = initLazyDefaultSources(getDrivers());

    @lombok.Getter(lazy = true)
    @NonNull SortedMap<String, WebSource> sources = initLazySourceMap(getCustomSources(), getDefaultSources());

    @lombok.Getter(lazy = true, value = AccessLevel.PRIVATE)
    @NonNull WebContext context = initLazyContext();

    public @NonNull SdmxWebManager warmupAsync() {
        Executors.newSingleThreadExecutor(SdmxWebManager::newLowPriorityDaemonThread)
                .execute(networking::warmupNetwork);
        return this;
    }

    public @NonNull Connection getConnection(@NonNull String name, @NonNull Languages languages) throws IOException {
        WebSource source = lookupSource(name).orElseThrow(() -> newMissingSource(name));

        return getConnection(source, languages);
    }

    @Override
    public @NonNull Connection getConnection(@NonNull WebSource source, @NonNull Languages languages)
            throws IOException {
        Driver driver = lookupDriverById(source.getDriver())
                .orElseThrow(() -> new IOException("Failed to find a suitable driver for '" + source + "'"));

        if (onEvent != null) {
            EventListener listener = onEvent.apply(source);
            if (listener != null) {
                listener.accept("DRIVER", "Using driver '" + driver.getDriverId() + "'", 0);
            }
        }

        return driver.connect(source, languages, getContext());
    }

    /**
     * @deprecated use {@link #checkHealth(WebHealthRequest)} with {@link HealthCheck#MONITOR} instead
     */
    @Deprecated
    public @NonNull MonitorReport getMonitorReport(@NonNull String name) throws IOException {
        WebSource source = lookupSource(name).orElseThrow(() -> newMissingSource(name));

        return getMonitorReport(source);
    }

    /**
     * @deprecated use {@link #checkHealth(WebHealthRequest)} with {@link HealthCheck#MONITOR} instead
     */
    @Deprecated
    public @NonNull MonitorReport getMonitorReport(@NonNull WebSource source) throws IOException {
        return loadMonitorReport(source);
    }

    /**
     * Checks the health of the requested web sources.
     * <p>
     * Each requested {@linkplain WebHealthRequest#getChecks() check} is performed on every
     * {@linkplain WebHealthRequest#getSources() source}, in parallel unless
     * {@linkplain WebHealthRequest#isParallel() disabled}. Failures of individual checks are
     * reported in the returned reports instead of being thrown.
     *
     * @param request the non-null request describing the sources and the checks to perform
     * @return a non-null list of reports, sorted by source id
     * @throws IOException if a requested source cannot be found
     */
    public @NonNull List<HealthReport> checkHealth(@NonNull WebHealthRequest request) throws IOException {
        List<WebSource> sources = new ArrayList<>();
        if (request.getSources().isEmpty()) {
            getSources().values().stream().filter(source -> !source.isAlias()).forEach(sources::add);
        } else {
            for (String name : request.getSources()) {
                sources.add(lookupSource(name).orElseThrow(() -> newMissingSource(name)));
            }
        }
        if (request.getChecks().contains(HealthCheck.ACCESS)) {
            networking.warmupNetwork();
        }
        return (request.isParallel() ? sources.parallelStream() : sources.stream())
                .map(source -> checkHealth(source, request.getChecks()))
                .sorted(comparing(HealthReport::getSource))
                .collect(toList());
    }

    /**
     * Checks the health of a single web source.
     *
     * @param name   the non-null source id
     * @param checks the non-null checks to perform
     * @return a non-null report
     * @throws IOException if the source cannot be found
     * @see #checkHealth(WebHealthRequest)
     */
    public @NonNull HealthReport checkHealth(@NonNull String name, @NonNull Set<HealthCheck> checks)
            throws IOException {
        WebSource source = lookupSource(name).orElseThrow(() -> newMissingSource(name));
        if (checks.contains(HealthCheck.ACCESS)) {
            networking.warmupNetwork();
        }
        return checkHealth(source, checks);
    }

    private HealthReport checkHealth(WebSource source, Set<HealthCheck> checks) {
        HealthReport.Builder result = HealthReport.builder().source(source.getId());
        MonitorReport monitor = null;
        if (checks.contains(HealthCheck.MONITOR)) {
            if (source.getMonitor() == null) {
                result.monitorError("No monitor defined");
            } else {
                try {
                    monitor = loadMonitorReport(source);
                } catch (IOException | IllegalArgumentException ex) {
                    result.monitorError(ex.getMessage());
                }
            }
        }
        AccessReport access =
                checks.contains(HealthCheck.ACCESS) ? using(source).checkAccess() : null;
        return result.monitor(monitor)
                .access(access)
                .verdict(HealthVerdict.of(monitor != null ? monitor.getStatus() : null, access))
                .build();
    }

    private MonitorReport loadMonitorReport(WebSource source) throws IOException {
        URI monitorURI = source.getMonitor();

        if (monitorURI == null) {
            throw new IOException("Missing monitor URI for '" + source + "'");
        }

        Monitor monitor = lookupMonitor(monitorURI.getScheme())
                .orElseThrow(() -> new IOException("Failed to find a suitable monitoring for '" + source + "'"));

        return monitor.getReport(source, getContext());
    }

    /**
     * Gets all the variants of the icon of a web source.
     *
     * @param name the non-null source id
     * @return a non-null list of icons, empty if the source has no usable icon
     * @throws IOException if the source cannot be found
     * @see #getIcons(WebSource)
     */
    public @NonNull List<SourceIcon> getIcons(@NonNull String name) throws IOException {
        return getIcons(lookupSource(name).orElseThrow(() -> newMissingSource(name)));
    }

    /**
     * Gets all the variants of the icon of a web source.
     * <p>
     * The {@linkplain WebSource#getIcon() icon URI} of the source is resolved as follows:
     * <ul>
     *     <li>{@code data:} URIs are decoded inline, without any network access</li>
     *     <li>{@code sdmx-dl:icon/<name>} URIs are resolved by the {@linkplain #getIconProviders() icon providers},
     *     the first non-empty answer wins</li>
     *     <li>other URIs are not supported</li>
     * </ul>
     * Invalid icons are reported to the error listener of the source and ignored.
     *
     * @param source the non-null source
     * @return a non-null list of icons, empty if the source has no usable icon
     */
    public @NonNull List<SourceIcon> getIcons(@NonNull WebSource source) {
        URI icon = source.getIcon();
        if (icon == null) {
            return Collections.emptyList();
        }
        try {
            if (SourceIcons.isDataURI(icon)) {
                return Collections.singletonList(SourceIcons.parseDataURI(icon));
            }
            String iconName = SourceIcons.getBundledIconNameOrNull(icon);
            if (iconName != null) {
                return loadBundledIcons(source, iconName);
            }
        } catch (IllegalArgumentException ex) {
            reportIconError(source, "Invalid icon '" + abbreviate(icon) + "'", new IOException(ex.getMessage(), ex));
        }
        return Collections.emptyList();
    }

    /**
     * Gets the variant of the icon of a web source that best matches a size.
     *
     * @param name the non-null source id
     * @param size a positive size in pixels
     * @return a non-null optional icon
     * @throws IOException              if the source cannot be found
     * @throws IllegalArgumentException if the size is not positive
     * @see SourceIcon#findBest(Collection, int)
     */
    public @NonNull Optional<SourceIcon> getIcon(@NonNull String name, int size)
            throws IOException, IllegalArgumentException {
        return getIcon(lookupSource(name).orElseThrow(() -> newMissingSource(name)), size);
    }

    /**
     * Gets the variant of the icon of a web source that best matches a size.
     *
     * @param source the non-null source
     * @param size   a positive size in pixels
     * @return a non-null optional icon
     * @throws IllegalArgumentException if the size is not positive
     * @see SourceIcon#findBest(Collection, int)
     */
    public @NonNull Optional<SourceIcon> getIcon(@NonNull WebSource source, int size) throws IllegalArgumentException {
        if (size <= 0) {
            throw new IllegalArgumentException("Size must be positive");
        }
        return SourceIcon.findBest(getIcons(source), size);
    }

    private List<SourceIcon> loadBundledIcons(WebSource source, String iconName) {
        for (IconProvider provider : iconProviders) {
            try {
                List<SourceIcon> result = provider.getIcons(iconName);
                if (!result.isEmpty()) {
                    return result;
                }
            } catch (IOException | RuntimeException ex) {
                reportIconError(
                        source,
                        "Failed to load icon '" + iconName + "' from '" + provider.getIconProviderId() + "'",
                        ex instanceof IOException ? (IOException) ex : new IOException(ex));
            }
        }
        return Collections.emptyList();
    }

    private void reportIconError(WebSource source, String message, IOException error) {
        if (onError != null) {
            ErrorListener listener = onError.apply(source);
            if (listener != null) {
                listener.accept("ICON", message, error);
            }
        }
    }

    private static String abbreviate(URI uri) {
        String result = uri.toString();
        return result.length() > 64 ? result.substring(0, 64) + "..." : result;
    }

    /**
     * Lists the web sources known to this manager, applying the filtering, ranking and
     * limit options carried by the given request.
     * <p>
     * Sources are first restricted to non-alias sources whose confidentiality is allowed
     * by {@link WebSourcesRequest#getConfidentialityThreshold()}. Then:
     * <ul>
     *     <li>if the request has no query ({@link HasSearch#NO_QUERY}), all the remaining
     *     sources match and are sorted by {@linkplain WebSource#getId() id}</li>
     *     <li>otherwise, the remaining sources are ranked by relevance to
     *     {@link WebSourcesRequest#getQuery()} using {@link Search#ofSources(Collection, Languages)}</li>
     * </ul>
     * Matches are then paged according to {@link WebSourcesRequest#getOffset()} and
     * {@link WebSourcesRequest#getEffectiveMaxResults()}.
     *
     * @param request the non-null request describing the query, threshold and paging to apply
     * @return a non-null page of matching web sources with the total number of matches
     * @throws IllegalArgumentException if the paging parameters are invalid
     */
    public @NonNull SearchResult<WebSource> listSources(@NonNull WebSourcesRequest request) {
        Collection<WebSource> result = getSources().values().stream()
                .filter(source -> !source.isAlias())
                .filter(request.getConfidentialityThreshold()::isAllowedIn)
                .collect(toList());
        return SearchSupport.search(
                result,
                request,
                comparing(WebSource::getId),
                items -> HybridSearch.ofSources(items, request.getLanguages(), getScoringProviders()),
                UnaryOperator.identity());
    }

    /**
     * Searches the flows of several web sources at once, applying the filtering, ranking and
     * paging options carried by the given request.
     * <p>
     * The {@linkplain WebFlowsRequest#getSources() requested sources} (or every non-alias source
     * allowed by {@link WebFlowsRequest#getEffectiveConfidentialityThreshold()} if none is requested) are
     * loaded in parallel, including all their databases. Sources, or databases, that fail or do
     * not answer before {@link WebFlowsRequest#getTimeout()} are reported as
     * {@linkplain WebFlowsResult#getFailures() failures} instead of being thrown, and the flows
     * already loaded are kept. Then:
     * <ul>
     *     <li>if the request has no query ({@link HasSearch#NO_QUERY}), all the flows match and
     *     are sorted by source id, database and flow ref</li>
     *     <li>otherwise, the flows are ranked by relevance to {@link WebFlowsRequest#getQuery()}
     *     using {@link Search#ofFlowEntries(Collection, Languages)}</li>
     * </ul>
     * Matches are then paged according to {@link WebFlowsRequest#getOffset()} and
     * {@link WebFlowsRequest#getEffectiveMaxResults()}.
     * <p>
     * If {@link #isFlowIndexEnabled()}, the flows of each source and the search indexes are kept
     * in memory: only the sources missing from that cache are loaded within the timeout, and the
     * expired ones are served while they are refreshed in the background.
     *
     * @param request the non-null request describing the sources, query and paging to apply
     * @return a non-null page of matching flows with the total number of matches and the failures
     * @throws IOException              if a requested source cannot be found or is not allowed
     * @throws IllegalArgumentException if the paging or truncate parameters are invalid
     */
    public @NonNull WebFlowsResult searchFlows(@NonNull WebFlowsRequest request) throws IOException {
        request.getEffectiveOffset();
        request.getEffectiveMaxResults();
        SearchSupport.checkTruncate(request.getTruncate());

        Confidentiality threshold = request.getEffectiveConfidentialityThreshold();
        List<WebSource> sources = new ArrayList<>();
        if (request.getSources().isEmpty()) {
            getSources().values().stream()
                    .filter(source -> !source.isAlias())
                    .filter(threshold::isAllowedIn)
                    .forEach(sources::add);
        } else {
            for (String name : request.getSources()) {
                sources.add(
                        lookupSource(name).filter(threshold::isAllowedIn).orElseThrow(() -> newMissingSource(name)));
            }
        }

        if (isFlowIndexEnabled()) {
            FlowIndexCache.Snapshot snapshot = getFlowIndexCache()
                    .load(sources, request.getLanguages(), request.getTimeout(), this::loadFlowEntries);
            return toWebFlowsResult(
                    snapshot.getEntries(),
                    new ArrayList<>(snapshot.getFailures()),
                    request,
                    items -> getFlowIndexCache().index(snapshot, this::newFlowEntrySearch));
        }

        List<FlowEntry> entries = new ArrayList<>();
        List<SourceFailure> failures = new ArrayList<>();
        if (!sources.isEmpty()) {
            loadFlowEntries(sources, request, entries, failures);
        }
        return toWebFlowsResult(entries, failures, request, items -> newFlowEntrySearch(items, request));
    }

    private Search<FlowEntry> newFlowEntrySearch(Collection<FlowEntry> items, WebFlowsRequest request) {
        return HybridSearch.ofFlowEntries(items, request.getLanguages(), getScoringProviders());
    }

    private Search<FlowEntry> newFlowEntrySearch(FlowIndexCache.Snapshot snapshot) {
        return HybridSearch.ofFlowEntries(snapshot.getEntries(), snapshot.getLanguages(), getScoringProviders());
    }

    private static WebFlowsResult toWebFlowsResult(
            List<FlowEntry> entries,
            List<SourceFailure> failures,
            WebFlowsRequest request,
            Function<Collection<FlowEntry>, Search<FlowEntry>> engine) {
        failures.sort(comparing(SourceFailure::getSource));

        SearchResult<FlowEntry> result = SearchSupport.search(
                entries,
                request,
                comparing((FlowEntry entry) -> entry.getSource().getId())
                        .thenComparing(entry -> entry.getDatabase().getId())
                        .thenComparing(entry -> entry.getFlow().getRef()),
                engine,
                flowEntryTransformer(request));
        return WebFlowsResult.builder()
                .items(result.getItems())
                .total(result.getTotal())
                .scores(result.getScores())
                .failures(failures)
                .build();
    }

    // workers share no mutable state: only the calling thread fills the lists, so late answers are simply ignored
    private void loadFlowEntries(
            List<WebSource> sources, WebFlowsRequest request, List<FlowEntry> entries, List<SourceFailure> failures)
            throws IOException {
        long deadline = request.getTimeout() != null
                ? System.nanoTime() + request.getTimeout().toNanos()
                : 0;
        ExecutorService executor = Executors.newFixedThreadPool(
                Math.min(sources.size(), MAX_SEARCH_THREADS), SdmxWebManager::newDaemonThread);
        try {
            Map<WebSource, Future<SourceFlows>> futures = new LinkedHashMap<>();
            for (WebSource source : sources) {
                futures.put(source, executor.submit(() -> loadFlowEntries(source, request.getLanguages())));
            }
            for (Map.Entry<WebSource, Future<SourceFlows>> future : futures.entrySet()) {
                String sourceId = future.getKey().getId();
                try {
                    SourceFlows flows = request.getTimeout() != null
                            ? future.getValue().get(Math.max(0, deadline - System.nanoTime()), TimeUnit.NANOSECONDS)
                            : future.getValue().get();
                    entries.addAll(flows.getEntries());
                    failures.addAll(flows.getFailures());
                } catch (TimeoutException ex) {
                    failures.add(new SourceFailure(
                            sourceId,
                            DatabaseRef.NO_DATABASE,
                            new TimeoutException("No answer within " + request.getTimeout())));
                } catch (ExecutionException ex) {
                    Throwable cause = ex.getCause();
                    failures.add(new SourceFailure(
                            sourceId, DatabaseRef.NO_DATABASE, cause instanceof Exception ? (Exception) cause : ex));
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    throw new InterruptedIOException("Interrupted while searching flows");
                }
            }
        } finally {
            // late answers are not interrupted so that they can still fill the cache
            executor.shutdown();
        }
    }

    private SourceFlows loadFlowEntries(WebSource source, Languages languages) throws IOException {
        List<FlowEntry> entries = new ArrayList<>();
        List<SourceFailure> failures = new ArrayList<>();
        try (Connection connection = getConnection(source, languages)) {
            Set<DatabaseRef> databases = new LinkedHashSet<>();
            connection.getDatabases().forEach(database -> databases.add(database.getRef()));
            if (databases.isEmpty()) {
                databases.add(DatabaseRef.NO_DATABASE);
            }
            for (DatabaseRef database : databases) {
                try {
                    connection.getFlows(database).forEach(flow -> entries.add(new FlowEntry(source, database, flow)));
                } catch (IOException | RuntimeException ex) {
                    failures.add(new SourceFailure(source.getId(), database, ex));
                }
            }
        }
        return new SourceFlows(entries, failures);
    }

    private static UnaryOperator<FlowEntry> flowEntryTransformer(WebFlowsRequest request) {
        UnaryOperator<Flow> flowTransformer =
                SearchSupport.flowTransformer(request.isPlainText(), request.getTruncate());
        return entry -> new FlowEntry(entry.getSource(), entry.getDatabase(), flowTransformer.apply(entry.getFlow()));
    }

    public @NonNull Provider<WebSource> usingName(@NonNull String name) throws IOException {
        return using(lookupSource(name).orElseThrow(() -> newMissingSource(name)));
    }

    private Optional<WebSource> lookupSource(String name) {
        return Optional.ofNullable(getSources().get(name));
    }

    private Optional<Driver> lookupDriverById(String id) {
        return drivers.stream()
                .map(FailsafeDriver::wrap)
                .filter(driver -> id.equals(driver.getDriverId()))
                .findFirst();
    }

    private Optional<Monitor> lookupMonitor(String uriScheme) {
        return monitors.stream()
                .filter(monitor -> uriScheme.equals(monitor.getMonitorUriScheme()))
                .findFirst();
    }

    private WebContext initLazyContext() {
        return WebContext.builder()
                .caching(caching)
                .networking(networking)
                .onEvent(onEvent)
                .onError(onError)
                .authenticators(authenticators)
                .build();
    }

    private static List<WebSource> initLazyCustomSources(
            Registry registry, List<Persistence> persistences, EventListener onEvent, ErrorListener onError) {
        return registry.getSources(persistences, onEvent, onError).getSources();
    }

    private static List<WebSource> initLazyDefaultSources(List<Driver> drivers) {
        return drivers.stream()
                .flatMap(driver -> driver.getDefaultSources().stream())
                .filter(distinctByKey(WebSource::getId))
                .collect(toList());
    }

    private static SortedMap<String, WebSource> initLazySourceMap(
            List<WebSource> customSources, List<WebSource> defaultSources) {
        return Stream.concat(customSources.stream(), defaultSources.stream())
                .flatMap(SdmxWebManager::expandAliases)
                .collect(groupingBy(WebSource::getId, TreeMap::new, reducingByFirst()));
    }

    private static Stream<WebSource> expandAliases(WebSource source) {
        Stream<WebSource> first = Stream.of(source);
        return !source.getAliases().isEmpty()
                ? Stream.concat(first, source.getAliases().stream().map(source::alias))
                : first;
    }

    private static IOException newMissingSource(String name) {
        return new ResourceNotFoundException("Missing source '" + name + "'");
    }

    private static final int MAX_SEARCH_THREADS = 32;

    private static final java.time.Duration DEFAULT_FLOW_INDEX_TTL = java.time.Duration.ofHours(3);

    private FlowIndexCache initLazyFlowIndexCache() {
        ThreadPoolExecutor executor = new ThreadPoolExecutor(
                MAX_SEARCH_THREADS,
                MAX_SEARCH_THREADS,
                1,
                TimeUnit.MINUTES,
                new LinkedBlockingQueue<>(),
                SdmxWebManager::newDaemonThread);
        executor.allowCoreThreadTimeOut(true);
        return new FlowIndexCache(getFlowIndexTtl(), Clock.systemUTC(), executor);
    }

    private static Thread newDaemonThread(Runnable runnable) {
        Thread result = new Thread(runnable);
        result.setDaemon(true);
        return result;
    }

    private static <T> Collector<T, ?, T> reducingByFirst() {
        return Collectors.reducing(null, (first, last) -> first == null ? last : first);
    }

    private static <T> Predicate<T> distinctByKey(Function<? super T, ?> keyExtractor) {
        Set<Object> seen = ConcurrentHashMap.newKeySet();
        return t -> seen.add(keyExtractor.apply(t));
    }

    @StaticFactoryMethod(Thread.class)
    public static @NonNull Thread newLowPriorityDaemonThread(@NonNull Runnable runnable) {
        Thread result = new Thread(runnable);
        result.setDaemon(true);
        result.setPriority(Thread.MIN_PRIORITY);
        return result;
    }

    @StaticFactoryMethod(EventListener.class)
    public static EventListener printEvent(WebSource source) {
        return (marker, message) -> System.out.println("[" + source.getId() + "] (" + marker + ") " + message);
    }

    @StaticFactoryMethod(ErrorListener.class)
    public static ErrorListener printError(WebSource source) {
        return (marker, message, error) ->
                System.err.println("[" + source.getId() + "] (" + marker + ") " + message + ": " + error.getMessage());
    }
}
