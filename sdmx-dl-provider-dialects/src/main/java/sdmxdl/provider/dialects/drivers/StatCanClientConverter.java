package sdmxdl.provider.dialects.drivers;

import static java.util.Arrays.asList;
import static java.util.function.Function.identity;
import static java.util.regex.Pattern.compile;
import static java.util.stream.Collectors.toMap;
import static sdmxdl.DataSet.toDataSet;
import static sdmxdl.provider.SdmxFix.Category.CONTENT;
import static sdmxdl.provider.web.WebValidators.dataflowRefOf;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.*;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import nbbrd.io.FileParser;
import nbbrd.io.function.IOFunction;
import nbbrd.io.function.IOSupplier;
import sdmxdl.*;
import sdmxdl.format.DataCursor;
import sdmxdl.format.ObsParser;
import sdmxdl.format.xml.SdmxXmlStreams;
import sdmxdl.provider.SdmxFix;
import sdmxdl.provider.Validator;
import sdmxdl.provider.dialects.drivers.StatCanClientImpl.DataTable;

@lombok.experimental.UtilityClass
class StatCanClientConverter {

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
                                ? dataTable.getCubeTitleFr()
                                : dataTable.getCubeTitleEn())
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
                    .filter(StatCanClientConverter::isDataStructure)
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
                .sorted(Comparator.comparingInt(StatCanClientConverter::getRevisionNumber))
                .collect(Collectors.toList());
    }

    private static Stream<Series> parseData(
            ZipFile file, List<ZipEntry> dataEntries, Structure dsd, Consumer<String> onEvent) throws IOException {
        List<Series> result = new ArrayList<>();
        for (ZipEntry entry : dataEntries) {
            result.addAll(parseRevision(file, entry, dsd, onEvent));
        }
        return result.stream().collect(Collectors.groupingBy(Series::getKey)).values().stream()
                .map(StatCanClientConverter::combineObservationsByPeriod);
    }

    private static List<Series> parseRevision(ZipFile file, ZipEntry entry, Structure dsd, Consumer<String> onEvent) {
        try {
            return parseSeries(file, entry, dsd);
        } catch (IOException ex) {
            try {
                Optional<Structure> fixedDsd = fixPrefixedDimensions(dsd, getFirstSeriesAttributes(file, entry, dsd));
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
                : Optional.of(
                        dsd.toBuilder().clearDimensions().dimensions(dimensions).build());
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
