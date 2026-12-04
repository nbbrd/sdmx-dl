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

    private HybridSearch(List<T> items, List<SearchScorer> scorers) {
        this.items = items;
        this.scorers = scorers;
    }

    public static @NonNull Search<Flow> ofFlows(@NonNull List<Flow> flows) {
        return ofFlows(flows, SearchScoringProviderLoader.load());
    }

    public static @NonNull Search<Flow> ofFlows(
            @NonNull Collection<Flow> flows, @NonNull List<SearchScoringProvider> providers) {
        return of(flows, HybridSearch::extractFlowFields, FLOW_FIELD_WEIGHTS, providers);
    }

    public static @NonNull Search<WebSource> ofSources(@NonNull List<WebSource> sources, @NonNull Languages languages) {
        return ofSources(sources, languages, SearchScoringProviderLoader.load());
    }

    public static @NonNull Search<WebSource> ofSources(
            @NonNull Collection<WebSource> sources,
            @NonNull Languages languages,
            @NonNull List<SearchScoringProvider> providers) {
        Function<WebSource, String[]> extractor = source -> extractSourceFields(source, languages);
        return of(sources, extractor, SOURCE_FIELD_WEIGHTS, providers);
    }

    public static @NonNull Search<Database> ofDatabases(@NonNull List<Database> databases) {
        return ofDatabases(databases, SearchScoringProviderLoader.load());
    }

    public static @NonNull Search<Database> ofDatabases(
            @NonNull Collection<Database> databases, @NonNull List<SearchScoringProvider> providers) {
        return of(databases, HybridSearch::extractDatabaseFields, DATABASE_FIELD_WEIGHTS, providers);
    }

    public static @NonNull Search<FlowEntry> ofFlowEntries(
            @NonNull List<FlowEntry> entries, @NonNull Languages languages) {
        return ofFlowEntries(entries, languages, SearchScoringProviderLoader.load());
    }

    public static @NonNull Search<FlowEntry> ofFlowEntries(
            @NonNull Collection<FlowEntry> entries,
            @NonNull Languages languages,
            @NonNull List<SearchScoringProvider> providers) {
        Function<FlowEntry, String[]> extractor = entry -> extractFlowEntryFields(entry, languages);
        return of(entries, extractor, FLOW_ENTRY_FIELD_WEIGHTS, providers);
    }

    public static @NonNull Search<Dimension> ofDimensions(@NonNull List<Dimension> dimensions) {
        return ofDimensions(dimensions, SearchScoringProviderLoader.load());
    }

    public static @NonNull Search<Dimension> ofDimensions(
            @NonNull Collection<Dimension> dimensions, @NonNull List<SearchScoringProvider> providers) {
        return of(dimensions, HybridSearch::extractComponentFields, COMPONENT_FIELD_WEIGHTS, providers);
    }

    public static @NonNull Search<Attribute> ofAttributes(@NonNull List<Attribute> attributes) {
        return ofAttributes(attributes, SearchScoringProviderLoader.load());
    }

    public static @NonNull Search<Attribute> ofAttributes(
            @NonNull Collection<Attribute> attributes, @NonNull List<SearchScoringProvider> providers) {
        return of(attributes, HybridSearch::extractComponentFields, COMPONENT_FIELD_WEIGHTS, providers);
    }

    public static @NonNull Search<Map.Entry<String, String>> ofCodes(@NonNull Map<String, String> codes) {
        return ofCodes(codes, SearchScoringProviderLoader.load());
    }

    public static @NonNull Search<Map.Entry<String, String>> ofCodes(
            @NonNull Map<String, String> codes, @NonNull List<SearchScoringProvider> providers) {
        return of(codes.entrySet(), HybridSearch::extractCodeFields, CODE_FIELD_WEIGHTS, providers);
    }

    static <T> @NonNull Search<T> of(
            @NonNull Collection<T> items,
            @NonNull Function<T, String[]> extractor,
            double[] fieldWeights,
            @NonNull List<SearchScoringProvider> providers) {
        List<T> immutableItems = Collections.unmodifiableList(new ArrayList<>(items));

        List<String[]> documents = new ArrayList<>(immutableItems.size());
        for (T item : immutableItems) {
            documents.add(extractor.apply(item));
        }

        List<SearchScoringProvider> effectiveProviders = providers.isEmpty() ? defaultProviders() : providers;

        List<SearchScorer> scorers = new ArrayList<>(effectiveProviders.size());
        for (SearchScoringProvider provider : effectiveProviders) {
            scorers.add(provider.createScorer(documents, fieldWeights));
        }

        return new HybridSearch<>(immutableItems, scorers);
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
        double[] fusedScores = RankFusion.fuse(scoreArrays);

        Integer[] indices = new Integer[items.size()];
        for (int i = 0; i < indices.length; i++) indices[i] = i;

        Arrays.sort(indices, (a, b) -> Double.compare(fusedScores[b], fusedScores[a]));

        double maxScore = RankFusion.maxScore(scorers.size());
        int resultCount = Math.min(maxResults, items.size());
        List<Search.Result<T>> results = new ArrayList<>(resultCount);
        for (int i = 0; i < resultCount; i++) {
            int idx = indices[i];
            double score = fusedScores[idx];
            if (score <= 0) break;
            results.add(new Search.Result<>(items.get(idx), Math.min(1, score / maxScore)));
        }

        return results;
    }

    // --- Field extraction ---

    private static final double[] FLOW_FIELD_WEIGHTS = {3.0, 2.0, 1.0};
    private static final double[] SOURCE_FIELD_WEIGHTS = {3.0, 2.0, 1.0};
    private static final double[] DATABASE_FIELD_WEIGHTS = {3.0, 2.0};
    // fields: flowId, flowName, sourceId, flowDescription, databaseId, sourceAliases
    private static final double[] FLOW_ENTRY_FIELD_WEIGHTS = {4.0, 3.0, 3.0, 1.5, 1.0, 0.5};
    // fields: componentId, componentName, codeLabels
    private static final double[] COMPONENT_FIELD_WEIGHTS = {3.0, 2.0, 0.5};
    // fields: codeId, codeLabel
    private static final double[] CODE_FIELD_WEIGHTS = {3.0, 2.0};

    private static String[] extractFlowFields(Flow flow) {
        String id = flow.getRef().getId();
        String name = flow.getName();
        String description = flow.getDescription() != null ? flow.getDescription() : "";
        return new String[] {id, name, description};
    }

    private static String[] extractSourceFields(WebSource source, Languages languages) {
        String id = source.getId();
        String name = source.getName(languages);
        String aliases = String.join(" ", source.getAliases());
        return new String[] {id, name != null ? name : "", aliases};
    }

    private static String[] extractDatabaseFields(Database database) {
        String id = database.getRef().getId();
        String name = database.getName();
        return new String[] {id, name};
    }

    private static String[] extractFlowEntryFields(FlowEntry entry, Languages languages) {
        Flow flow = entry.getFlow();
        WebSource source = entry.getSource();
        String flowId = flow.getRef().getId();
        String flowName = flow.getName();
        String sourceId = source.getId();
        String flowDescription = flow.getDescription() != null ? flow.getDescription() : "";
        String databaseId = !DatabaseRef.NO_DATABASE.equals(entry.getDatabase())
                ? entry.getDatabase().getId()
                : "";
        String sourceAliases = String.join(" ", source.getAliases());
        String sourceName = source.getName(languages);
        // Append source name to sourceId field so both contribute to the same slot weight
        String sourceIdAndName = sourceName != null ? sourceId + " " + sourceName : sourceId;
        return new String[] {flowId, flowName, sourceIdAndName, flowDescription, databaseId, sourceAliases};
    }

    private static String[] extractComponentFields(Component component) {
        String id = component.getId();
        String name = component.getName();
        // Code labels are indexed with a low weight so that a component can also
        // be found through one of the values it enumerates
        String codeLabels = String.join(" ", component.getCodes().values());
        return new String[] {id, name != null ? name : "", codeLabels};
    }

    private static String[] extractCodeFields(Map.Entry<String, String> code) {
        String id = code.getKey();
        String label = code.getValue();
        return new String[] {id, label != null ? label : ""};
    }

    // --- Default providers ---

    private static List<SearchScoringProvider> defaultProviders() {
        return Arrays.asList(new Bm25ScoringProvider(), new TrigramScoringProvider());
    }
}
