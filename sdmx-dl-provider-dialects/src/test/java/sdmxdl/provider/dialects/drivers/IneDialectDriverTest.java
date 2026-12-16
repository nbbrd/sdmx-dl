package sdmxdl.provider.dialects.drivers;

import static nbbrd.io.text.BaseProperty.keysOf;
import static org.assertj.core.api.Assertions.assertThat;
import static sdmxdl.provider.dialects.drivers.IneClientConverter.*;
import static sdmxdl.provider.ri.http.CachingDecoration.HTTP_CACHING_PROPERTY;
import static sdmxdl.provider.ri.http.CookieDecoration.COOKIE_PROPERTY;
import static sdmxdl.provider.ri.http.DumpingDecoration.DUMP_FOLDER_PROPERTY;
import static sdmxdl.provider.ri.http.RateLimitingDecoration.RATE_LIMITING_PROPERTY;
import static sdmxdl.provider.ri.http.RetryDecoration.MAX_RETRIES_PROPERTY;
import static sdmxdl.provider.web.DriverProperties.*;

import java.io.IOException;
import java.util.*;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;
import sdmxdl.*;
import sdmxdl.provider.caching.MemCachingSupport;
import sdmxdl.provider.ri.networking.RiNetworking;
import sdmxdl.web.WebSource;
import sdmxdl.web.spi.WebContext;
import tests.sdmxdl.web.spi.DriverAssert;

public class IneDialectDriverTest {

    @Test
    public void testCompliance() {
        DriverAssert.assertCompliance(new IneDialectDriver());
    }

    @Test
    public void testProperties() {
        assertThat(new IneDialectDriver().getDriverPropertyNames())
                .containsExactlyInAnyOrderElementsOf(keysOf(
                        CONNECT_TIMEOUT_PROPERTY,
                        READ_TIMEOUT_PROPERTY,
                        USER_AGENT_PROPERTY,
                        AUTH_SCHEME_PROPERTY,
                        MAX_REDIRECTS_PROPERTY,
                        MAX_RETRIES_PROPERTY,
                        DUMP_FOLDER_PROPERTY,
                        COOKIE_PROPERTY,
                        CACHE_META_TTL_PROPERTY,
                        CACHE_DATA_TTL_PROPERTY,
                        HTTP_CACHING_PROPERTY,
                        RATE_LIMITING_PROPERTY));
    }

    @ParameterizedTest
    @CsvFileSource(resources = "IneDialectDriverTest.csv", useHeadersInDisplayName = true)
    @Tag("webQueries")
    public void testBuiltinSources(
            String source,
            String database,
            String flow,
            String key,
            int minFlowCount,
            int dimCount,
            int minSeriesCount,
            int minObsCount,
            @SuppressWarnings("unused") String details)
            throws IOException {

        IneDialectDriver driver = new IneDialectDriver();
        WebSource webSource = driver.getDefaultSources().stream()
                .filter(item -> item.getId().equals(source))
                .findFirst()
                .orElseThrow(() -> new RuntimeException("Cannot find source '" + source + "'"));

        DatabaseRef databaseRef = DatabaseRef.parse(database);
        FlowRef flowRef = FlowRef.parse(flow);
        Key queryKey = Key.parse(key);

        try (Connection connection = driver.connect(webSource, Languages.ANY, context)) {
            assertThat(connection.getDatabases()).hasSizeGreaterThanOrEqualTo(1);

            assertThat(connection.getFlows(databaseRef)).hasSizeGreaterThanOrEqualTo(minFlowCount);

            MetaSet meta = connection.getMeta(databaseRef, flowRef);
            assertThat(flowRef.containsRef(meta.getFlow())).isTrue();
            assertThat(meta.getStructure().getDimensions()).hasSize(dimCount);

            DataSet dataSet = connection.getData(
                    databaseRef, flowRef, Query.builder().key(queryKey).build());
            assertThat(dataSet.getData()).hasSizeGreaterThanOrEqualTo(minSeriesCount);
            assertThat(dataSet.getData().stream()
                            .mapToInt(s -> s.getObs().size())
                            .sum())
                    .isGreaterThanOrEqualTo(minObsCount);
        }
    }

    // Confidence check: rather than trusting a handful of hand-picked tables, randomly sample many
    // real tables across operations and assert the structural invariants that MUST hold if the
    // name-vs-position confusion) surfaces as a key-size mismatch, an unknown code, a wildcard/partial
    // key, a key collision, a broken round-trip, or a variable name spread over several slots.
    //
    // Cost control: the dominant cost is downloading whole tables, and there is no cheap way to know a
    // table's size before fetching it. Two time budgets keep the sweep bounded and cap "very large"
    // tables (whose fetch time is proportional to their size):
    //   - ine.perTableSeconds : a table that does not finish within this budget is cancelled and
    //                           reported as SKIP-oversized instead of stalling the run;
    //   - ine.budgetSeconds   : an overall wall-clock budget after which no new table is started.
    //
    // Seed, sample size and budgets are overridable, e.g.:
    //   mvn test -pl sdmx-dl-provider-dialects -Pyolo,webQueries \
    //     -Dtest=IneDialectDriverTest#testRandomTablesInvariants \
    //     -Dine.seed=1 -Dine.maxTables=60 -Dine.perTableSeconds=15 -Dine.budgetSeconds=180
    @Test
    @Tag("webQueries")
    public void testRandomTablesInvariants() throws IOException {
        long seed = Long.getLong("ine.seed", 20260730L);
        int maxTables = Integer.getInteger("ine.maxTables", 30);
        int tablesPerDb = Integer.getInteger("ine.tablesPerDb", 3);
        int roundTripPerTable = Integer.getInteger("ine.roundTrip", 10);
        int perTableSeconds = Integer.getInteger("ine.perTableSeconds", 20);
        int budgetSeconds = Integer.getInteger("ine.budgetSeconds", 180);

        Random rng = new Random(seed);
        IneDialectDriver driver = new IneDialectDriver();
        WebSource ine = driver.getDefaultSources().stream()
                .filter(item -> item.getId().equals("INE"))
                .findFirst()
                .orElseThrow(() -> new RuntimeException("Cannot find source 'INE'"));

        List<String> violations = Collections.synchronizedList(new ArrayList<>());
        List<String> report = Collections.synchronizedList(new ArrayList<>());
        int checked = 0;
        int withData = 0;
        int skippedOversized = 0;

        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(budgetSeconds);
        // A single worker thread runs one table at a time so we can enforce a per-table timeout: a
        // too-slow (i.e. too-large) table is cancelled and skipped rather than stalling the sweep.
        ExecutorService worker = Executors.newSingleThreadExecutor();
        try (Connection connection = driver.connect(ine, Languages.ANY, context)) {
            List<Database> databases = new ArrayList<>(connection.getDatabases());
            Collections.shuffle(databases, rng);
            for (Database database : databases) {
                if (checked >= maxTables || System.nanoTime() >= deadline) break;
                List<Flow> flows;
                try {
                    flows = new ArrayList<>(connection.getFlows(database.getRef()));
                } catch (IOException ex) {
                    continue;
                }
                Collections.shuffle(flows, rng);
                int perDb = 0;
                for (Flow flow : flows) {
                    if (checked >= maxTables || perDb >= tablesPerDb || System.nanoTime() >= deadline) break;
                    Future<Boolean> future = worker.submit((Callable<Boolean>) () -> checkTableInvariants(
                            connection, database, flow, roundTripPerTable, rng, violations, report));
                    try {
                        boolean hasData = future.get(perTableSeconds, TimeUnit.SECONDS);
                        if (hasData) withData++;
                        checked++;
                        perDb++;
                    } catch (TimeoutException ex) {
                        // Too slow to fetch/process within the budget => treat as an oversized table and
                        // move on. Interrupt the worker so it stops reading the (large) response body.
                        future.cancel(true);
                        skippedOversized++;
                        report.add("SKIP-oversized " + flow.getRef() + " (> " + perTableSeconds + "s)");
                    } catch (ExecutionException ex) {
                        Throwable cause = ex.getCause() != null ? ex.getCause() : ex;
                        if (cause instanceof IOException) {
                            // A single-table network/data hiccup must not abort the whole exploration.
                            report.add("SKIP " + flow.getRef() + " (" + cause.getMessage() + ")");
                        } else {
                            // Parsing/processing failure is a driver robustness problem: record it as a
                            // violation but keep exploring to reveal the full picture.
                            violations.add(
                                    flow.getRef() + ": " + cause.getClass().getSimpleName() + " " + cause.getMessage());
                            checked++;
                            perDb++;
                        }
                    } catch (InterruptedException ex) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                }
            }
        } finally {
            worker.shutdownNow();
            try {
                // Give a cancelled (oversized) worker a moment to stop before we read the shared lists.
                worker.awaitTermination(perTableSeconds, TimeUnit.SECONDS);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
        }

        System.out.println("== INE random invariant check == seed=" + seed
                + " tablesChecked=" + checked + " tablesWithData=" + withData
                + " skippedOversized=" + skippedOversized
                + " violations=" + violations.size());
        report.forEach(System.out::println);
        violations.forEach(v -> System.out.println("VIOLATION " + v));

        assertThat(checked)
                .describedAs("should have checked at least one table")
                .isGreaterThan(0);
        assertThat(violations).describedAs("structural invariant violations").isEmpty();
    }

    private boolean checkTableInvariants(
            Connection connection,
            Database database,
            Flow flow,
            int roundTripPerTable,
            Random rng,
            List<String> violations,
            List<String> report)
            throws IOException {

        Structure dsd = connection.getMeta(database.getRef(), flow.getRef()).getStructure();
        int dimCount = dsd.getDimensions().size();

        DataSet dataSet = connection.getData(database.getRef(), flow.getRef(), Query.ALL);
        List<Series> all = new ArrayList<>(dataSet.getData());
        report.add(String.format(
                Locale.ROOT,
                "db=%s flow=%s dims=%d series=%d",
                database.getRef(),
                flow.getRef().getId(),
                dimCount,
                all.size()));
        if (all.isEmpty()) {
            return false;
        }
        if (dimCount == 0) {
            violations.add(flow.getRef() + ": structure has 0 dimensions but " + all.size() + " series");
            return true;
        }

        Set<Key> seen = new HashSet<>();
        for (Series series : all) {
            Key key = series.getKey();
            if (key.size() != dimCount) {
                violations.add(flow.getRef() + ": key " + key + " has size " + key.size() + " but dsd has " + dimCount
                        + " dimensions");
            }
            if (!key.isSeries()) {
                violations.add(flow.getRef() + ": key " + key + " is not fully specified (contains a wildcard)");
            }
            String error = key.validateOn(dsd);
            if (error != null) {
                violations.add(flow.getRef() + ": " + error);
            }
            if (!seen.add(key)) {
                violations.add(flow.getRef() + ": duplicate key " + key + " (distinct series collapsed onto one key)");
            }
        }

        // Invariant 5: a fully specified key must select exactly the series it came from.
        Collections.shuffle(all, rng);
        for (Series series : all.stream().limit(roundTripPerTable).collect(Collectors.toList())) {
            List<Series> selected = new ArrayList<>(
                    dataSet.getData(Query.builder().key(series.getKey()).build())
                            .getData());
            if (selected.size() != 1 || !selected.get(0).getKey().equals(series.getKey())) {
                violations.add(flow.getRef() + ": key " + series.getKey() + " round-trip selected " + selected.size()
                        + " series (expected exactly itself)");
            }
        }
        return true;
    }

    private final WebContext context = WebContext.builder()
            .caching(MemCachingSupport.builder().id("local").build())
            .networking(new RiNetworking())
            .onEvent(source -> DriverAssert.eventOf(source, System.out::println))
            .build();
}
