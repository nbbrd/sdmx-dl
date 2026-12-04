package internal.sdmxdl.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import lombok.NonNull;
import org.junit.jupiter.api.Test;
import sdmxdl.*;
import sdmxdl.web.Search;
import sdmxdl.web.WebSource;
import sdmxdl.web.spi.ScoringCategory;
import sdmxdl.web.spi.SearchDocument;
import sdmxdl.web.spi.SearchField;
import sdmxdl.web.spi.SearchFieldRole;
import sdmxdl.web.spi.SearchScorer;
import sdmxdl.web.spi.SearchScoringProvider;

class HybridSearchTest {

    // --- Flow search tests ---

    private static final Flow EXR = flow(
            "ECB",
            "EXR",
            "Euro foreign exchange reference rates",
            "Exchange rates of the euro against other currencies");
    private static final Flow ICP =
            flow("ECB", "ICP", "Indices of consumer prices", "Harmonised indices of consumer prices");
    private static final Flow GDP = flow("ESTAT", "NASEC", "National accounts", "GDP and main aggregates");
    private static final Flow BSI =
            flow("ECB", "BSI", "Balance sheet items", "Monetary financial institutions balance sheet");
    private static final Flow BOP = flow("ECB", "BOP", "Balance of payments", null);

    private static final List<Flow> ALL_FLOWS = Arrays.asList(EXR, ICP, GDP, BSI, BOP);

    @Test
    void flowSearchShouldReturnEmptyForEmptyList() {
        Search<Flow> search = Search.ofFlows(Collections.emptyList());
        assertThat(search.search("anything", 10)).isEmpty();
    }

    @Test
    void flowSearchShouldReturnEmptyForEmptyQuery() {
        Search<Flow> search = Search.ofFlows(ALL_FLOWS);
        assertThat(search.search("", 10)).isEmpty();
    }

    @Test
    void flowSearchShouldReturnEmptyForNegativeMaxResults() {
        Search<Flow> search = Search.ofFlows(ALL_FLOWS);
        assertThat(search.search("EXR", -1)).isEmpty();
    }

    @Test
    void flowSearchShouldRankExactIdMatchFirst() {
        Search<Flow> search = Search.ofFlows(ALL_FLOWS);
        List<Search.Result<Flow>> results = search.search("BSI", 5);
        assertThat(results).isNotEmpty();
        assertThat(results.get(0).getItem()).isEqualTo(BSI);
    }

    @Test
    void flowSearchShouldFindByPartialNameMatch() {
        Search<Flow> search = Search.ofFlows(ALL_FLOWS);
        List<Search.Result<Flow>> results = search.search("national", 5);
        assertThat(results).isNotEmpty();
        assertThat(results.get(0).getItem()).isEqualTo(GDP);
    }

    @Test
    void flowSearchShouldFindByDescriptionKeywords() {
        Search<Flow> search = Search.ofFlows(ALL_FLOWS);
        List<Search.Result<Flow>> results = search.search("monetary financial", 5);
        assertThat(results).isNotEmpty();
        assertThat(results.get(0).getItem()).isEqualTo(BSI);
    }

    @Test
    void flowSearchShouldHandleNullDescription() {
        Search<Flow> search = Search.ofFlows(ALL_FLOWS);
        List<Search.Result<Flow>> results = search.search("BOP", 5);
        assertThat(results).isNotEmpty();
        assertThat(results.get(0).getItem()).isEqualTo(BOP);
    }

    @Test
    void flowSearchShouldLimitResultsToMaxResults() {
        Search<Flow> search = Search.ofFlows(ALL_FLOWS);
        List<Search.Result<Flow>> results = search.search("balance", 1);
        assertThat(results).hasSize(1);
    }

    @Test
    void flowSearchShouldReturnResultsInDescendingScoreOrder() {
        Search<Flow> search = Search.ofFlows(ALL_FLOWS);
        List<Search.Result<Flow>> results = search.search("exchange", 10);
        for (int i = 1; i < results.size(); i++) {
            assertThat(results.get(i - 1).getScore())
                    .isGreaterThanOrEqualTo(results.get(i).getScore());
        }
    }

    @Test
    void flowSearchShouldReturnNormalizedScores() {
        Search<Flow> search = Search.ofFlows(ALL_FLOWS);
        assertThat(search.search("BSI", 5))
                .isNotEmpty()
                .allSatisfy(r -> assertThat(r.getScore()).isGreaterThan(0).isLessThanOrEqualTo(1))
                .first()
                .describedAs("ranked first by every scorer")
                .returns(1.0, Search.Result::getScore);
    }

    @Test
    void flowSearchShouldExcludeZeroScoreResults() {
        Search<Flow> search = Search.ofFlows(ALL_FLOWS);
        List<Search.Result<Flow>> results = search.search("zzzzz_nonexistent", 10);
        assertThat(results).allSatisfy(r -> assertThat(r.getScore()).isGreaterThan(0));
    }

    @Test
    void flowSearchShouldTolerateTypos() {
        Search<Flow> search = Search.ofFlows(ALL_FLOWS);
        List<Search.Result<Flow>> results = search.search("exchagne", 5);
        assertThat(results).isNotEmpty();
        assertThat(results.stream().map(Search.Result::getItem)).contains(EXR);
    }

    @Test
    void flowSearchShouldBeCaseInsensitive() {
        Search<Flow> search = Search.ofFlows(ALL_FLOWS);
        List<Search.Result<Flow>> lower = search.search("exr", 5);
        List<Search.Result<Flow>> upper = search.search("EXR", 5);
        assertThat(lower).isNotEmpty();
        assertThat(upper).isNotEmpty();
        assertThat(lower.get(0).getItem()).isEqualTo(upper.get(0).getItem());
    }

    @Test
    void flowSearchShouldHandleSingleItem() {
        Search<Flow> search = Search.ofFlows(Collections.singletonList(EXR));
        List<Search.Result<Flow>> results = search.search("EXR", 5);
        assertThat(results).hasSize(1);
        assertThat(results.get(0).getItem()).isEqualTo(EXR);
    }

    @Test
    void ofFlowsShouldRejectNull() {
        assertThatNullPointerException().isThrownBy(() -> Search.ofFlows(null));
    }

    @Test
    void flowSearchShouldRejectNullQuery() {
        Search<Flow> search = Search.ofFlows(ALL_FLOWS);
        assertThatNullPointerException().isThrownBy(() -> search.search(null, 5));
    }

    @Test
    void flowSearchShouldUseCustomProviders() {
        SearchScoringProvider customProvider = new SearchScoringProvider() {
            @Override
            public @NonNull String getScoringId() {
                return "CUSTOM";
            }

            @Override
            public int getScoringRank() {
                return EXTERNAL_SCORING_RANK;
            }

            @Override
            public @NonNull ScoringCategory getScoringCategory() {
                return ScoringCategory.LEXICAL;
            }

            @Override
            public @NonNull SearchScorer createScorer(@NonNull List<SearchDocument> documents) {
                return query -> {
                    double[] scores = new double[documents.size()];
                    for (int i = 0; i < documents.size(); i++) {
                        if (documents.get(i).getText(SearchFieldRole.ID).equalsIgnoreCase(query)) {
                            scores[i] = 10.0;
                        }
                    }
                    return scores;
                };
            }
        };

        Function<Flow, SearchDocument> extractor = HybridSearchTest::toFlowDocument;
        Search<Flow> search = HybridSearch.of(ALL_FLOWS, extractor, Collections.singletonList(customProvider));
        List<Search.Result<Flow>> results = search.search("ICP", 5);
        assertThat(results).isNotEmpty();
        assertThat(results.get(0).getItem()).isEqualTo(ICP);
    }

    @Test
    void flowSearchShouldFallBackToDefaultsWhenNoProviders() {
        Function<Flow, SearchDocument> extractor = HybridSearchTest::toFlowDocument;
        Search<Flow> search = HybridSearch.of(ALL_FLOWS, extractor, Collections.emptyList());
        List<Search.Result<Flow>> results = search.search("EXR", 5);
        assertThat(results).isNotEmpty();
        assertThat(results.get(0).getItem()).isEqualTo(EXR);
    }

    @Test
    void flowSearchShouldKeepOnlyTopCandidatesOfEachScorer() {
        List<Flow> flows = new java.util.ArrayList<>();
        for (int i = 0; i < RankFusion.CANDIDATES * 2; i++) {
            flows.add(flow("ECB", "F" + i, "Flow " + i, null));
        }
        // a scorer that gives a small positive score to every document, like embedding similarity
        SearchScoringProvider everywhere = scoringOf(
                ScoringCategory.SEMANTIC,
                doc -> 1.0 / (1 + doc.getText(SearchFieldRole.ID).length()));
        Search<Flow> search =
                HybridSearch.of(flows, HybridSearchTest::toFlowDocument, Collections.singletonList(everywhere));
        assertThat(search.search("anything", Integer.MAX_VALUE)).hasSize(RankFusion.CANDIDATES);
    }

    @Test
    void flowSearchShouldBalanceScoringCategories() {
        // two lexical scorers prefer EXR, one semantic scorer prefers ICP
        SearchScoringProvider lexical =
                scoringOf(ScoringCategory.LEXICAL, doc -> doc.getText().contains("EXR") ? 2 : 1);
        SearchScoringProvider semantic =
                scoringOf(ScoringCategory.SEMANTIC, doc -> doc.getText().contains("ICP") ? 2 : 1);
        Search<Flow> search = HybridSearch.of(
                Arrays.asList(EXR, ICP), HybridSearchTest::toFlowDocument, Arrays.asList(lexical, lexical, semantic));
        List<Search.Result<Flow>> results = search.search("anything", 2);
        assertThat(results).hasSize(2);
        assertThat(results.get(0).getScore())
                .describedAs("same weight for each category whatever the number of scorers")
                .isCloseTo(results.get(1).getScore(), org.assertj.core.data.Offset.offset(1e-12))
                .isLessThan(1);
    }

    @Test
    void computeScorerWeightsShouldSplitCategoryWeightAmongItsScorers() {
        SearchScoringProvider lexical = scoringOf(ScoringCategory.LEXICAL, doc -> 1);
        SearchScoringProvider semantic = scoringOf(ScoringCategory.SEMANTIC, doc -> 1);
        assertThat(HybridSearch.computeScorerWeights(Arrays.asList(lexical, semantic, lexical)))
                .containsExactly(0.5, 1.0, 0.5);
        assertThat(HybridSearch.computeScorerWeights(Collections.emptyList())).isEmpty();
    }

    // --- WebSource search tests ---

    private static final WebSource ECB_SOURCE = WebSource.builder()
            .id("ECB")
            .name("en", "European Central Bank")
            .driver("ri:sdmx21")
            .endpointOf("https://sdw-wsrest.ecb.europa.eu/service")
            .alias("ECB_ALIAS")
            .build();

    private static final WebSource ESTAT_SOURCE = WebSource.builder()
            .id("ESTAT")
            .name("en", "Eurostat")
            .driver("ri:sdmx21")
            .endpointOf("https://ec.europa.eu/eurostat/api/dissemination/sdmx/2.1")
            .build();

    private static final WebSource NBB_SOURCE = WebSource.builder()
            .id("NBB")
            .name("en", "National Bank of Belgium")
            .name("fr", "Banque Nationale de Belgique")
            .driver("ri:sdmx21")
            .endpointOf("https://stat.nbb.be/restsdmx/sdmx.ashx")
            .build();

    private static final List<WebSource> ALL_SOURCES = Arrays.asList(ECB_SOURCE, ESTAT_SOURCE, NBB_SOURCE);

    @Test
    void sourceSearchShouldFindById() {
        Search<WebSource> search = Search.ofSources(ALL_SOURCES, Languages.ANY);
        List<Search.Result<WebSource>> results = search.search("ECB", 5);
        assertThat(results).isNotEmpty();
        assertThat(results.get(0).getItem()).isEqualTo(ECB_SOURCE);
    }

    @Test
    void sourceSearchShouldFindByName() {
        Search<WebSource> search = Search.ofSources(ALL_SOURCES, Languages.ANY);
        List<Search.Result<WebSource>> results = search.search("eurostat", 5);
        assertThat(results).isNotEmpty();
        assertThat(results.get(0).getItem()).isEqualTo(ESTAT_SOURCE);
    }

    @Test
    void sourceSearchShouldFindByAlias() {
        Search<WebSource> search = Search.ofSources(ALL_SOURCES, Languages.ANY);
        List<Search.Result<WebSource>> results = search.search("ECB_ALIAS", 5);
        assertThat(results).isNotEmpty();
        assertThat(results.get(0).getItem()).isEqualTo(ECB_SOURCE);
    }

    @Test
    void sourceSearchShouldReturnEmptyForEmptyQuery() {
        Search<WebSource> search = Search.ofSources(ALL_SOURCES, Languages.ANY);
        assertThat(search.search("", 10)).isEmpty();
    }

    @Test
    void sourceSearchShouldReturnEmptyForNoMatch() {
        Search<WebSource> search = Search.ofSources(ALL_SOURCES, Languages.ANY);
        List<Search.Result<WebSource>> results = search.search("zzzzz_nonexistent", 10);
        assertThat(results).allSatisfy(r -> assertThat(r.getScore()).isGreaterThan(0));
    }

    // --- Database search tests ---

    private static final Database DB1 = new Database(DatabaseRef.parse("DB_NATIONAL"), "National accounts database");
    private static final Database DB2 = new Database(DatabaseRef.parse("DB_PRICES"), "Consumer price indices");
    private static final Database DB3 = new Database(DatabaseRef.parse("DB_TRADE"), "International trade statistics");

    private static final List<Database> ALL_DATABASES = Arrays.asList(DB1, DB2, DB3);

    @Test
    void databaseSearchShouldFindById() {
        Search<Database> search = Search.ofDatabases(ALL_DATABASES);
        List<Search.Result<Database>> results = search.search("DB_NATIONAL", 5);
        assertThat(results).isNotEmpty();
        assertThat(results.get(0).getItem()).isEqualTo(DB1);
    }

    @Test
    void databaseSearchShouldFindByName() {
        Search<Database> search = Search.ofDatabases(ALL_DATABASES);
        List<Search.Result<Database>> results = search.search("consumer price", 5);
        assertThat(results).isNotEmpty();
        assertThat(results.get(0).getItem()).isEqualTo(DB2);
    }

    @Test
    void databaseSearchShouldReturnEmptyForEmptyQuery() {
        Search<Database> search = Search.ofDatabases(ALL_DATABASES);
        assertThat(search.search("", 10)).isEmpty();
    }

    @Test
    void databaseSearchShouldReturnEmptyForEmptyList() {
        Search<Database> search = Search.ofDatabases(Collections.emptyList());
        assertThat(search.search("anything", 10)).isEmpty();
    }

    // --- Component & code search tests ---

    private static final Dimension FREQ = Dimension.builder()
            .id("FREQ")
            .name("Frequency")
            .codelist(Codelist.builder()
                    .ref(CodelistRef.parse("CL_FREQ"))
                    .code("A", "Annual")
                    .code("M", "Monthly")
                    .build())
            .build();

    private static final Dimension CURRENCY = Dimension.builder()
            .id("CURRENCY")
            .name("Currency")
            .codelist(Codelist.builder()
                    .ref(CodelistRef.parse("CL_CURRENCY"))
                    .code("CHF", "Swiss franc")
                    .code("USD", "US dollar")
                    .build())
            .build();

    private static final Dimension REF_AREA =
            Dimension.builder().id("REF_AREA").name("Reference area").build();

    private static final List<Dimension> ALL_DIMENSIONS = Arrays.asList(FREQ, CURRENCY, REF_AREA);

    private static final Attribute OBS_STATUS =
            Attribute.builder().id("OBS_STATUS").name("Observation status").build();
    private static final Attribute TITLE =
            Attribute.builder().id("TITLE").name("Series title").build();
    private static final Attribute UNIT_MULT =
            Attribute.builder().id("UNIT_MULT").name("Unit multiplier").build();

    private static final List<Attribute> ALL_ATTRIBUTES = Arrays.asList(OBS_STATUS, TITLE, UNIT_MULT);

    private static final Map<String, String> ALL_CODES = codes();

    private static Map<String, String> codes() {
        Map<String, String> result = new LinkedHashMap<>();
        result.put("CHF", "Swiss franc");
        result.put("USD", "US dollar");
        result.put("EUR", "Euro");
        return result;
    }

    @Test
    void dimensionSearchShouldFindById() {
        Search<Dimension> search = Search.ofDimensions(ALL_DIMENSIONS);
        List<Search.Result<Dimension>> results = search.search("FREQ", 5);
        assertThat(results).isNotEmpty();
        assertThat(results.get(0).getItem()).isEqualTo(FREQ);
    }

    @Test
    void dimensionSearchShouldFindByName() {
        Search<Dimension> search = Search.ofDimensions(ALL_DIMENSIONS);
        List<Search.Result<Dimension>> results = search.search("reference area", 5);
        assertThat(results).isNotEmpty();
        assertThat(results.get(0).getItem()).isEqualTo(REF_AREA);
    }

    @Test
    void dimensionSearchShouldFindByCodeLabel() {
        Search<Dimension> search = Search.ofDimensions(ALL_DIMENSIONS);
        List<Search.Result<Dimension>> results = search.search("Swiss franc", 5);
        assertThat(results).isNotEmpty();
        assertThat(results.get(0).getItem()).isEqualTo(CURRENCY);
    }

    @Test
    void dimensionSearchShouldReturnEmptyForEmptyQuery() {
        assertThat(Search.ofDimensions(ALL_DIMENSIONS).search("", 10)).isEmpty();
    }

    @Test
    void dimensionSearchShouldReturnEmptyForEmptyList() {
        assertThat(Search.ofDimensions(Collections.emptyList()).search("anything", 10))
                .isEmpty();
    }

    @Test
    void ofDimensionsShouldRejectNull() {
        assertThatNullPointerException().isThrownBy(() -> Search.ofDimensions(null));
    }

    @Test
    void attributeSearchShouldFindById() {
        Search<Attribute> search = Search.ofAttributes(ALL_ATTRIBUTES);
        List<Search.Result<Attribute>> results = search.search("OBS_STATUS", 5);
        assertThat(results).isNotEmpty();
        assertThat(results.get(0).getItem()).isEqualTo(OBS_STATUS);
    }

    @Test
    void attributeSearchShouldFindByName() {
        Search<Attribute> search = Search.ofAttributes(ALL_ATTRIBUTES);
        List<Search.Result<Attribute>> results = search.search("multiplier", 5);
        assertThat(results).isNotEmpty();
        assertThat(results.get(0).getItem()).isEqualTo(UNIT_MULT);
    }

    @Test
    void attributeSearchShouldReturnEmptyForEmptyList() {
        assertThat(Search.ofAttributes(Collections.emptyList()).search("anything", 10))
                .isEmpty();
    }

    @Test
    void ofAttributesShouldRejectNull() {
        assertThatNullPointerException().isThrownBy(() -> Search.ofAttributes(null));
    }

    @Test
    void codeSearchShouldFindById() {
        Search<Map.Entry<String, String>> search = Search.ofCodes(ALL_CODES);
        List<Search.Result<Map.Entry<String, String>>> results = search.search("USD", 5);
        assertThat(results).isNotEmpty();
        assertThat(results.get(0).getItem().getKey()).isEqualTo("USD");
    }

    @Test
    void codeSearchShouldFindByLabel() {
        Search<Map.Entry<String, String>> search = Search.ofCodes(ALL_CODES);
        List<Search.Result<Map.Entry<String, String>>> results = search.search("swiss franc", 5);
        assertThat(results).isNotEmpty();
        assertThat(results.get(0).getItem().getKey()).isEqualTo("CHF");
    }

    @Test
    void codeSearchShouldReturnEmptyForEmptyMap() {
        assertThat(Search.ofCodes(Collections.emptyMap()).search("anything", 10))
                .isEmpty();
    }

    @Test
    void ofCodesShouldRejectNull() {
        assertThatNullPointerException().isThrownBy(() -> Search.ofCodes(null));
    }

    // --- Helpers ---

    private static SearchDocument toFlowDocument(Flow flow) {
        return SearchDocument.builder()
                .field(SearchField.of(
                        "id", SearchFieldRole.ID, 3.0, flow.getRef().getId()))
                .field(SearchField.of("name", SearchFieldRole.TITLE, 2.0, flow.getName()))
                .field(SearchField.of(
                        "description",
                        SearchFieldRole.BODY,
                        1.0,
                        flow.getDescription() != null ? flow.getDescription() : ""))
                .build();
    }

    private static SearchScoringProvider scoringOf(
            ScoringCategory category, java.util.function.ToDoubleFunction<SearchDocument> scorer) {
        return new SearchScoringProvider() {
            @Override
            public @NonNull String getScoringId() {
                return "FIXED";
            }

            @Override
            public int getScoringRank() {
                return EXTERNAL_SCORING_RANK;
            }

            @Override
            public @NonNull ScoringCategory getScoringCategory() {
                return category;
            }

            @Override
            public @NonNull SearchScorer createScorer(@NonNull List<SearchDocument> documents) {
                return query -> documents.stream().mapToDouble(scorer).toArray();
            }
        };
    }

    private static Flow flow(String agency, String id, String name, String description) {
        return Flow.builder()
                .ref(FlowRef.of(agency, id, null))
                .structureRef(StructureRef.parse(""))
                .name(name)
                .description(description)
                .build();
    }
}
