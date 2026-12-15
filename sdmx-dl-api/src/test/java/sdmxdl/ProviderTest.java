package sdmxdl;

import static java.util.Collections.singleton;
import static java.util.stream.Collectors.toList;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.entry;
import static org.assertj.core.api.Assertions.tuple;
import static org.assertj.core.api.InstanceOfAssertFactories.MAP;
import static tests.sdmxdl.api.RepoSamples.*;

import _test.sdmxdl.CustomException;
import _test.sdmxdl.TestConnection;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import sdmxdl.ext.FileFormat;
import sdmxdl.ext.FileFormatInfo;
import sdmxdl.ext.Persistence;
import sdmxdl.web.HttpStatusException;
import sdmxdl.web.WebSource;
import sdmxdl.web.spi.ScoringCategory;
import sdmxdl.web.spi.SearchDocument;
import sdmxdl.web.spi.SearchScorer;
import sdmxdl.web.spi.SearchScoringProvider;

public class ProviderTest {

    @Test
    public void testCheckAccess() {
        assertThat(validProvider().checkAccess())
                .returns(true, AccessReport::isReachable)
                .returns(true, AccessReport::isAccessible)
                .returns(URI.create("http://localhost"), AccessReport::getUri)
                .returns(null, AccessReport::getStatusCode)
                .returns(null, AccessReport::getErrorMessage);
    }

    @Test
    public void testCheckAccessWhenAbsent() {
        Provider<WebSource> provider = providerOf(new ForwardingConnection() {
            @Override
            public @NonNull Optional<URI> testConnection() {
                return Optional.empty();
            }
        });

        assertThat(provider.checkAccess())
                .returns(true, AccessReport::isAccessible)
                .returns(null, AccessReport::getUri);
    }

    @Test
    public void testCheckAccessWhenHttpStatus() {
        Provider<WebSource> provider = providerOf(new ForwardingConnection() {
            @Override
            public @NonNull Optional<URI> testConnection() throws IOException {
                throw new HttpStatusException(503, URI.create("http://localhost"), null);
            }
        });

        assertThat(provider.checkAccess())
                .returns(true, AccessReport::isReachable)
                .returns(false, AccessReport::isAccessible)
                .returns(URI.create("http://localhost"), AccessReport::getUri)
                .returns(503, AccessReport::getStatusCode)
                .returns("HTTP 503 on 'http://localhost'", AccessReport::getErrorMessage);
    }

    @Test
    public void testCheckAccessWhenFailure() {
        Provider<WebSource> provider = providerOf(new ForwardingConnection() {
            @Override
            public @NonNull Optional<URI> testConnection() throws IOException {
                throw new IOException("boom");
            }
        });

        assertThat(provider.checkAccess())
                .returns(false, AccessReport::isReachable)
                .returns(false, AccessReport::isAccessible)
                .returns(null, AccessReport::getStatusCode)
                .returns("boom", AccessReport::getErrorMessage);
    }

    @Test
    public void testGetSupportedFeatures() throws IOException {
        assertThat(validProvider().getSupportedFeatures()).isEmpty();
    }

    @Test
    public void testGetSupportedFeaturesIsSorted() throws IOException {
        Provider<WebSource> provider = providerOf(new ForwardingConnection() {
            @Override
            public @NonNull Set<Feature> getSupportedFeatures() {
                return EnumSet.of(Feature.DATA_QUERY_OBS_COUNT, Feature.DATA_QUERY_ALL_KEYWORD);
            }
        });

        assertThat(provider.getSupportedFeatures())
                .containsExactly(Feature.DATA_QUERY_ALL_KEYWORD, Feature.DATA_QUERY_OBS_COUNT);
    }

    @Test
    public void testConnectionIsClosedOnFailure() {
        boolean[] closed = {false};
        Provider<WebSource> provider = providerOf(new ForwardingConnection() {
            @Override
            public @NonNull Collection<Database> getDatabases() {
                throw new CustomException();
            }

            @Override
            public void close() {
                closed[0] = true;
            }
        });

        assertThatThrownBy(() -> provider.listDatabases(DatabasesRequest.DEFAULT))
                .isInstanceOf(CustomException.class);
        assertThat(closed[0]).isTrue();
    }

    @Test
    public void testListDatabases() throws IOException {
        assertThat(validProvider().listDatabases(DatabasesRequest.DEFAULT).getItems())
                .isSortedAccordingTo(Comparator.comparing(o -> o.getRef().toString()))
                .containsExactlyInAnyOrderElementsOf(REPO.getDatabases());
    }

    @Test
    public void testListDatabasesWithMaxResults() throws IOException {
        Database ecb = new Database(DatabaseRef.parse("ECB"), "European Central Bank");
        Database iif = new Database(DatabaseRef.parse("IIF"), "Invest in Finland");
        Provider<WebSource> provider = providerOfDatabases(Arrays.asList(ecb, iif));

        assertThat(provider.listDatabases(
                                DatabasesRequest.builder().maxResults(1).build())
                        .getItems())
                .containsExactly(ecb);
    }

    @Test
    public void testListDatabasesWithQuery() throws IOException {
        Database ecb = new Database(DatabaseRef.parse("ECB"), "European Central Bank");
        Database iif = new Database(DatabaseRef.parse("IIF"), "Invest in Finland");
        Provider<WebSource> provider = providerOfDatabases(Arrays.asList(ecb, iif));

        assertThat(provider.listDatabases(
                                DatabasesRequest.builder().query("Finland").build())
                        .getItems())
                .containsExactly(iif);

        assertThat(provider.listDatabases(
                                DatabasesRequest.builder().query("zzzyyyxxxwww").build())
                        .getItems())
                .isEmpty();
    }

    @Test
    public void testListFlows() throws IOException {
        assertThat(validProvider().listFlows(FlowsRequest.DEFAULT).getItems())
                .isSortedAccordingTo(Comparator.comparing(o -> o.getRef().toString()))
                .containsExactlyInAnyOrderElementsOf(REPO.getFlows());
    }

    @Test
    public void testListFlowsWithMaxResults() throws IOException {
        Flow cpi = Flow.builder()
                .ref(FlowRef.of("NBB", "CPI", "v1.0"))
                .structureRef(STRUCT_REF)
                .name("Consumer Price Index")
                .build();
        Flow gdp = Flow.builder()
                .ref(FlowRef.of("NBB", "GDP", "v1.0"))
                .structureRef(STRUCT_REF)
                .name("Gross Domestic Product")
                .build();
        Provider<WebSource> provider = providerOfFlows(Arrays.asList(gdp, cpi));

        assertThat(provider.listFlows(FlowsRequest.builder().maxResults(1).build())
                        .getItems())
                .containsExactly(cpi);
    }

    @Test
    public void testListFlowsWithOffset() throws IOException {
        Flow cpi = Flow.builder()
                .ref(FlowRef.of("NBB", "CPI", "v1.0"))
                .structureRef(STRUCT_REF)
                .name("Consumer Price Index")
                .build();
        Flow gdp = Flow.builder()
                .ref(FlowRef.of("NBB", "GDP", "v1.0"))
                .structureRef(STRUCT_REF)
                .name("Gross Domestic Product")
                .build();
        Provider<WebSource> provider = providerOfFlows(Arrays.asList(gdp, cpi));

        assertThat(provider.listFlows(FlowsRequest.builder().offset(1).build()))
                .returns(Collections.singletonList(gdp), SearchResult::getItems)
                .returns(2, SearchResult::getTotal);

        assertThat(provider.listFlows(FlowsRequest.builder().offset(5).build()))
                .returns(Collections.emptyList(), SearchResult::getItems)
                .returns(2, SearchResult::getTotal);

        assertThat(provider.listFlows(
                        FlowsRequest.builder().query("Product").maxResults(1).build()))
                .returns(Collections.singletonList(gdp), SearchResult::getItems)
                .returns(2, SearchResult::getTotal)
                .satisfies(result -> assertThat(result.getScores())
                        .describedAs("one score per item of the page")
                        .singleElement()
                        .satisfies(score -> assertThat(score).isGreaterThan(0).isLessThanOrEqualTo(1)));

        assertThat(provider.listFlows(FlowsRequest.DEFAULT).getScores())
                .describedAs("no score without query")
                .isEmpty();

        assertThatIllegalArgumentException()
                .isThrownBy(() ->
                        provider.listFlows(FlowsRequest.builder().offset(-1).build()));
    }

    @Test
    public void testListFlowsWithQuery() throws IOException {
        Flow cpi = Flow.builder()
                .ref(FlowRef.of("NBB", "CPI", "v1.0"))
                .structureRef(STRUCT_REF)
                .name("Consumer Price Index")
                .build();
        Flow gdp = Flow.builder()
                .ref(FlowRef.of("NBB", "GDP", "v1.0"))
                .structureRef(STRUCT_REF)
                .name("Gross Domestic Product")
                .build();
        Provider<WebSource> provider = providerOfFlows(Arrays.asList(gdp, cpi));

        assertThat(provider.listFlows(FlowsRequest.builder().query("Consumer").build())
                        .getItems())
                .containsExactly(cpi);

        assertThat(provider.listFlows(
                                FlowsRequest.builder().query("zzzyyyxxxwww").build())
                        .getItems())
                .isEmpty();
    }

    @Test
    public void testListFlowsReusesSearchIndexOfSameData() throws IOException {
        List<List<SearchDocument>> indexed = new ArrayList<>();
        SearchScoringProvider scoring = new SearchScoringProvider() {
            @Override
            public @NonNull String getScoringId() {
                return "COUNTING";
            }

            @Override
            public int getScoringRank() {
                return BUILTIN_SCORING_RANK;
            }

            @Override
            public @NonNull ScoringCategory getScoringCategory() {
                return ScoringCategory.LEXICAL;
            }

            @Override
            public @NonNull SearchScorer createScorer(@NonNull List<SearchDocument> documents) {
                indexed.add(documents);
                return query -> new double[documents.size()];
            }
        };
        List<Flow> sameFlows = Collections.singletonList(FLOW);
        List<Flow> equalFlows = new ArrayList<>(sameFlows);
        AtomicReference<Collection<Flow>> current = new AtomicReference<>(sameFlows);
        Provider<WebSource> provider = providerOf(
                new ForwardingConnection() {
                    @Override
                    public @NonNull Collection<Flow> getFlows(@NonNull DatabaseRef database) {
                        return current.get();
                    }
                },
                Collections.emptyList(),
                Collections.singletonList(scoring));
        FlowsRequest request = FlowsRequest.builder().query("x").build();

        provider.listFlows(request);
        provider.listFlows(request);
        assertThat(indexed).hasSize(1);

        current.set(equalFlows);
        provider.listFlows(request);
        assertThat(indexed).hasSize(2);
    }

    @Test
    public void testListFlowsWithPlainText() throws IOException {
        Flow cpi = Flow.builder()
                .ref(FlowRef.of("NBB", "CPI", "v1.0"))
                .structureRef(STRUCT_REF)
                .name("Consumer Price Index")
                .description("<b>Monthly</b>   index")
                .build();
        Provider<WebSource> provider = providerOfFlows(Collections.singletonList(cpi));

        assertThat(provider.listFlows(FlowsRequest.builder().plainText(true).build())
                        .getItems())
                .extracting(Flow::getDescription)
                .containsExactly("Monthly index");
    }

    @Test
    public void testListFlowsWithTruncate() throws IOException {
        Flow cpi = Flow.builder()
                .ref(FlowRef.of("NBB", "CPI", "v1.0"))
                .structureRef(STRUCT_REF)
                .name("Consumer Price Index")
                .description("hello world")
                .build();
        Provider<WebSource> provider = providerOfFlows(Collections.singletonList(cpi));

        assertThat(provider.listFlows(FlowsRequest.builder().truncate(5).build())
                        .getItems())
                .extracting(Flow::getDescription)
                .containsExactly("hell…");

        assertThatIllegalArgumentException()
                .isThrownBy(() ->
                        provider.listFlows(FlowsRequest.builder().truncate(-1).build()));
    }

    @Test
    public void testListFlowsWithDefaultDescriptionOptions() throws IOException {
        Flow cpi = Flow.builder()
                .ref(FlowRef.of("NBB", "CPI", "v1.0"))
                .structureRef(STRUCT_REF)
                .name("Consumer Price Index")
                .description("<b>hello</b> world")
                .build();
        Provider<WebSource> provider = providerOfFlows(Collections.singletonList(cpi));

        assertThat(provider.listFlows(FlowsRequest.DEFAULT).getItems())
                .extracting(Flow::getDescription)
                .containsExactly("<b>hello</b> world");
    }

    @Test
    public void testListDimensions() throws IOException {
        assertThat(validProvider()
                        .listDimensions(
                                DimensionsRequest.builder().flow(FLOW_REF).build())
                        .getItems())
                .isSortedAccordingTo(Comparator.comparing(Component::getId))
                .containsExactlyInAnyOrderElementsOf(
                        STRUCT.getDimensions().stream().map(Provider::removeCodes)::iterator);
    }

    @Test
    public void testListDimensionsWithMaxResults() throws IOException {
        Dimension freq = Dimension.builder().id("FREQ").name("Frequency").build();
        Dimension region = Dimension.builder().id("REGION").name("Region").build();
        Provider<WebSource> provider = providerOfStructure(Structure.builder()
                .ref(STRUCT_REF)
                .dimension(region)
                .dimension(freq)
                .primaryMeasureId("OBS_VALUE")
                .name("structName")
                .build());

        assertThat(provider.listDimensions(DimensionsRequest.builder()
                                .flow(FLOW_REF)
                                .maxResults(1)
                                .build())
                        .getItems())
                .containsExactly(region);
    }

    @Test
    public void testListDimensionsWithQuery() throws IOException {
        Dimension freq = Dimension.builder().id("FREQ").name("Frequency").build();
        Dimension region = Dimension.builder().id("REGION").name("Region").build();
        Provider<WebSource> provider = providerOfStructure(Structure.builder()
                .ref(STRUCT_REF)
                .dimension(region)
                .dimension(freq)
                .primaryMeasureId("OBS_VALUE")
                .name("structName")
                .build());

        assertThat(provider.listDimensions(DimensionsRequest.builder()
                                .flow(FLOW_REF)
                                .query("Frequency")
                                .build())
                        .getItems())
                .containsExactly(freq);

        assertThat(provider.listDimensions(DimensionsRequest.builder()
                                .flow(FLOW_REF)
                                .query("zzzyyyxxxwww")
                                .build())
                        .getItems())
                .isEmpty();
    }

    @Test
    public void testListAttributes() throws IOException {
        assertThat(validProvider()
                        .listAttributes(
                                AttributesRequest.builder().flow(FLOW_REF).build())
                        .getItems())
                .isSortedAccordingTo(Comparator.comparing(Component::getId))
                .containsExactlyInAnyOrderElementsOf(
                        STRUCT.getAttributes().stream().map(Provider::removeCodes)::iterator);
    }

    @Test
    public void testListAttributesWithMaxResults() throws IOException {
        Attribute obsStatus =
                Attribute.builder().id("OBS_STATUS").name("Observation status").build();
        Attribute title = Attribute.builder().id("TITLE").name("Title").build();
        Provider<WebSource> provider = providerOfStructure(Structure.builder()
                .ref(STRUCT_REF)
                .attribute(title)
                .attribute(obsStatus)
                .primaryMeasureId("OBS_VALUE")
                .name("structName")
                .build());

        assertThat(provider.listAttributes(AttributesRequest.builder()
                                .flow(FLOW_REF)
                                .maxResults(1)
                                .build())
                        .getItems())
                .containsExactly(obsStatus);
    }

    @Test
    public void testListAttributesWithQuery() throws IOException {
        Attribute obsStatus =
                Attribute.builder().id("OBS_STATUS").name("Observation status").build();
        Attribute title = Attribute.builder().id("TITLE").name("Title").build();
        Provider<WebSource> provider = providerOfStructure(Structure.builder()
                .ref(STRUCT_REF)
                .attribute(title)
                .attribute(obsStatus)
                .primaryMeasureId("OBS_VALUE")
                .name("structName")
                .build());

        assertThat(provider.listAttributes(AttributesRequest.builder()
                                .flow(FLOW_REF)
                                .query("Title")
                                .build())
                        .getItems())
                .containsExactly(title);

        assertThat(provider.listAttributes(AttributesRequest.builder()
                                .flow(FLOW_REF)
                                .query("zzzyyyxxxwww")
                                .build())
                        .getItems())
                .isEmpty();
    }

    @Test
    public void testListCodes() throws IOException {
        assertThat(validProvider()
                        .listCodes(CodesRequest.builder()
                                .flow(FLOW_REF)
                                .concept("FREQ")
                                .build())
                        .getItems())
                .containsExactlyElementsOf(codesOf(CL1.getCodes()));
    }

    @Test
    public void testListCodesWithUnknownConcept() throws IOException {
        assertThatExceptionOfType(ResourceNotFoundException.class)
                .isThrownBy(() -> validProvider()
                        .listCodes(CodesRequest.builder()
                                .flow(FLOW_REF)
                                .concept("zzzyyyxxxwww")
                                .build()))
                .withMessageContaining("Cannot find concept 'zzzyyyxxxwww'");
    }

    @Test
    public void testListCodesWithAttributeConcept() throws IOException {
        assertThat(validProvider()
                        .listCodes(CodesRequest.builder()
                                .flow(FLOW_REF)
                                .concept(CODED_ATTRIBUTE.getId())
                                .build())
                        .getItems())
                .containsExactlyElementsOf(codesOf(CL4.getCodes()));
    }

    @Test
    public void testListCodesWithMaxResults() throws IOException {
        assertThat(validProvider()
                        .listCodes(CodesRequest.builder()
                                .flow(FLOW_REF)
                                .concept("REGION")
                                .maxResults(1)
                                .build())
                        .getItems())
                .hasSize(1);
    }

    @Test
    public void testListCodesWithQuery() throws IOException {
        assertThat(validProvider()
                        .listCodes(CodesRequest.builder()
                                .flow(FLOW_REF)
                                .concept("REGION")
                                .query("Belgium")
                                .build())
                        .getItems())
                .containsExactly(Code.of("BE", "Belgium"));

        assertThat(validProvider()
                        .listCodes(CodesRequest.builder()
                                .flow(FLOW_REF)
                                .concept("REGION")
                                .query("zzzyyyxxxwww")
                                .build())
                        .getItems())
                .isEmpty();
    }

    @Test
    public void testListAvailability() throws IOException {
        assertThat(validProvider().listAvailability(availabilityOf(Key.ALL, "REGION")))
                .singleElement()
                .returns("REGION", Availability::getDimension)
                .extracting(Availability::getCodes, MAP)
                .containsExactly(entry("BE", "Belgium"), entry("FR", "France"));
    }

    @Test
    public void testListAvailabilityWithKey() throws IOException {
        assertThat(validProvider().listAvailability(availabilityOf(Key.parse("M..XXX"), "REGION")))
                .singleElement()
                .returns("REGION", Availability::getDimension)
                .extracting(Availability::getCodes, MAP)
                .containsExactly(entry("BE", "Belgium"));
    }

    @Test
    public void testListAvailabilityWithPartialKey() throws IOException {
        assertThat(validProvider().listAvailability(availabilityOf(Key.parse("M.FR"), "SECTOR")))
                .singleElement()
                .returns("SECTOR", Availability::getDimension)
                .extracting(Availability::getCodes, MAP)
                .containsExactly(entry("INDUSTRY", "Industry"));

        assertThat(validProvider().listAvailability(availabilityOf(Key.parse("M"), "REGION")))
                .singleElement()
                .returns("REGION", Availability::getDimension)
                .extracting(Availability::getCodes, MAP)
                .containsExactly(entry("BE", "Belgium"), entry("FR", "France"));
    }

    @Test
    public void testListAvailabilityWithDimensionIndex() throws IOException {
        assertThat(validProvider().listAvailability(availabilityOf(Key.ALL, "1")))
                .singleElement()
                .returns("REGION", Availability::getDimension)
                .extracting(Availability::getCodes, MAP)
                .containsExactly(entry("BE", "Belgium"), entry("FR", "France"));

        assertThat(validProvider().listAvailability(availabilityOf(Key.parse("M.FR"), "2")))
                .singleElement()
                .returns("SECTOR", Availability::getDimension)
                .extracting(Availability::getCodes, MAP)
                .containsExactly(entry("INDUSTRY", "Industry"));
    }

    @Test
    public void testListAvailabilityWithFirstWildcardDimension() throws IOException {
        assertThat(validProvider()
                        .listAvailability(AvailabilityRequest.builder()
                                .flow(FLOW_REF)
                                .key(Key.ALL)
                                .build()))
                .singleElement()
                .returns("FREQ", Availability::getDimension)
                .extracting(Availability::getCodes, MAP)
                .containsExactly(entry("M", "Monthly"));

        assertThat(validProvider().listAvailability(availabilityOf(Key.parse("M..XXX"), "")))
                .singleElement()
                .returns("REGION", Availability::getDimension)
                .extracting(Availability::getCodes, MAP)
                .containsExactly(entry("BE", "Belgium"));

        assertThat(validProvider().listAvailability(availabilityOf(Key.parse("M.FR"), "")))
                .singleElement()
                .returns("SECTOR", Availability::getDimension)
                .extracting(Availability::getCodes, MAP)
                .containsExactly(entry("INDUSTRY", "Industry"));
    }

    @Test
    public void testListAvailabilityWithoutWildcardDimension() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> validProvider().listAvailability(availabilityOf(Key.parse("M.FR.INDUSTRY"), "")))
                .withMessageContaining("Cannot find a wildcard dimension in key 'M.FR.INDUSTRY'");
    }

    @Test
    public void testListAvailabilityWithNonWildcardDimension() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> validProvider().listAvailability(availabilityOf(Key.parse("M.FR"), "REGION")))
                .withMessageContaining("Expecting dimension 'REGION' to be a wildcard in key 'M.FR.'");

        assertThatIllegalArgumentException()
                .isThrownBy(() -> validProvider().listAvailability(availabilityOf(Key.parse("M.FR"), "1")))
                .withMessageContaining("Expecting dimension 'REGION' to be a wildcard in key 'M.FR.'");
    }

    @Test
    public void testListAvailabilityWithUnknownDimension() {
        assertThatExceptionOfType(ResourceNotFoundException.class)
                .isThrownBy(() -> validProvider().listAvailability(availabilityOf(Key.ALL, "zzzyyyxxxwww")))
                .withMessageContaining("Cannot find dimension 'zzzyyyxxxwww'");

        assertThatExceptionOfType(ResourceNotFoundException.class)
                .isThrownBy(() -> validProvider().listAvailability(availabilityOf(Key.ALL, "3")))
                .withMessageContaining("Cannot find dimension '3'");

        assertThatExceptionOfType(ResourceNotFoundException.class)
                .isThrownBy(() -> validProvider().listAvailability(availabilityOf(Key.ALL, "-1")))
                .withMessageContaining("Cannot find dimension '-1'");
    }

    @Test
    public void testListAvailabilityWithAllDimensions() throws IOException {
        assertThat(validProvider().listAvailability(availabilityOf(Key.parse("M.FR.INDUSTRY"), "*")))
                .extracting(
                        Availability::getDimension,
                        availability -> availability.getCodes().keySet())
                .containsExactly(
                        tuple("FREQ", singleton("M")),
                        tuple("REGION", new HashSet<>(Arrays.asList("BE", "FR"))),
                        tuple("SECTOR", singleton("INDUSTRY")));
    }

    @Test
    public void testListAvailabilityWithUnmappedCode() throws IOException {
        Provider<WebSource> provider = providerOf(new ForwardingConnection() {
            @Override
            public @NonNull Collection<String> getAvailableDimensionCodes(
                    @NonNull DatabaseRef database,
                    @NonNull FlowRef flowRef,
                    @NonNull Key constraints,
                    int dimensionIndex) {
                return Collections.singletonList("zzzyyyxxxwww");
            }
        });

        assertThat(provider.listAvailability(availabilityOf(Key.ALL, "REGION")))
                .singleElement()
                .extracting(Availability::getCodes, MAP)
                .containsExactly(entry("zzzyyyxxxwww", null));
    }

    private static AvailabilityRequest availabilityOf(Key key, String dimension) {
        return AvailabilityRequest.builder()
                .flow(FLOW_REF)
                .key(key)
                .dimension(dimension)
                .build();
    }

    @Test
    public void testGetMeta() throws IOException {
        assertThat(validProvider().getMeta(MetaRequest.builder().flow(FLOW_REF).build()))
                .isEqualTo(META_SET);
    }

    @Test
    public void testGetData() throws IOException {
        assertThat(validProvider().getData(DataRequest.builder().flow(FLOW_REF).build()))
                .isEqualTo(DATA_SET);
    }

    @Test
    public void testGetDataWithPartialKey() throws IOException {
        Provider<WebSource> provider = providerOf(new ForwardingConnection() {
            @Override
            public @NonNull DataSet getData(
                    @NonNull DatabaseRef database, @NonNull FlowRef flowRef, @NonNull Query query) {
                return DATA_SET.getData(query);
            }
        });

        DataSet partial = provider.getData(
                DataRequest.builder().flow(FLOW_REF).keyOf("M.BE").build());
        assertThat(partial.getQuery().getKey()).hasToString("M.BE.");
        assertThat(partial).extracting(Series::getKey).containsExactlyInAnyOrder(K1, K2);

        assertThat(provider.getData(
                        DataRequest.builder().flow(FLOW_REF).keyOf("M").build()))
                .extracting(Series::getKey)
                .containsExactlyInAnyOrder(K1, K2, K3);

        assertThat(provider.getData(DataRequest.builder()
                        .flow(FLOW_REF)
                        .keyOf("M.FR.INDUSTRY")
                        .build()))
                .extracting(Series::getKey)
                .containsExactly(K3);
    }

    @Test
    public void testGetDataWithSeriesPaging() throws IOException {
        Provider<WebSource> provider = providerOf(new ForwardingConnection() {
            @Override
            public @NonNull DataSet getData(
                    @NonNull DatabaseRef database, @NonNull FlowRef flowRef, @NonNull Query query) {
                return DATA_SET.getData(query);
            }
        });
        DataSet all = provider.getData(DataRequest.builder().flow(FLOW_REF).build());
        List<Key> keys = all.stream()
                .map(Series::getKey)
                .sorted(Comparator.comparing(Key::toString))
                .collect(toList());
        assertThat(keys).hasSizeGreaterThanOrEqualTo(3);
        assertThat(all.getTotal()).isEqualTo(keys.size());

        DataSet page = provider.getData(DataRequest.builder()
                .flow(FLOW_REF)
                .seriesOffset(1)
                .seriesLimit(1)
                .build());
        assertThat(page.getTotal()).isEqualTo(keys.size());
        assertThat(page).extracting(Series::getKey).containsExactly(keys.get(1));

        DataSet beyond = provider.getData(
                DataRequest.builder().flow(FLOW_REF).seriesOffset(keys.size()).build());
        assertThat(beyond.getTotal()).isEqualTo(keys.size());
        assertThat(beyond).isEmpty();

        assertThatIllegalArgumentException()
                .isThrownBy(() -> provider.getData(
                        DataRequest.builder().flow(FLOW_REF).seriesOffset(-1).build()));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> provider.getData(
                        DataRequest.builder().flow(FLOW_REF).seriesLimit(-1).build()));

        DataSet unlimited = provider.getData(DataRequest.builder()
                .flow(FLOW_REF)
                .seriesLimit(0)
                .firstNObservations(0)
                .lastNObservations(0)
                .build());
        assertThat(unlimited.getData()).isEqualTo(all.getData());
    }

    @Test
    public void testGetDataWithInvalidObsFilters() {
        Provider<WebSource> provider = providerOf(new ForwardingConnection() {
            @Override
            public @NonNull DataSet getData(
                    @NonNull DatabaseRef database, @NonNull FlowRef flowRef, @NonNull Query query) throws IOException {
                throw new IOException("Must not reach the source");
            }
        });

        assertThatIllegalArgumentException()
                .isThrownBy(() -> provider.getData(DataRequest.builder()
                        .flow(FLOW_REF)
                        .firstNObservations(-1)
                        .build()))
                .withMessageContaining("firstNObservations");
        assertThatIllegalArgumentException()
                .isThrownBy(() -> provider.getData(DataRequest.builder()
                        .flow(FLOW_REF)
                        .lastNObservations(-1)
                        .build()))
                .withMessageContaining("lastNObservations");
        assertThatIllegalArgumentException()
                .isThrownBy(() -> provider.getData(DataRequest.builder()
                        .flow(FLOW_REF)
                        .startPeriodOf("2021")
                        .endPeriodOf("2020")
                        .build()))
                .withMessageContaining("startPeriod");
    }

    @Test
    public void testExportData(@TempDir Path tmp) throws IOException {
        FileFormatInfo info = exportInfoOf(".txt", true);
        Provider<WebSource> provider = providerOf(
                TestConnection.TEST_VALID,
                Arrays.asList(
                        new ExportPersistence("DATA", null),
                        new ExportPersistence("DATA", exportInfoOf(".in", false)),
                        new ExportPersistence("DATA", info),
                        new ExportPersistence("DATA", exportInfoOf(".later", true))));
        DataRequest request = DataRequest.builder().flow(FLOW_REF).build();
        String expected = "DATA:" + META_SET.getFlow().getRef() + ":{}:"
                + DATA_SET.getData().size() + ":"
                + DATA_SET.stream()
                        .map(series -> series.getKey().toString())
                        .sorted()
                        .collect(Collectors.joining(","));

        ByteArrayOutputStream stream = new ByteArrayOutputStream();
        assertThat(provider.exportData(request, "data", stream)).isEqualTo(info);
        assertThat(stream.toString("UTF-8")).isEqualTo(expected);

        Path file = tmp.resolve("data.txt");
        assertThat(provider.exportData(request, "Data", file)).isEqualTo(info);
        assertThat(new String(Files.readAllBytes(file), StandardCharsets.UTF_8)).isEqualTo(expected);

        ByteArrayOutputStream withProperties = new ByteArrayOutputStream();
        provider.exportData(request, "DATA", Collections.singletonMap("k", "v"), withProperties);
        assertThat(withProperties.toString("UTF-8")).contains(":{k=v}:");
    }

    @Test
    public void testExportDataSortsSeries() throws IOException {
        List<Series> reversed = new ArrayList<>(DATA_SET.getData());
        reversed.sort(Comparator.comparing((Series series) -> series.getKey().toString())
                .reversed());
        Provider<WebSource> provider = providerOf(
                new ForwardingConnection() {
                    @Override
                    public @NonNull DataSet getData(
                            @NonNull DatabaseRef database, @NonNull FlowRef flowRef, @NonNull Query query) {
                        return DATA_SET.toBuilder().clearData().data(reversed).build();
                    }
                },
                Collections.singletonList(new ExportPersistence("DATA", exportInfoOf(".txt", true))));
        DataRequest request = DataRequest.builder().flow(FLOW_REF).build();
        String sortedKeys = reversed.stream()
                .map(series -> series.getKey().toString())
                .sorted()
                .collect(Collectors.joining(","));

        ByteArrayOutputStream stream = new ByteArrayOutputStream();
        provider.exportData(request, "data", stream);
        assertThat(stream.toString("UTF-8")).endsWith(":" + sortedKeys);
    }

    @Test
    public void testExportDataWithUnknownFormat() {
        Provider<WebSource> provider = providerOf(
                TestConnection.TEST_VALID,
                Arrays.asList(
                        new ExportPersistence("READ_ONLY", exportInfoOf(".in", false)),
                        new ExportPersistence("DATA", exportInfoOf(".txt", true))));
        DataRequest request = DataRequest.builder().flow(FLOW_REF).build();

        assertThatIllegalArgumentException()
                .isThrownBy(() -> provider.exportData(request, "read_only", new ByteArrayOutputStream()))
                .withMessage("Unknown export format: 'read_only', expecting one of [data]");
    }

    private static Provider<WebSource> validProvider() {
        return new Provider<>(SdmxManagerTest.validManager(), BASIC_SOURCE);
    }

    private static Provider<WebSource> providerOfDatabases(Collection<Database> databases) {
        return providerOf(new ForwardingConnection() {
            @Override
            public @NonNull Collection<Database> getDatabases() {
                return databases;
            }
        });
    }

    private static List<Code> codesOf(Map<String, String> codes) {
        return codes.entrySet().stream()
                .map(entry -> Code.of(entry.getKey(), entry.getValue()))
                .collect(toList());
    }

    private static Provider<WebSource> providerOfFlows(Collection<Flow> flows) {
        return providerOf(new ForwardingConnection() {
            @Override
            public @NonNull Collection<Flow> getFlows(@NonNull DatabaseRef database) {
                return flows;
            }
        });
    }

    private static Provider<WebSource> providerOfStructure(Structure structure) {
        return providerOf(new ForwardingConnection() {
            @Override
            public @NonNull MetaSet getMeta(@NonNull DatabaseRef database, @NonNull FlowRef flowRef) {
                return MetaSet.builder().flow(FLOW).structure(structure).build();
            }
        });
    }

    private static Provider<WebSource> providerOf(Connection connection) {
        return providerOf(connection, Collections.emptyList());
    }

    private static Provider<WebSource> providerOf(Connection connection, List<Persistence> persistences) {
        return providerOf(connection, persistences, Collections.emptyList());
    }

    private static Provider<WebSource> providerOf(
            Connection connection, List<Persistence> persistences, List<SearchScoringProvider> scoringProviders) {
        SdmxManager<WebSource> manager = new SdmxManager<WebSource>() {
            @Override
            public @NonNull Connection getConnection(@NonNull WebSource source, @NonNull Languages languages) {
                return connection;
            }

            @Override
            public Function<? super WebSource, EventListener> getOnEvent() {
                return null;
            }

            @Override
            public Function<? super WebSource, ErrorListener> getOnError() {
                return null;
            }

            @Override
            public @NonNull List<Persistence> getPersistences() {
                return persistences;
            }

            @Override
            public @NonNull List<SearchScoringProvider> getScoringProviders() {
                return scoringProviders;
            }
        };
        return new Provider<>(manager, BASIC_SOURCE);
    }

    private static FileFormatInfo exportInfoOf(String fileExtension, boolean formattingSupported) {
        return FileFormatInfo.builder()
                .mediaType("text/plain")
                .fileExtension(fileExtension)
                .parsingSupported(false)
                .formattingSupported(formattingSupported)
                .build();
    }

    @lombok.RequiredArgsConstructor
    private static final class ExportPersistence implements Persistence {

        private final String id;
        private final @Nullable FileFormatInfo info;

        @lombok.experimental.Delegate
        private final Persistence delegate = Persistence.noOp();

        @Override
        public @NonNull String getPersistenceId() {
            return id;
        }

        @Override
        public @NonNull Map<Class<? extends HasPersistence>, FileFormatInfo> getFormatInfos() {
            return info != null ? Collections.singletonMap(DataSet.class, info) : Collections.emptyMap();
        }

        @Override
        public @NonNull FileFormat<DataSet> getDataFormat(
                @NonNull MetaSet meta, @NonNull Map<String, String> properties) {
            return new ExportFormat(id + ":" + meta.getFlow().getRef() + ":" + properties);
        }
    }

    @lombok.RequiredArgsConstructor
    private static final class ExportFormat implements FileFormat<DataSet> {

        private final String prefix;

        @lombok.experimental.Delegate
        private final FileFormat<DataSet> delegate = FileFormat.noOp();

        @Override
        public void formatPath(@NonNull DataSet value, @NonNull Path target) throws IOException {
            Files.write(target, toBytes(value));
        }

        @Override
        public void formatStream(@NonNull DataSet value, @NonNull OutputStream resource) throws IOException {
            resource.write(toBytes(value));
        }

        private byte[] toBytes(DataSet value) {
            return (prefix + ":" + value.getData().size() + ":"
                            + value.stream()
                                    .map(series -> series.getKey().toString())
                                    .collect(Collectors.joining(",")))
                    .getBytes(StandardCharsets.UTF_8);
        }
    }

    /**
     * A {@link Connection} that forwards every call to {@link TestConnection#TEST_VALID} by
     * default, so that subclasses only need to override the method(s) relevant to the test.
     */
    private static class ForwardingConnection implements Connection {

        @Override
        public @NonNull Optional<URI> testConnection() throws IOException {
            return TestConnection.TEST_VALID.testConnection();
        }

        @Override
        public @NonNull Collection<Database> getDatabases() throws IOException {
            return TestConnection.TEST_VALID.getDatabases();
        }

        @Override
        public @NonNull Collection<Flow> getFlows(@NonNull DatabaseRef database) throws IOException {
            return TestConnection.TEST_VALID.getFlows(database);
        }

        @Override
        public @NonNull MetaSet getMeta(@NonNull DatabaseRef database, @NonNull FlowRef flowRef) throws IOException {
            return TestConnection.TEST_VALID.getMeta(database, flowRef);
        }

        @Override
        public @NonNull DataSet getData(@NonNull DatabaseRef database, @NonNull FlowRef flowRef, @NonNull Query query)
                throws IOException {
            return TestConnection.TEST_VALID.getData(database, flowRef, query);
        }

        @Override
        public @NonNull Stream<Series> getDataStream(
                @NonNull DatabaseRef database, @NonNull FlowRef flowRef, @NonNull Query query) throws IOException {
            return TestConnection.TEST_VALID.getDataStream(database, flowRef, query);
        }

        @Override
        public @NonNull Collection<String> getAvailableDimensionCodes(
                @NonNull DatabaseRef database, @NonNull FlowRef flowRef, @NonNull Key constraints, int dimensionIndex)
                throws IOException {
            return TestConnection.TEST_VALID.getAvailableDimensionCodes(database, flowRef, constraints, dimensionIndex);
        }

        @Override
        public @NonNull Set<Feature> getSupportedFeatures() throws IOException {
            return TestConnection.TEST_VALID.getSupportedFeatures();
        }

        @Override
        public void close() throws IOException {
            TestConnection.TEST_VALID.close();
        }
    }
}
