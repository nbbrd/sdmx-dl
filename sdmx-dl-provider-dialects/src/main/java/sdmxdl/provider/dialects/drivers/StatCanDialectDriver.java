package sdmxdl.provider.dialects.drivers;

import static java.util.Arrays.asList;
import static java.util.function.Function.identity;
import static java.util.regex.Pattern.compile;
import static java.util.stream.Collectors.toMap;
import static sdmxdl.Confidentiality.PUBLIC;
import static sdmxdl.DataSet.toDataSet;
import static sdmxdl.provider.SdmxFix.Category.CONTENT;
import static sdmxdl.provider.web.DriverProperties.CACHE_DATA_TTL_PROPERTY;
import static sdmxdl.provider.web.DriverProperties.CACHE_META_TTL_PROPERTY;
import static sdmxdl.provider.web.WebValidators.dataflowRefOf;

import com.google.gson.*;
import java.io.*;
import java.lang.reflect.Type;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.*;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import lombok.NonNull;
import nbbrd.design.DirectImpl;
import nbbrd.design.NonNegative;
import nbbrd.design.VisibleForTesting;
import nbbrd.io.FileParser;
import nbbrd.io.function.IOFunction;
import nbbrd.io.function.IOSupplier;
import nbbrd.io.http.*;
import nbbrd.io.http.ext.ThrowingStatusException;
import nbbrd.io.net.MediaType;
import nbbrd.io.text.BaseProperty;
import nbbrd.service.ServiceProvider;
import org.jspecify.annotations.Nullable;
import sdmxdl.*;
import sdmxdl.EventListener;
import sdmxdl.ext.Cache;
import sdmxdl.format.DataCursor;
import sdmxdl.format.ObsParser;
import sdmxdl.format.xml.SdmxXmlStreams;
import sdmxdl.provider.*;
import sdmxdl.provider.caching.DiskCachingSupport;
import sdmxdl.provider.ri.http.HttpFactory;
import sdmxdl.provider.ri.http.HttpManager;
import sdmxdl.provider.web.ConnectionFactory;
import sdmxdl.provider.web.DriverSupport;
import sdmxdl.web.HttpStatusException;
import sdmxdl.web.WebSource;
import sdmxdl.web.spi.Driver;
import sdmxdl.web.spi.WebContext;

@DirectImpl
@ServiceProvider
public final class StatCanDialectDriver implements Driver {

    private static final String DIALECTS_STATCAN = "DIALECTS_STATCAN";

    @lombok.experimental.Delegate
    private final DriverSupport support = DriverSupport.builder()
            .id(DIALECTS_STATCAN)
            .rank(NATIVE_DRIVER_RANK)
            .connector(new StatCanConnectionFactory())
            .source(WebSource.builder()
                    .id("STATCAN")
                    .name("en", "Statistics Canada")
                    .name("fr", "Statistique Canada")
                    .driver(DIALECTS_STATCAN)
                    .confidentiality(PUBLIC)
                    .iconOf("sdmx-dl:icon/STATCAN")
                    .endpointOf("https://www150.statcan.gc.ca/t1/wds/rest")
                    .websiteOf("https://www150.statcan.gc.ca/n1/en/type/data?MM=1")
                    .propertyOf(
                            CACHE_DATA_TTL_PROPERTY,
                            Long.toString(Duration.ofHours(1).toMillis()))
                    .monitorOf("upptime:/nbbrd/sdmx-upptime/STATCAN")
                    .monitorWebsiteOf("https://nbbrd.github.io/sdmx-upptime/history/statcan")
                    .build())
            .build();

    private static final class StatCanConnectionFactory implements ConnectionFactory {

        public final HttpFactory httpFactory = HttpManager.getHttpFactory();

        @Override
        public @NonNull List<BaseProperty> getConnectionProperties() {
            return PropertiesSupport.merge(
                    httpFactory.getHttpClientProperties(), CACHE_META_TTL_PROPERTY, CACHE_DATA_TTL_PROPERTY);
        }

        @Override
        public @NonNull Connection connect(
                @NonNull WebSource source, @NonNull Languages languages, @NonNull WebContext context)
                throws IOException {
            StatCanClient client = new DefaultStatCanClient(
                    HasMarker.of(source),
                    source.getEndpoint(),
                    languages,
                    httpFactory.createHttpClient(source, context),
                    context.getEventListener(source));

            StatCanClient cachedClient = CachedStatCanClient.of(
                    client,
                    context.getDriverCache(source),
                    CACHE_META_TTL_PROPERTY.get(source.getProperties()),
                    CACHE_DATA_TTL_PROPERTY.get(source.getProperties()),
                    source,
                    languages);

            return new StatCanConnection(cachedClient);
        }
    }

    @lombok.AllArgsConstructor
    private static final class StatCanConnection implements Connection {

        @lombok.NonNull private final StatCanClient client;

        @Override
        public @NonNull Collection<Database> getDatabases() throws IOException {
            return Collections.emptyList();
        }

        @Override
        public @NonNull Collection<Flow> getFlows(@NonNull DatabaseRef database) throws IOException {
            return client.getFlows();
        }

        @Override
        public @NonNull MetaSet getMeta(@NonNull DatabaseRef database, @NonNull FlowRef flowRef)
                throws IOException, IllegalArgumentException {
            Converter.DATAFLOW_REF_VALIDATOR.checkValidity(flowRef);
            Flow flow = ConnectionSupport.getFlowFromFlows(database, flowRef, this, client);

            int productId = Converter.fromDataflowRef(flowRef);
            StructureRef dsdRef = Converter.toDataStructureRef(productId);
            Structure structure = client.getStructAndData(productId)
                    .getStructure(dsdRef)
                    .orElseThrow(() -> CommonSdmxExceptions.missingStructure(client, dsdRef));

            return MetaSet.builder().flow(flow).structure(structure).build();
        }

        private DataSet getDataSet(DatabaseRef database, FlowRef ref) throws IOException {
            Converter.DATAFLOW_REF_VALIDATOR.checkValidity(ref);
            ConnectionSupport.getFlowFromFlows(database, ref, this, client);

            int productId = Converter.fromDataflowRef(ref);
            return client.getStructAndData(productId)
                    .getDataSet(ref)
                    .orElseThrow(() -> new IOException("STATCAN provides no SDMX data for table " + productId
                            + ": its archive only contains the data structure"));
        }

        @Override
        public @NonNull DataSet getData(@NonNull DatabaseRef database, @NonNull FlowRef flowRef, @NonNull Query query)
                throws IOException {
            return getDataSet(database, flowRef).getData(query);
        }

        @Override
        public @NonNull Stream<Series> getDataStream(
                @NonNull DatabaseRef database, @NonNull FlowRef flowRef, @NonNull Query query) throws IOException {
            return getDataSet(database, flowRef).getDataStream(query);
        }

        @Override
        public @NonNull Collection<String> getAvailableDimensionCodes(
                @NonNull DatabaseRef database,
                @NonNull FlowRef flowRef,
                @NonNull Key constraints,
                @NonNegative int dimensionIndex)
                throws IOException, IllegalArgumentException {
            return ConnectionSupport.getAvailableDimensionCodes(this, database, flowRef, constraints, dimensionIndex);
        }

        @Override
        public @NonNull Set<Feature> getSupportedFeatures() {
            return EnumSet.allOf(Feature.class);
        }

        @Override
        public @NonNull Optional<URI> testConnection() throws IOException {
            return Optional.of(client.ping());
        }

        @Override
        public void close() {}
    }

    @VisibleForTesting
    interface StatCanClient extends HasMarker {

        @NonNull List<Flow> getFlows() throws IOException;

        @NonNull DataRepository getStructAndData(int productId) throws IOException;

        @NonNull URI ping() throws IOException;
    }

    @VisibleForTesting
    @lombok.AllArgsConstructor
    static class DefaultStatCanClient implements StatCanClient {

        @lombok.Getter
        private final Marker marker;

        private final URI endpoint;
        private final Languages langs;
        private final HttpClient client;
        private final @Nullable EventListener onEvent;

        @Override
        public @NonNull List<Flow> getFlows() throws IOException {
            return Stream.of(getAllCubesListLite())
                    .map(dataTable -> Converter.toDataFlow(dataTable, langs))
                    .collect(Collectors.toList());
        }

        @Override
        public @NonNull DataRepository getStructAndData(int productId) throws IOException {
            FullTableDownloadSDMX ref = getFullTableDownloadSDMX(productId);
            if (!FullTableDownloadSDMX.SUCCESS.equals(ref.getStatus())) {
                throw new IOException(
                        "Failed to get the SDMX archive of table " + productId + ": status '" + ref.getStatus() + "'");
            }
            File downloaded = getFullTableDownloadSDMX(ref);
            try {
                return Converter.toSdmxRepository(downloaded, productId, langs, this::reportEvent);
            } finally {
                Files.deleteIfExists(downloaded.toPath());
            }
        }

        private void reportEvent(String message) {
            if (onEvent != null) {
                onEvent.accept(marker.toString(), message);
            }
        }

        @Override
        public @NonNull URI ping() throws IOException {
            HttpRequest request = HttpRequest.builder()
                    .query(UriQueryBuilder.of(endpoint)
                            .path("getAllCubesListLite")
                            .build())
                    .headers(HttpHeaders.builder().mediaType(JSON_TYPE).build())
                    .build();

            try (HttpResponse ignore = client.send(request)) {
                return request.getQuery();
            } catch (ThrowingStatusException ex) {
                throw new HttpStatusException(ex.getResponseCode(), request.getQuery(), ex);
            }
        }

        private DataTable[] getAllCubesListLite() throws IOException {
            HttpRequest request = HttpRequest.builder()
                    .query(UriQueryBuilder.of(endpoint)
                            .path("getAllCubesListLite")
                            .build())
                    .headers(HttpHeaders.builder().mediaType(JSON_TYPE).build())
                    .build();

            try (HttpResponse response = client.send(request)) {
                try (Reader reader = response.getBodyAsReader()) {
                    return DataTable.parseAll(reader);
                }
            }
        }

        private FullTableDownloadSDMX getFullTableDownloadSDMX(int productId) throws IOException {
            HttpRequest request = HttpRequest.builder()
                    .query(UriQueryBuilder.of(endpoint)
                            .path("getFullTableDownloadSDMX")
                            .path(String.valueOf(productId))
                            .build())
                    .headers(HttpHeaders.builder().mediaType(JSON_TYPE).build())
                    .build();

            try (HttpResponse response = client.send(request)) {
                try (Reader reader = response.getBodyAsReader()) {
                    return FullTableDownloadSDMX.parseJson(reader);
                }
            }
        }

        private File getFullTableDownloadSDMX(FullTableDownloadSDMX ref) throws IOException {
            HttpRequest request = HttpRequest.builder()
                    .query(ref.getObject())
                    .headers(HttpHeaders.builder().mediaType(ZIP_TYPE).build())
                    .build();

            try (HttpResponse response = client.send(request)) {
                try (InputStream stream = response.getBody()) {
                    Path result = Files.createTempFile("fullTable", ".zip");
                    try {
                        Files.copy(stream, result, StandardCopyOption.REPLACE_EXISTING);
                    } catch (IOException ex) {
                        Files.deleteIfExists(result);
                        throw ex;
                    }
                    return result.toFile();
                }
            } catch (ThrowingStatusException ex) {
                throw new HttpStatusException(ex.getResponseCode(), request.getQuery(), ex);
            }
        }
    }

    @VisibleForTesting
    @lombok.AllArgsConstructor
    static class CachedStatCanClient implements StatCanClient {

        static @NonNull CachedStatCanClient of(
                @NonNull StatCanClient client,
                @NonNull Cache<DataRepository> cache,
                long metaTtlInMillis,
                long dataTtlInMillis,
                @NonNull WebSource source,
                @NonNull Languages languages) {
            return new CachedStatCanClient(
                    client,
                    cache,
                    getBase(source, languages),
                    Duration.ofMillis(metaTtlInMillis),
                    Duration.ofMillis(dataTtlInMillis));
        }

        private static URI getBase(WebSource source, Languages languages) {
            return TypedId.resolveURI(URI.create("cache:statcan"), TypedId.getUniqueID(source), languages.toString());
        }

        @lombok.NonNull private final StatCanClient delegate;

        @lombok.NonNull private final Cache<DataRepository> cache;

        @lombok.NonNull private final URI base;

        @lombok.NonNull private final Duration metaTtl;

        @lombok.NonNull private final Duration dataTtl;

        @lombok.Getter(lazy = true)
        private final TypedId<List<Flow>> idOfFlows = initIdOfFlows(base);

        @lombok.Getter(lazy = true)
        private final TypedId<DataRepository> idOfRepo = initIdOfRepo(base);

        private static TypedId<List<Flow>> initIdOfFlows(URI base) {
            return TypedId.of(
                            base,
                            DataRepository::getFlows,
                            flows -> DataRepository.builder().flows(flows).build())
                    .with("flows");
        }

        private static TypedId<DataRepository> initIdOfRepo(URI base) {
            return TypedId.of(base, identity(), identity())
                    .with(DiskCachingSupport.DISK_ONLY_KEY_SEGMENT)
                    .with("structAndData");
        }

        @Override
        public @NonNull Marker getMarker() {
            return delegate.getMarker();
        }

        @Override
        public @NonNull List<Flow> getFlows() throws IOException {
            return getIdOfFlows().load(cache, delegate::getFlows, o -> metaTtl);
        }

        @Override
        public @NonNull DataRepository getStructAndData(int productId) throws IOException {
            return isDataCacheEnabled()
                    ? getIdOfRepo()
                            .with(productId)
                            .load(cache, () -> delegate.getStructAndData(productId), o -> dataTtl)
                    : delegate.getStructAndData(productId);
        }

        private boolean isDataCacheEnabled() {
            return !dataTtl.isZero() && !dataTtl.isNegative();
        }

        @Override
        public @NonNull URI ping() throws IOException {
            return delegate.ping();
        }
    }

    @VisibleForTesting
    @lombok.Value
    static class DataTable {

        int productId;
        String cubeTitleEn;
        String cubeTitleFr;

        static @NonNull DataTable[] parseAll(@NonNull Reader reader) {
            return GSON.fromJson(reader, DataTable[].class);
        }

        private static final Gson GSON = new GsonBuilder()
                .registerTypeAdapter(DataTable.class, (JsonDeserializer<DataTable>) DataTable::deserialize)
                .create();

        private static DataTable deserialize(JsonElement json, Type typeOfT, JsonDeserializationContext context) {
            JsonObject x = json.getAsJsonObject();
            return new DataTable(
                    x.get("productId").getAsInt(),
                    x.get("cubeTitleEn").getAsString(),
                    x.get("cubeTitleFr").getAsString());
        }
    }

    @VisibleForTesting
    @lombok.Value
    static class FullTableDownloadSDMX {

        static final String SUCCESS = "SUCCESS";

        String status;
        URI object;

        public static @NonNull FullTableDownloadSDMX parseJson(@NonNull Reader reader) {
            return GSON.fromJson(reader, FullTableDownloadSDMX.class);
        }

        private static final Gson GSON = new GsonBuilder()
                .registerTypeAdapter(FullTableDownloadSDMX.class, (JsonDeserializer<FullTableDownloadSDMX>)
                        FullTableDownloadSDMX::deserialize)
                .create();

        private static FullTableDownloadSDMX deserialize(
                JsonElement json, Type typeOfT, JsonDeserializationContext context) {
            JsonObject x = json.getAsJsonObject();
            return new FullTableDownloadSDMX(
                    x.get("status").getAsString(), URI.create(x.get("object").getAsString()));
        }
    }

    @VisibleForTesting
    @lombok.experimental.UtilityClass
    static class Converter {

        private void requireArgument(boolean condition, String message) throws IllegalArgumentException {
            if (!condition) {
                throw new IllegalArgumentException(message);
            }
        }

        private int checkProductId(int productId) throws IllegalArgumentException {
            requireArgument(productId >= 0, "Product ID must be positive");
            return productId;
        }

        static final String AGENCY = "StatCan";
        static final String FLOW_PREFIX = "DF_";
        static final String STRUCT_PREFIX = "Data_Structure_";
        static final String VERSION = "1.0";

        static final Validator<FlowRef> DATAFLOW_REF_VALIDATOR =
                dataflowRefOf(compile("StatCan|all"), compile("DF_\\d+"), compile("1\\.0|latest"));

        static FlowRef toDataflowRef(int productId) throws IllegalArgumentException {
            return FlowRef.of(AGENCY, FLOW_PREFIX + checkProductId(productId), VERSION);
        }

        static int fromDataflowRef(FlowRef ref) throws IllegalArgumentException {
            DATAFLOW_REF_VALIDATOR.checkValidity(ref);

            return checkProductId(Integer.parseInt(ref.getId().substring(FLOW_PREFIX.length())));
        }

        static StructureRef toDataStructureRef(int productId) throws IllegalArgumentException {
            return StructureRef.of(AGENCY, STRUCT_PREFIX + checkProductId(productId), VERSION);
        }

        static Flow toDataFlow(DataTable dataTable, Languages langs) {
            return Flow.builder()
                    .ref(toDataflowRef(dataTable.getProductId()))
                    .structureRef(toDataStructureRef(dataTable.getProductId()))
                    .name(
                            "fr".equals(langs.lookupTag(asList("en", "fr")))
                                    ? dataTable.cubeTitleFr
                                    : dataTable.cubeTitleEn)
                    .build();
        }

        static DataRepository toSdmxRepository(File fullTable, int productId, Languages langs, Consumer<String> onEvent)
                throws IOException {
            try (ZipFile zipFile = new ZipFile(fullTable)) {

                Structure dsd = parseStruct(zipFile, langs);
                List<ZipEntry> dataEntries = getDataEntries(zipFile);

                DataRepository.Builder result = DataRepository.builder().structure(dsd);
                if (!dataEntries.isEmpty()) {
                    result.dataSet(parseData(zipFile, dataEntries, dsd, onEvent)
                            .collect(toDataSet(toDataflowRef(productId), Query.ALL)));
                }
                return result.build();
            }
        }

        private static Structure parseStruct(ZipFile file, Languages langs) throws IOException {
            FileParser<List<Structure>> parser = SdmxXmlStreams.struct21(langs);

            try {
                return file.stream()
                        .filter(Converter::isDataStructure)
                        .map(entry -> asSource(file, entry))
                        .map(IOFunction.unchecked(parser::parseStream))
                        .flatMap(List::stream)
                        .findFirst()
                        .orElseThrow(() -> new IOException("Missing data structure"));
            } catch (UncheckedIOException ex) {
                throw ex.getCause();
            }
        }

        private static List<ZipEntry> getDataEntries(ZipFile file) {
            return file.stream()
                    .filter(entry -> !isDataStructure(entry))
                    .sorted(Comparator.comparingInt(Converter::getRevisionNumber))
                    .collect(Collectors.toList());
        }

        private static Stream<Series> parseData(
                ZipFile file, List<ZipEntry> dataEntries, Structure dsd, Consumer<String> onEvent) throws IOException {
            List<Series> result = new ArrayList<>();
            for (ZipEntry entry : dataEntries) {
                result.addAll(parseRevision(file, entry, dsd, onEvent));
            }
            return result.stream().collect(Collectors.groupingBy(Series::getKey)).values().stream()
                    .map(Converter::combineObservationsByPeriod);
        }

        private static List<Series> parseRevision(
                ZipFile file, ZipEntry entry, Structure dsd, Consumer<String> onEvent) {
            try {
                return parseSeries(file, entry, dsd);
            } catch (IOException ex) {
                try {
                    Optional<Structure> fixedDsd =
                            fixPrefixedDimensions(dsd, getFirstSeriesAttributes(file, entry, dsd));
                    if (fixedDsd.isPresent()) {
                        return parseSeries(file, entry, fixedDsd.get());
                    }
                } catch (IOException retryEx) {
                    ex.addSuppressed(retryEx);
                }
                onEvent.accept("Skipping unreadable revision '" + entry.getName() + "': " + ex.getMessage());
                return Collections.emptyList();
            }
        }

        private static List<Series> parseSeries(ZipFile file, ZipEntry entry, Structure dsd) throws IOException {
            FileParser<Stream<Series>> parser =
                    SdmxXmlStreams.compactData21(dsd, ObsParser::newDefault).andThen(DataCursor::asCloseableStream);

            try (Stream<Series> series = parser.parseStream(asSource(file, entry))) {
                return series.collect(Collectors.toList());
            } catch (UncheckedIOException ex) {
                throw ex.getCause();
            }
        }

        private static Map<String, String> getFirstSeriesAttributes(ZipFile file, ZipEntry entry, Structure dsd)
                throws IOException {
            try (DataCursor cursor =
                    SdmxXmlStreams.compactData21(dsd, ObsParser::newDefault).parseStream(asSource(file, entry))) {
                return cursor.nextSeries() ? cursor.getSeriesAttributes() : Collections.emptyMap();
            }
        }

        static final String DIMENSION_PREFIX = "CON_";

        @SdmxFix(
                id = 1,
                category = CONTENT,
                cause =
                        "Some revision files prefix a dimension id with 'CON_' (December 2026: revisions 59 and 60 of table 16100044)")
        static Optional<Structure> fixPrefixedDimensions(Structure dsd, Map<String, String> seriesAttributes) {
            List<Dimension> dimensions = dsd.getDimensions().stream()
                    .map(dimension -> seriesAttributes.containsKey(DIMENSION_PREFIX + dimension.getId())
                            ? dimension.toBuilder()
                                    .id(DIMENSION_PREFIX + dimension.getId())
                                    .build()
                            : dimension)
                    .collect(Collectors.toList());
            return dimensions.equals(dsd.getDimensions())
                    ? Optional.empty()
                    : Optional.of(dsd.toBuilder()
                            .clearDimensions()
                            .dimensions(dimensions)
                            .build());
        }

        private static int getRevisionNumber(ZipEntry entry) {
            String name = entry.getName();
            return Integer.parseInt(name.substring(name.indexOf('_') + 1, name.indexOf('.')));
        }

        private static Series combineObservationsByPeriod(List<Series> list) {
            Map<TimeInterval, Obs> result = list.stream()
                    .flatMap(series -> series.getObs().stream())
                    .collect(toMap(Obs::getPeriod, identity(), (ignore, latest) -> latest, LinkedHashMap::new));
            return list.get(0).toBuilder().clearObs().obs(result.values()).build();
        }

        private static boolean isDataStructure(ZipEntry entry) {
            return entry.getName().endsWith("_Structure.xml");
        }

        private static IOSupplier<? extends InputStream> asSource(ZipFile file, ZipEntry entry) {
            return () -> file.getInputStream(entry);
        }
    }

    static final MediaType JSON_TYPE =
            MediaType.builder().type("application").subtype("json").build();

    static final MediaType ZIP_TYPE =
            MediaType.builder().type("application").subtype("zip").build();
}
