package internal.sdmxdl.web;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.zip.GZIPInputStream;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import sdmxdl.DatabaseRef;
import sdmxdl.Flow;
import sdmxdl.FlowRef;
import sdmxdl.Languages;
import sdmxdl.StructureRef;
import sdmxdl.web.FlowEntry;
import sdmxdl.web.Search;
import sdmxdl.web.WebSource;
import sdmxdl.web.spi.SearchScoringProvider;

/**
 * Measures the ranking quality of the cross-source flow search against a frozen catalog of real public flows
 * ({@code flows.tsv.gz}) and a set of relevance judgments ({@code judgments.tsv}).
 * <p>
 * Run it with {@code mvn test -pl sdmx-dl-api -Pbenchmark}. The floors are set slightly below the measured
 * baseline: raise them when the ranking improves.
 * </p>
 */
@Tag("benchmark")
class FlowSearchBenchmarkTest {

    private static final int HIT_CUTOFF = 10;
    private static final int RANK_CUTOFF = 50;

    enum Config {
        BM25(new Bm25ScoringProvider()),
        TRIGRAM(new TrigramScoringProvider()),
        HYBRID(new Bm25ScoringProvider(), new TrigramScoringProvider());

        final List<SearchScoringProvider> providers;

        Config(SearchScoringProvider... providers) {
            this.providers = Collections.unmodifiableList(Arrays.asList(providers));
        }
    }

    private static final Map<Config, Metrics> FLOORS = new HashMap<>();

    static {
        FLOORS.put(Config.BM25, new Metrics(0.83, 0.66, 0.62));
        FLOORS.put(Config.TRIGRAM, new Metrics(0.73, 0.62, 0.53));
        FLOORS.put(Config.HYBRID, new Metrics(0.87, 0.70, 0.65));
    }

    private static List<FlowEntry> entries;
    private static List<Judgment> judgments;

    @BeforeAll
    static void beforeAll() throws IOException {
        entries = loadEntries();
        judgments = loadJudgments();
    }

    @Test
    void judgmentsShouldReferToExistingFlows() {
        Set<String> keys = entries.stream().map(FlowSearchBenchmarkTest::keyOf).collect(Collectors.toSet());
        assertThat(keys).hasSize(entries.size());
        for (Judgment judgment : judgments) {
            assertThat(keys).describedAs(judgment.query).containsAll(judgment.relevant);
        }
    }

    @ParameterizedTest
    @EnumSource(Config.class)
    void rankingShouldNotRegress(Config config) {
        long start = System.nanoTime();
        Search<FlowEntry> search = HybridSearch.ofFlowEntries(entries, Languages.ANY, config.providers);
        long indexMillis = (System.nanoTime() - start) / 1_000_000;

        StringBuilder report = new StringBuilder();
        Map<String, List<Metrics>> byCategory = new LinkedHashMap<>();
        start = System.nanoTime();
        for (Judgment judgment : judgments) {
            List<String> ranked = search.search(judgment.query, RANK_CUTOFF).stream()
                    .map(result -> keyOf(result.getItem()))
                    .collect(Collectors.toList());
            Metrics metrics = Metrics.of(ranked, judgment.relevant);
            byCategory
                    .computeIfAbsent(judgment.category, key -> new ArrayList<>())
                    .add(metrics);
            report.append(String.format(
                    Locale.ROOT,
                    "  %-12s %-42s rank=%-3s recall@%d=%.2f top=%s%n",
                    judgment.category,
                    judgment.query,
                    metrics.rank > 0 ? String.valueOf(metrics.rank) : "-",
                    HIT_CUTOFF,
                    metrics.recall,
                    ranked.isEmpty() ? "" : ranked.get(0)));
        }
        long queryMicros = (System.nanoTime() - start) / 1_000 / judgments.size();

        List<Metrics> all = new ArrayList<>();
        byCategory.forEach((category, list) -> {
            all.addAll(list);
            report.append(String.format(Locale.ROOT, "  %-12s %s%n", category, Metrics.average(list)));
        });
        Metrics overall = Metrics.average(all);
        System.out.printf(
                Locale.ROOT,
                "%s: %d flows, %d queries, index=%dms, query=%dus%n%s  %-12s %s%n",
                config,
                entries.size(),
                judgments.size(),
                indexMillis,
                queryMicros,
                report,
                "OVERALL",
                overall);

        Metrics floor = FLOORS.get(config);
        assertThat(overall.hit).describedAs("hit@%d", HIT_CUTOFF).isGreaterThanOrEqualTo(floor.hit);
        assertThat(overall.recall).describedAs("recall@%d", HIT_CUTOFF).isGreaterThanOrEqualTo(floor.recall);
        assertThat(overall.mrr).describedAs("MRR@%d", RANK_CUTOFF).isGreaterThanOrEqualTo(floor.mrr);
    }

    @lombok.AllArgsConstructor
    private static final class Metrics {

        final double hit;
        final double recall;
        final double mrr;
        final int rank;

        Metrics(double hit, double recall, double mrr) {
            this(hit, recall, mrr, 0);
        }

        static Metrics of(List<String> ranked, Set<String> relevant) {
            int rank = 0;
            int found = 0;
            for (int i = 0; i < ranked.size(); i++) {
                if (relevant.contains(ranked.get(i))) {
                    if (rank == 0) rank = i + 1;
                    if (i < HIT_CUTOFF) found++;
                }
            }
            return new Metrics(
                    rank > 0 && rank <= HIT_CUTOFF ? 1 : 0,
                    (double) found / Math.min(relevant.size(), HIT_CUTOFF),
                    rank > 0 ? 1.0 / rank : 0,
                    rank);
        }

        static Metrics average(List<Metrics> list) {
            return new Metrics(
                    list.stream().mapToDouble(o -> o.hit).average().orElse(0),
                    list.stream().mapToDouble(o -> o.recall).average().orElse(0),
                    list.stream().mapToDouble(o -> o.mrr).average().orElse(0));
        }

        @Override
        public String toString() {
            return String.format(
                    Locale.ROOT,
                    "hit@%d=%.3f recall@%d=%.3f MRR@%d=%.3f",
                    HIT_CUTOFF,
                    hit,
                    HIT_CUTOFF,
                    recall,
                    RANK_CUTOFF,
                    mrr);
        }
    }

    @lombok.AllArgsConstructor
    private static final class Judgment {
        final String category;
        final String query;
        final Set<String> relevant;
    }

    private static String keyOf(FlowEntry entry) {
        return entry.getSource().getId() + "/" + entry.getFlow().getRef();
    }

    private static List<FlowEntry> loadEntries() throws IOException {
        Map<String, WebSource> sources = new HashMap<>();
        Function<String[], WebSource> toSource = row -> WebSource.builder()
                .id(row[0])
                .name("en", row[1])
                .aliases(row[2].isEmpty() ? Collections.emptySet() : Arrays.asList(row[2].split(",", -1)))
                .driver("benchmark")
                .endpointOf("http://localhost")
                .build();
        List<FlowEntry> result = new ArrayList<>();
        for (String[] row : readRows("flows.tsv.gz", true)) {
            result.add(new FlowEntry(
                    sources.computeIfAbsent(row[0], key -> toSource.apply(row)),
                    row[3].isEmpty() ? DatabaseRef.NO_DATABASE : DatabaseRef.parse(row[3]),
                    Flow.builder()
                            .ref(FlowRef.parse(row[4]))
                            .structureRef(StructureRef.parse(""))
                            .name(row[5])
                            .description(row[6].isEmpty() ? null : row[6])
                            .build()));
        }
        return result;
    }

    private static List<Judgment> loadJudgments() throws IOException {
        List<Judgment> result = new ArrayList<>();
        for (String[] row : readRows("judgments.tsv", false)) {
            result.add(new Judgment(row[0], row[1], new HashSet<>(Arrays.asList(row[2].split(";", -1)))));
        }
        return result;
    }

    private static List<String[]> readRows(String name, boolean header) throws IOException {
        InputStream resource = FlowSearchBenchmarkTest.class.getResourceAsStream("benchmark/" + name);
        if (resource == null) {
            throw new UncheckedIOException(new IOException("Missing resource " + name));
        }
        try (InputStream stream = name.endsWith(".gz") ? new GZIPInputStream(resource) : resource;
                BufferedReader reader = new BufferedReader(new InputStreamReader(stream, UTF_8))) {
            List<String[]> result = reader.lines()
                    .filter(line -> !line.isEmpty() && !line.startsWith("#"))
                    .map(line -> line.split("\t", -1))
                    .collect(Collectors.toList());
            return header ? result.subList(1, result.size()) : result;
        }
    }
}
