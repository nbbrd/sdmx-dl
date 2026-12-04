package sdmxdl;

import static java.util.Comparator.comparing;
import static java.util.stream.Collectors.toList;

import internal.sdmxdl.SearchSupport;
import internal.sdmxdl.web.HybridSearch;
import java.io.IOException;
import java.io.OutputStream;
import java.net.URI;
import java.nio.file.Path;
import java.time.Duration;
import java.util.*;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;
import lombok.AccessLevel;
import lombok.NonNull;
import nbbrd.design.MightBePromoted;
import sdmxdl.ext.FileFormat;
import sdmxdl.ext.FileFormatInfo;
import sdmxdl.ext.Persistence;
import sdmxdl.web.HttpStatusException;
import sdmxdl.web.Search;
import sdmxdl.web.spi.SearchScoringProvider;

/**
 * Facade that binds a {@link SdmxManager} to a specific {@link Source} and exposes
 * SDMX-related resources and data through simple request/response methods.
 *
 * <p>A provider is bound to a specific {@link Source} type and is responsible for
 * discovering metadata (databases, flows, structure) and retrieving data according to
 * request objects.
 *
 * <p>Every method opens a short-lived {@link Connection} via {@link
 * SdmxManager#getConnection(Source, Languages)}, uses it to satisfy the request, then closes
 * it (even if an exception occurs), so instances of this class are cheap to keep around and
 * do not need to be closed themselves.
 *
 * <p>Instances are typically obtained through {@link SdmxManager#using(Source)} rather than
 * constructed directly.
 *
 * @param <SOURCE> concrete source type handled by this provider
 */
@lombok.AllArgsConstructor(access = AccessLevel.PACKAGE)
public final class Provider<SOURCE extends Source> {

    private final @NonNull SdmxManager<SOURCE> manager;

    private final @NonNull SOURCE source;

    /**
     * Returns the source descriptor associated with this provider.
     *
     * @return non-null source metadata/configuration
     */
    public @NonNull SOURCE getSource() {
        return this.source;
    }

    /**
     * Performs a live access check against the underlying remote/local source.
     *
     * <p>This method does not throw on failure: errors are reported in the returned
     * {@link AccessReport}. A source that answers with an error status is reported as
     * reachable but not accessible.
     *
     * @return non-null access report
     */
    public @NonNull AccessReport checkAccess() {
        try (Connection connection = manager.getConnection(source, Languages.ANY)) {
            long start = System.nanoTime();
            try {
                URI uri = connection.testConnection().orElse(null);
                return AccessReport.builder()
                        .reachable(true)
                        .accessible(true)
                        .uri(uri)
                        .duration(Duration.ofNanos(System.nanoTime() - start))
                        .build();
            } catch (HttpStatusException ex) {
                return AccessReport.builder()
                        .reachable(true)
                        .accessible(false)
                        .uri(ex.getUri())
                        .duration(Duration.ofNanos(System.nanoTime() - start))
                        .statusCode(ex.getStatusCode())
                        .errorMessage(ex.getMessage())
                        .build();
            }
        } catch (IOException ex) {
            return AccessReport.builder()
                    .reachable(false)
                    .accessible(false)
                    .errorMessage(ex.getMessage())
                    .build();
        }
    }

    /**
     * Lists the features supported by this provider.
     *
     * <p>Features are returned in natural order.
     *
     * @return non-null sorted set of supported features
     * @throws IOException if capabilities cannot be retrieved due to I/O issues
     */
    public @NonNull SortedSet<Feature> getSupportedFeatures() throws IOException {
        try (Connection connection = manager.getConnection(source, Languages.ANY)) {
            return new TreeSet<>(connection.getSupportedFeatures());
        }
    }

    /**
     * Lists databases available for the given source request.
     *
     * <p>When {@link DatabasesRequest#getQuery()} is empty, all entries match and are sorted by
     * database reference string value.
     *
     * <p>When a non-empty query is provided, entries are ranked by relevance using
     * {@link sdmxdl.web.Search#ofDatabases(java.util.Collection)}, best match first.
     *
     * <p>Matches are then paged according to {@link DatabasesRequest#getOffset()} and
     * {@link DatabasesRequest#getEffectiveMaxResults()}.
     *
     * @param request source-level request parameters (non-null)
     * @return non-null page of databases with the total number of matches
     * @throws IllegalArgumentException if the paging parameters are invalid
     * @throws IOException if database discovery fails due to I/O issues
     */
    public @NonNull SearchResult<Database> listDatabases(@NonNull DatabasesRequest request) throws IOException {
        try (Connection connection = manager.getConnection(source, request.getLanguages())) {
            return SearchSupport.search(
                    connection.getDatabases(),
                    request,
                    comparing(HasReference::getRef),
                    items -> cachedSearch(items, () -> HybridSearch.ofDatabases(items, scoringProviders())),
                    UnaryOperator.identity());
        }
    }

    /**
     * Lists flows available in the requested database context.
     *
     * <p>When {@link FlowsRequest#getQuery()} is empty, all entries match and are sorted by
     * flow reference string value.
     *
     * <p>When a non-empty query is provided, entries are ranked by relevance using
     * {@link sdmxdl.web.Search#ofFlows(java.util.Collection)}, best match first.
     *
     * <p>Matches are then paged according to {@link FlowsRequest#getOffset()} and
     * {@link FlowsRequest#getEffectiveMaxResults()}.
     *
     * <p>When {@link FlowsRequest#isPlainText()} is {@code true} and/or
     * {@link FlowsRequest#getTruncate()} is set, each flow's description is
     * cleaned (markup stripped) and/or truncated accordingly; see {@link HasDescription}.
     *
     * @param request database-level request parameters (non-null)
     * @return non-null page of flows with the total number of matches
     * @throws IllegalArgumentException if the paging parameters are invalid
     * @throws IOException if flow discovery fails due to I/O issues
     */
    public @NonNull SearchResult<Flow> listFlows(@NonNull FlowsRequest request) throws IOException {
        try (Connection connection = manager.getConnection(source, request.getLanguages())) {
            return SearchSupport.search(
                    connection.getFlows(request.getDatabase()),
                    request,
                    comparing(HasReference::getRef),
                    items -> cachedSearch(items, () -> HybridSearch.ofFlows(items, scoringProviders())),
                    SearchSupport.flowTransformer(request.isPlainText(), request.getTruncate()));
        }
    }

    /**
     * Lists dimensions of the structure associated with the requested flow.
     *
     * <p>When {@link DimensionsRequest#getQuery()} is empty, all entries match and are sorted by
     * index.
     *
     * <p>When a non-empty query is provided, entries are ranked by relevance using
     * {@link sdmxdl.web.Search#ofDimensions(java.util.Collection)}, best match first.
     *
     * <p>Matches are then paged according to {@link DimensionsRequest#getOffset()} and
     * {@link DimensionsRequest#getEffectiveMaxResults()}.
     *
     * @param request component-level request parameters (non-null)
     * @return non-null page of dimensions (without codes) with the total number of matches
     * @throws IllegalArgumentException if the paging parameters are invalid
     * @throws IOException if structure retrieval fails due to I/O issues
     */
    public @NonNull SearchResult<Dimension> listDimensions(@NonNull DimensionsRequest request) throws IOException {
        try (Connection connection = manager.getConnection(source, request.getLanguages())) {
            return SearchSupport.search(
                    connection
                            .getMeta(request.getDatabase(), request.getFlow())
                            .getStructure()
                            .getDimensions(),
                    request,
                    null,
                    items -> cachedSearch(items, () -> HybridSearch.ofDimensions(items, scoringProviders())),
                    Provider::removeCodes);
        }
    }

    /**
     * Lists attributes of the structure associated with the requested flow.
     *
     * <p>When {@link AttributesRequest#getQuery()} is empty, all entries match and are sorted by
     * component id.
     *
     * <p>When a non-empty query is provided, entries are ranked by relevance using
     * {@link sdmxdl.web.Search#ofAttributes(java.util.Collection)}, best match first.
     *
     * <p>Matches are then paged according to {@link AttributesRequest#getOffset()} and
     * {@link AttributesRequest#getEffectiveMaxResults()}.
     *
     * @param request component-level request parameters (non-null)
     * @return non-null page of attributes (without codes) with the total number of matches
     * @throws IllegalArgumentException if the paging parameters are invalid
     * @throws IOException if structure retrieval fails due to I/O issues
     */
    public @NonNull SearchResult<Attribute> listAttributes(@NonNull AttributesRequest request) throws IOException {
        try (Connection connection = manager.getConnection(source, request.getLanguages())) {
            return SearchSupport.search(
                    connection
                            .getMeta(request.getDatabase(), request.getFlow())
                            .getStructure()
                            .getAttributes(),
                    request,
                    comparing(Component::getId),
                    items -> cachedSearch(items, () -> HybridSearch.ofAttributes(items, scoringProviders())),
                    Provider::removeCodes);
        }
    }

    /**
     * Lists codes of the codelist associated with the requested concept (a dimension or
     * attribute id) within the structure of the requested flow.
     *
     * <p>When the matching component is not coded, an empty result is returned.
     *
     * <p>When {@link CodesRequest#getQuery()} is empty, all entries match and keep the codelist
     * order.
     *
     * <p>When a non-empty query is provided, entries are ranked by relevance using
     * {@link sdmxdl.web.Search#ofCodes(java.util.Map)}, best match first.
     *
     * <p>Matches are then paged according to {@link CodesRequest#getOffset()} and
     * {@link CodesRequest#getEffectiveMaxResults()}.
     *
     * @param request concept-level request parameters (non-null)
     * @return non-null page of codes with the total number of matches
     * @throws ResourceNotFoundException if no dimension or attribute matches {@link CodesRequest#getConcept()}
     * @throws IllegalArgumentException if the paging parameters are invalid
     * @throws IOException if structure retrieval fails due to I/O issues
     */
    public @NonNull SearchResult<Code> listCodes(@NonNull CodesRequest request) throws IOException {
        try (Connection connection = manager.getConnection(source, request.getLanguages())) {
            Map<String, String> result = loadComponent(connection, request);
            return SearchSupport.search(
                    result.entrySet(),
                    request,
                    null,
                    ignore -> cachedSearch(result, () -> HybridSearch.ofCodes(result, scoringProviders())),
                    entry -> Code.of(entry.getKey(), entry.getValue()));
        }
    }

    /**
     * Lists the codes that are actually available for the requested dimension, given the
     * requested key constraints, within the structure of the requested flow.
     *
     * <p>The requested dimension is resolved as described in {@link AvailabilityRequest}: by id,
     * then by zero-based index, or as the first wildcard dimension of the key when empty. The
     * resolved dimension must be a wildcard in the key.
     *
     * <p>When the requested dimension is {@link AvailabilityRequest#ALL_DIMENSIONS}, every
     * dimension is returned in structure order, each one computed with its own code removed
     * from the key (faceted availability): the codes of a dimension depend only on the codes
     * selected in the other dimensions.
     *
     * <p>Codes are returned sorted by id and mapped to their label as defined in the
     * dimension's codelist. When a code has no matching label, its value is {@code null}.
     *
     * <p>A partial key (fewer dimensions than the structure) is expanded with trailing
     * wildcards before being sent to the connection; see {@link Key#normalize(Structure)}.
     *
     * @param request dimension/key-level request parameters (non-null)
     * @return non-null availability of the resolved dimension (possibly without codes), or of
     *     every dimension
     * @throws ResourceNotFoundException if the requested dimension cannot be resolved
     * @throws IllegalArgumentException if the requested dimension is not a wildcard in the key
     * @throws IOException if metadata/data retrieval fails due to I/O issues
     */
    public @NonNull List<Availability> listAvailability(@NonNull AvailabilityRequest request) throws IOException {
        try (Connection connection = manager.getConnection(source, request.getLanguages())) {
            Structure structure =
                    connection.getMeta(request.getDatabase(), request.getFlow()).getStructure();
            Key key = request.getKey().normalize(structure);
            if (request.getDimension().equals(AvailabilityRequest.ALL_DIMENSIONS)) {
                List<Availability> result = new ArrayList<>();
                for (int index = 0; index < structure.getDimensions().size(); index++) {
                    result.add(getAvailability(connection, request, structure, relax(key, index), index));
                }
                return result;
            }
            int index = resolveDimensionIndex(structure, key, request.getDimension());
            return Collections.singletonList(getAvailability(connection, request, structure, key, index));
        }
    }

    private static Availability getAvailability(
            Connection connection, AvailabilityRequest request, Structure structure, Key key, int index)
            throws IOException {
        Dimension dimension = structure.getDimensions().get(index);
        Map<String, String> labels = dimension.getCodes();
        Availability.Builder result = Availability.builder().dimension(dimension.getId());
        for (String code :
                connection.getAvailableDimensionCodes(request.getDatabase(), request.getFlow(), key, index)) {
            result.code(code, labels.get(code));
        }
        return result.build();
    }

    private static Key relax(Key key, int index) {
        return isWildcard(key, index) ? key : key.with("", index);
    }

    /**
     * Retrieves structural metadata (dimensions, attributes, etc.) for a flow.
     *
     * @param request flow-level request parameters (non-null)
     * @return non-null metadata set for the targeted flow
     * @throws IOException if metadata retrieval fails due to I/O issues
     */
    public @NonNull MetaSet getMeta(@NonNull MetaRequest request) throws IOException {
        try (Connection connection = manager.getConnection(source, request.getLanguages())) {
            return connection.getMeta(request.getDatabase(), request.getFlow());
        }
    }

    /**
     * Retrieves data matching the given key request.
     *
     * <p>A partial key (fewer dimensions than the structure) is expanded with trailing
     * wildcards before being sent to the connection; see {@link Key#normalize(Structure)}.
     *
     * <p>The series can be paged with {@link DataRequest#getSeriesOffset()} and {@link
     * DataRequest#getSeriesLimit()}, sorted by key so that pages are stable; the number of series
     * before paging is then given by {@link DataSet#getTotal()}.
     *
     * @param request key/data query parameters (non-null)
     * @return non-null dataset containing matching observations/series
     * @throws IllegalArgumentException if the series paging parameters are invalid
     * @throws IOException if data retrieval fails due to I/O issues
     */
    public @NonNull DataSet getData(@NonNull DataRequest request) throws IOException {
        checkSeriesPaging(request);
        try (Connection connection = manager.getConnection(source, request.getLanguages())) {
            Query query = request.toQuery();
            if (!Key.ALL.equals(query.getKey())) {
                Structure structure = connection
                        .getMeta(request.getDatabase(), request.getFlow())
                        .getStructure();
                query = query.toBuilder()
                        .key(query.getKey().normalize(structure))
                        .build();
            }
            DataSet result = connection.getData(request.getDatabase(), request.getFlow(), query);
            return request.isSeriesPaged() ? pageSeries(result, request) : result;
        }
    }

    /**
     * Retrieves data matching the given request and writes it to a stream in an export format.
     *
     * @param request key/data query parameters (non-null)
     * @param format the id of an export format, ignoring case (e.g. {@code csv})
     * @param output the target stream, left open
     * @return non-null info about the written content (media type, file extension)
     * @throws IllegalArgumentException if the format is unknown or the request is invalid
     * @throws IOException if data retrieval or writing fails due to I/O issues
     * @see #exportData(DataRequest, String, Map, OutputStream)
     */
    public @NonNull FileFormatInfo exportData(
            @NonNull DataRequest request, @NonNull String format, @NonNull OutputStream output) throws IOException {
        return exportData(request, format, Collections.emptyMap(), output);
    }

    /**
     * Retrieves data matching the given request and writes it to a stream in an export format.
     *
     * <p>Export formats are provided by the {@link Persistence persistences} of the manager that
     * can format data sets; the structure needed by the format is retrieved with the same
     * database, flow and languages as the request. The series are sorted by key so that all
     * formats have the same stable order.
     *
     * @param request key/data query parameters (non-null)
     * @param format the id of an export format, ignoring case (e.g. {@code csv})
     * @param properties per-call format properties, overriding system properties
     * @param output the target stream, left open
     * @return non-null info about the written content (media type, file extension)
     * @throws IllegalArgumentException if the format is unknown or the request is invalid
     * @throws IOException if data retrieval or writing fails due to I/O issues
     */
    public @NonNull FileFormatInfo exportData(
            @NonNull DataRequest request,
            @NonNull String format,
            @NonNull Map<String, String> properties,
            @NonNull OutputStream output)
            throws IOException {
        Persistence persistence = manager.getExportPersistence(format);
        getExportFormat(persistence, request, properties)
                .formatStream(getData(request).sortedByKey(), output);
        return getExportInfo(persistence);
    }

    /**
     * Retrieves data matching the given request and writes it to a file in an export format.
     *
     * @param request key/data query parameters (non-null)
     * @param format the id of an export format, ignoring case (e.g. {@code csv})
     * @param output the target file
     * @return non-null info about the written content (media type, file extension)
     * @throws IllegalArgumentException if the format is unknown or the request is invalid
     * @throws IOException if data retrieval or writing fails due to I/O issues
     * @see #exportData(DataRequest, String, Map, OutputStream)
     */
    public @NonNull FileFormatInfo exportData(
            @NonNull DataRequest request, @NonNull String format, @NonNull Path output) throws IOException {
        return exportData(request, format, Collections.emptyMap(), output);
    }

    /**
     * Retrieves data matching the given request and writes it to a file in an export format.
     *
     * @param request key/data query parameters (non-null)
     * @param format the id of an export format, ignoring case (e.g. {@code csv})
     * @param properties per-call format properties, overriding system properties
     * @param output the target file
     * @return non-null info about the written content (media type, file extension)
     * @throws IllegalArgumentException if the format is unknown or the request is invalid
     * @throws IOException if data retrieval or writing fails due to I/O issues
     * @see #exportData(DataRequest, String, Map, OutputStream)
     */
    public @NonNull FileFormatInfo exportData(
            @NonNull DataRequest request,
            @NonNull String format,
            @NonNull Map<String, String> properties,
            @NonNull Path output)
            throws IOException {
        Persistence persistence = manager.getExportPersistence(format);
        getExportFormat(persistence, request, properties)
                .formatPath(getData(request).sortedByKey(), output);
        return getExportInfo(persistence);
    }

    private FileFormat<DataSet> getExportFormat(
            Persistence persistence, DataRequest request, Map<String, String> properties) throws IOException {
        MetaSet meta = getMeta(MetaRequest.builder()
                .database(request.getDatabase())
                .flow(request.getFlow())
                .languages(request.getLanguages())
                .build());
        return persistence.getDataFormat(meta, properties);
    }

    private static FileFormatInfo getExportInfo(Persistence persistence) {
        return Objects.requireNonNull(SdmxManager.getExportInfoOrNull(persistence));
    }

    private static void checkSeriesPaging(DataRequest request) throws IllegalArgumentException {
        if (request.getSeriesOffset() < 0) {
            throw new IllegalArgumentException("Invalid series offset: " + request.getSeriesOffset());
        }
        if (request.getSeriesLimit() != null && request.getSeriesLimit() <= 0) {
            throw new IllegalArgumentException("Invalid series limit: " + request.getSeriesLimit());
        }
    }

    private static DataSet pageSeries(DataSet dataSet, DataRequest request) {
        Integer limit = request.getSeriesLimit();
        return dataSet.toBuilder()
                .clearData()
                .data(dataSet.stream()
                        .sorted(Series.BY_KEY)
                        .skip(request.getSeriesOffset())
                        .limit(limit != null ? limit : Long.MAX_VALUE)
                        .collect(toList()))
                .total(dataSet.getData().size())
                .build();
    }

    /**
     * Finds, in the structure of the requested flow, the codelist (as an id-to-label map) of
     * the dimension or attribute whose id matches {@link CodesRequest#getConcept()}.
     *
     * @param connection the connection used to retrieve the flow's structure
     * @param request the concept-level request identifying the target component
     * @return non-null map of code id to code label for the matching component
     * @throws ResourceNotFoundException if no dimension or attribute matches the requested concept
     * @throws IOException if structure retrieval fails due to I/O issues
     */
    private <T> Search<T> cachedSearch(Object data, Supplier<Search<T>> factory) {
        return manager.searchIndexCache.computeIfAbsent(data, factory);
    }

    private List<SearchScoringProvider> scoringProviders() {
        return manager.getScoringProviders();
    }

    private static Map<String, String> loadComponent(Connection connection, CodesRequest request) throws IOException {
        Structure dsd =
                connection.getMeta(request.getDatabase(), request.getFlow()).getStructure();
        return Stream.concat(dsd.getDimensions().stream(), dsd.getAttributes().stream())
                .filter(component -> component.getId().equals(request.getConcept()))
                .map(Component::getCodes)
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Cannot find concept '" + request.getConcept() + "'"));
    }

    /**
     * Resolves the dimension requested by {@link AvailabilityRequest#getDimension()} to its
     * position in the structure, and checks that it is a wildcard in the key.
     *
     * @param structure the structure of the flow
     * @param key the normalized key constraint
     * @param dimension a dimension id, a zero-based index or an empty value for the first wildcard
     * @return the zero-based position of the resolved dimension
     * @throws ResourceNotFoundException if the dimension cannot be resolved
     * @throws IllegalArgumentException if the dimension is not a wildcard in the key
     */
    private static int resolveDimensionIndex(Structure structure, Key key, String dimension)
            throws ResourceNotFoundException, IllegalArgumentException {
        List<Dimension> dimensions = structure.getDimensions();
        if (dimension.equals(AvailabilityRequest.FIRST_WILDCARD_DIMENSION)) {
            for (int i = 0; i < dimensions.size(); i++) {
                if (isWildcard(key, i)) {
                    return i;
                }
            }
            throw new IllegalArgumentException("Cannot find a wildcard dimension in key '" + key + "'");
        }
        int result = indexOfDimension(dimensions, dimension);
        if (result == -1) {
            throw new ResourceNotFoundException("Cannot find dimension '" + dimension + "'");
        }
        if (!isWildcard(key, result)) {
            throw new IllegalArgumentException("Expecting dimension '"
                    + dimensions.get(result).getId() + "' to be a wildcard in key '" + key + "'");
        }
        return result;
    }

    private static int indexOfDimension(List<Dimension> dimensions, String dimension) {
        for (int i = 0; i < dimensions.size(); i++) {
            if (dimensions.get(i).getId().equals(dimension)) {
                return i;
            }
        }
        try {
            int result = Integer.parseInt(dimension);
            return result >= 0 && result < dimensions.size() ? result : -1;
        } catch (NumberFormatException ex) {
            return -1;
        }
    }

    private static boolean isWildcard(Key key, int index) {
        return Key.ALL.equals(key) || index >= key.size() || key.isWildcard(index);
    }

    /**
     * Returns a copy of the given dimension with its codelist's codes cleared, or the same
     * dimension unchanged when it has no codelist.
     *
     * @param dimension the dimension to strip codes from
     * @return the dimension without its codelist's codes
     */
    @MightBePromoted
    static Dimension removeCodes(Dimension dimension) {
        Codelist codelist = dimension.getCodelist();
        return codelist != null
                ? dimension.toBuilder()
                        .codelist(codelist.toBuilder().clearCodes().build())
                        .build()
                : dimension;
    }

    /**
     * Returns a copy of the given attribute with its codelist's codes cleared, or the same
     * attribute unchanged when it has no codelist.
     *
     * @param attribute the attribute to strip codes from
     * @return the attribute without its codelist's codes
     */
    @MightBePromoted
    static Attribute removeCodes(Attribute attribute) {
        Codelist codelist = attribute.getCodelist();
        return codelist != null
                ? attribute.toBuilder()
                        .codelist(codelist.toBuilder().clearCodes().build())
                        .build()
                : attribute;
    }
}
