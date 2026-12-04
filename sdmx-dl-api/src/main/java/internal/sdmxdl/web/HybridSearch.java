package internal.sdmxdl.web;

import internal.sdmxdl.web.spi.SearchScoringProviderLoader;
import java.util.*;
import java.util.function.Function;
import lombok.NonNull;
import sdmxdl.Attribute;
import sdmxdl.Component;
import sdmxdl.Database;
import sdmxdl.DatabaseRef;
import sdmxdl.Dimension;
import sdmxdl.Flow;
import sdmxdl.Languages;
import sdmxdl.web.FlowEntry;
import sdmxdl.web.Search;
import sdmxdl.web.WebSource;
import sdmxdl.web.spi.ScoringCategory;
import sdmxdl.web.spi.SearchDocument;
import sdmxdl.web.spi.SearchField;
import sdmxdl.web.spi.SearchFieldRole;
import sdmxdl.web.spi.SearchScorer;
import sdmxdl.web.spi.SearchScoringProvider;

/**
 * Generic hybrid search implementation combining multiple scoring strategies,
 * fused via Reciprocal Rank Fusion.
 * <p>
 * Scoring providers are discovered via {@link ServiceLoader}. When no providers
 * are registered, falls back to the built-in BM25 and trigram cosine scorers.
 */
public final class HybridSearch<T> implements Search<T> {

    private final List<T> items;
    private final List<SearchScorer> scorers;
    private final double[] scorerWeights;

    private HybridSearch(List<T> items, List<SearchScorer> scorers, double[] scorerWeights) {
        this.items = items;
        this.scorers = scorers;
        this.scorerWeights = scorerWeights;
    }

    public static @NonNull Search<Flow> ofFlows(@NonNull List<Flow> flows) {
        return ofFlows(flows, SearchScoringProviderLoader.load());
    }

    public static @NonNull Search<Flow> ofFlows(
            @NonNull Collection<Flow> flows, @NonNull List<SearchScoringProvider> providers) {
        return of(flows, HybridSearch::toFlowDocument, providers);
    }

    public static @NonNull Search<WebSource> ofSources(@NonNull List<WebSource> sources, @NonNull Languages languages) {
        return ofSources(sources, languages, SearchScoringProviderLoader.load());
    }

    public static @NonNull Search<WebSource> ofSources(
            @NonNull Collection<WebSource> sources,
            @NonNull Languages languages,
            @NonNull List<SearchScoringProvider> providers) {
        Function<WebSource, SearchDocument> extractor = source -> toSourceDocument(source, languages);
        return of(sources, extractor, providers);
    }

    public static @NonNull Search<Database> ofDatabases(@NonNull List<Database> databases) {
        return ofDatabases(databases, SearchScoringProviderLoader.load());
    }

    public static @NonNull Search<Database> ofDatabases(
            @NonNull Collection<Database> databases, @NonNull List<SearchScoringProvider> providers) {
        return of(databases, HybridSearch::toDatabaseDocument, providers);
    }

    public static @NonNull Search<FlowEntry> ofFlowEntries(
            @NonNull List<FlowEntry> entries, @NonNull Languages languages) {
        return ofFlowEntries(entries, languages, SearchScoringProviderLoader.load());
    }

    public static @NonNull Search<FlowEntry> ofFlowEntries(
            @NonNull Collection<FlowEntry> entries,
            @NonNull Languages languages,
            @NonNull List<SearchScoringProvider> providers) {
        Function<FlowEntry, SearchDocument> extractor = entry -> toFlowEntryDocument(entry, languages);
        return of(entries, extractor, providers);
    }

    public static @NonNull Search<Dimension> ofDimensions(@NonNull List<Dimension> dimensions) {
        return ofDimensions(dimensions, SearchScoringProviderLoader.load());
    }

    public static @NonNull Search<Dimension> ofDimensions(
            @NonNull Collection<Dimension> dimensions, @NonNull List<SearchScoringProvider> providers) {
        return of(dimensions, HybridSearch::toComponentDocument, providers);
    }

    public static @NonNull Search<Attribute> ofAttributes(@NonNull List<Attribute> attributes) {
        return ofAttributes(attributes, SearchScoringProviderLoader.load());
    }

    public static @NonNull Search<Attribute> ofAttributes(
            @NonNull Collection<Attribute> attributes, @NonNull List<SearchScoringProvider> providers) {
        return of(attributes, HybridSearch::toComponentDocument, providers);
    }

    public static @NonNull Search<Map.Entry<String, String>> ofCodes(@NonNull Map<String, String> codes) {
        return ofCodes(codes, SearchScoringProviderLoader.load());
    }

    public static @NonNull Search<Map.Entry<String, String>> ofCodes(
            @NonNull Map<String, String> codes, @NonNull List<SearchScoringProvider> providers) {
        return of(codes.entrySet(), HybridSearch::toCodeDocument, providers);
    }

    static <T> @NonNull Search<T> of(
            @NonNull Collection<T> items,
            @NonNull Function<T, SearchDocument> extractor,
            @NonNull List<SearchScoringProvider> providers) {
        List<T> immutableItems = Collections.unmodifiableList(new ArrayList<>(items));

        List<SearchDocument> documents = new ArrayList<>(immutableItems.size());
        for (T item : immutableItems) {
            documents.add(extractor.apply(item));
        }
        List<SearchDocument> immutableDocuments = Collections.unmodifiableList(documents);

        List<SearchScoringProvider> effectiveProviders = providers.isEmpty() ? defaultProviders() : providers;

        List<SearchScorer> scorers = new ArrayList<>(effectiveProviders.size());
        for (SearchScoringProvider provider : effectiveProviders) {
            scorers.add(provider.createScorer(immutableDocuments));
        }

        return new HybridSearch<>(immutableItems, scorers, computeScorerWeights(effectiveProviders));
    }

    /**
     * Gives the same total weight to each scoring category, split equally among its providers.
     */
    static double[] computeScorerWeights(List<SearchScoringProvider> providers) {
        Map<ScoringCategory, Integer> countByCategory = new EnumMap<>(ScoringCategory.class);
        for (SearchScoringProvider provider : providers) {
            countByCategory.merge(provider.getScoringCategory(), 1, Integer::sum);
        }
        double[] result = new double[providers.size()];
        for (int i = 0; i < result.length; i++) {
            result[i] = 1.0 / countByCategory.get(providers.get(i).getScoringCategory());
        }
        return result;
    }

    @Override
    public @NonNull List<Search.Result<T>> search(@NonNull String query, int maxResults) {
        if (query.isEmpty() || maxResults <= 0 || items.isEmpty()) {
            return Collections.emptyList();
        }

        double[][] scoreArrays = new double[scorers.size()][];
        for (int i = 0; i < scorers.size(); i++) {
            scoreArrays[i] = scorers.get(i).score(query);
        }
        double[] fusedScores = RankFusion.fuse(scorerWeights, RankFusion.CANDIDATES, scoreArrays);

        List<Integer> matches = new ArrayList<>();
        for (int i = 0; i < fusedScores.length; i++) {
            if (fusedScores[i] > 0) matches.add(i);
        }
        matches.sort((a, b) -> Double.compare(fusedScores[b], fusedScores[a]));

        double maxScore = RankFusion.maxScore(scorerWeights);
        int resultCount = Math.min(maxResults, matches.size());
        List<Search.Result<T>> results = new ArrayList<>(resultCount);
        for (int i = 0; i < resultCount; i++) {
            int idx = matches.get(i);
            results.add(new Search.Result<>(items.get(idx), Math.min(1, fusedScores[idx] / maxScore)));
        }

        return results;
    }

    // --- Document extraction ---

    private static SearchDocument toFlowDocument(Flow flow) {
        return SearchDocument.builder()
                .field(SearchField.of(
                        "flowId", SearchFieldRole.ID, 3.0, flow.getRef().getId()))
                .field(SearchField.of("flowName", SearchFieldRole.TITLE, 2.0, flow.getName()))
                .field(SearchField.of("flowDescription", SearchFieldRole.BODY, 1.0, orEmpty(flow.getDescription())))
                .build();
    }

    private static SearchDocument toSourceDocument(WebSource source, Languages languages) {
        return SearchDocument.builder()
                .field(SearchField.of("sourceId", SearchFieldRole.ID, 3.0, source.getId()))
                .field(SearchField.of("sourceName", SearchFieldRole.TITLE, 2.0, orEmpty(source.getName(languages))))
                .field(SearchField.of("sourceAliases", SearchFieldRole.ID, 1.0, String.join(" ", source.getAliases())))
                .build();
    }

    private static SearchDocument toDatabaseDocument(Database database) {
        return SearchDocument.builder()
                .field(SearchField.of(
                        "databaseId", SearchFieldRole.ID, 3.0, database.getRef().getId()))
                .field(SearchField.of("databaseName", SearchFieldRole.TITLE, 2.0, database.getName()))
                .build();
    }

    private static SearchDocument toFlowEntryDocument(FlowEntry entry, Languages languages) {
        Flow flow = entry.getFlow();
        WebSource source = entry.getSource();
        String databaseId = !DatabaseRef.NO_DATABASE.equals(entry.getDatabase())
                ? entry.getDatabase().getId()
                : "";
        String sourceName = source.getName(languages);
        // Source id and name share the same field so that both contribute to the same weight
        String sourceIdAndName = sourceName != null ? source.getId() + " " + sourceName : source.getId();
        return SearchDocument.builder()
                .field(SearchField.of(
                        "flowId", SearchFieldRole.ID, 4.0, flow.getRef().getId()))
                .field(SearchField.of("flowName", SearchFieldRole.TITLE, 3.0, flow.getName()))
                .field(SearchField.of("source", SearchFieldRole.CONTEXT, 3.0, sourceIdAndName))
                .field(SearchField.of("flowDescription", SearchFieldRole.BODY, 1.5, orEmpty(flow.getDescription())))
                .field(SearchField.of("databaseId", SearchFieldRole.CONTEXT, 1.0, databaseId))
                .field(SearchField.of(
                        "sourceAliases", SearchFieldRole.CONTEXT, 0.5, String.join(" ", source.getAliases())))
                .build();
    }

    private static SearchDocument toComponentDocument(Component component) {
        return SearchDocument.builder()
                .field(SearchField.of("componentId", SearchFieldRole.ID, 3.0, component.getId()))
                .field(SearchField.of("componentName", SearchFieldRole.TITLE, 2.0, orEmpty(component.getName())))
                // Code labels are indexed with a low weight so that a component can also
                // be found through one of the values it enumerates
                .field(SearchField.of(
                        "codeLabels",
                        SearchFieldRole.BODY,
                        0.5,
                        String.join(" ", component.getCodes().values())))
                .build();
    }

    private static SearchDocument toCodeDocument(Map.Entry<String, String> code) {
        return SearchDocument.builder()
                .field(SearchField.of("codeId", SearchFieldRole.ID, 3.0, code.getKey()))
                .field(SearchField.of("codeLabel", SearchFieldRole.TITLE, 2.0, orEmpty(code.getValue())))
                .build();
    }

    private static String orEmpty(String text) {
        return text != null ? text : "";
    }

    // --- Default providers ---

    private static List<SearchScoringProvider> defaultProviders() {
        return Arrays.asList(new Bm25ScoringProvider(), new TrigramScoringProvider());
    }
}
