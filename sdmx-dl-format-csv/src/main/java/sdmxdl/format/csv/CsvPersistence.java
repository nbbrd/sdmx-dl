package sdmxdl.format.csv;

import static java.nio.charset.StandardCharsets.UTF_8;
import static java.util.Arrays.asList;
import static nbbrd.io.text.BaseProperty.keysOf;
import static sdmxdl.format.csv.SdmxCsvFieldWriter.*;
import static sdmxdl.format.csv.SdmxCsvFields.*;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.text.NumberFormat;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Map;
import lombok.NonNull;
import nbbrd.design.DirectImpl;
import nbbrd.io.text.BooleanProperty;
import nbbrd.io.text.Formatter;
import nbbrd.io.text.TextFormatter;
import nbbrd.service.ServiceProvider;
import sdmxdl.DataSet;
import sdmxdl.MetaSet;
import sdmxdl.ext.FileFormat;
import sdmxdl.ext.FileFormatInfo;
import sdmxdl.ext.Persistence;
import sdmxdl.format.FileFormatSupport;
import sdmxdl.format.PersistenceSupport;
import sdmxdl.format.design.PropertyDefinition;

/**
 * Writes data sets as SDMX-DL CSV.
 * Parsing is not supported because the current parser drops attributes and series without observations.
 */
@DirectImpl
@ServiceProvider
public final class CsvPersistence implements Persistence {

    @PropertyDefinition
    public static final BooleanProperty IGNORE_HEADER_PROPERTY =
            BooleanProperty.of("sdmxdl.persistence.csv.ignoreHeader", false);

    @lombok.experimental.Delegate
    private final PersistenceSupport persistence = PersistenceSupport.builder()
            .id("CSV")
            .rank(100)
            .dataFactory(CsvPersistence::createData)
            .formatInfo(
                    DataSet.class,
                    FileFormatInfo.builder()
                            .mediaType("text/csv")
                            .fileExtension(".csv")
                            .parsingSupported(false)
                            .formattingSupported(true)
                            .description("One row per observation, for spreadsheets")
                            .build())
            .properties(keysOf(IGNORE_HEADER_PROPERTY))
            .build();

    private static FileFormat<DataSet> createData(MetaSet meta, Map<String, String> properties) {
        return FileFormatSupport.builder(DataSet.class)
                .formatter(createDataFormatter(meta, properties).asFileFormatter(UTF_8))
                .mediaType("text/csv")
                .extension(".csv")
                .build();
    }

    /**
     * Gets the CSV text formatter for a data set, independently of its output encoding.
     *
     * @param meta the flow and structure of the data set
     * @param properties per-call properties, overriding system properties
     * @return a non-null formatter
     */
    public @NonNull TextFormatter<DataSet> getDataFormatter(
            @NonNull MetaSet meta, @NonNull Map<String, String> properties) {
        return createDataFormatter(meta, properties);
    }

    private static TextFormatter<DataSet> createDataFormatter(MetaSet meta, Map<String, String> properties) {
        boolean ignoreHeader = IGNORE_HEADER_PROPERTY.get(key -> {
            String value = properties.get(key);
            return value != null ? value : System.getProperty(key);
        });
        return getPicocsvFormatter(ignoreHeader)
                .getFormatter(meta.getStructure())
                .compose(DataSet::sortedByKey);
    }

    private static SdmxPicocsvFormatter getPicocsvFormatter(boolean ignoreHeader) {
        return SdmxPicocsvFormatter.builder()
                .ignoreHeader(ignoreHeader)
                .fields(asList(SERIESKEY, ATTRIBUTES, TIME_DIMENSION, OBS_VALUE))
                .customFactory(SERIESKEY, ignore -> onSeriesKey("Series"))
                .customFactory(
                        ATTRIBUTES, ignore -> onCompactObsAttributes("ObsAttributes", CsvUtil.DEFAULT_MAP_FORMATTER))
                .customFactory(TIME_DIMENSION, ignore -> onTimeDimension("ObsPeriod", getPeriodFormat()))
                .customFactory(OBS_VALUE, ignore -> onObsValue("ObsValue", getValueFormat()))
                .build();
    }

    private static Formatter<Number> getValueFormat() {
        NumberFormat result = new DecimalFormat("", DecimalFormatSymbols.getInstance(Locale.ROOT));
        result.setGroupingUsed(false);
        return Formatter.onNumberFormat(result);
    }

    private static Formatter<LocalDateTime> getPeriodFormat() {
        return Formatter.onDateTimeFormatter(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss", Locale.ROOT));
    }
}
