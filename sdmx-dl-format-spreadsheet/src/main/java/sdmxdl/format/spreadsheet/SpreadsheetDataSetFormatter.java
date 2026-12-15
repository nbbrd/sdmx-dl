package sdmxdl.format.spreadsheet;

import ec.util.spreadsheet.Book;
import ec.util.spreadsheet.helpers.ArraySheet;
import java.io.IOException;
import java.io.OutputStream;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.text.NumberFormat;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Date;
import java.util.Locale;
import lombok.NonNull;
import sdmxdl.DataSet;
import sdmxdl.Obs;
import sdmxdl.Series;
import sdmxdl.format.csv.CsvUtil;

/**
 * Writes the same columns as the CSV export, with typed cells if the factory supports them.
 */
final class SpreadsheetDataSetFormatter {

    // https://support.microsoft.com/en-us/office/rename-a-worksheet-3f1f7148-ee83-404d-8ef0-9ff99fbad1f9
    private static final int MAX_SHEET_NAME_LENGTH = 31;

    private static final DateTimeFormatter PERIOD_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss", Locale.ROOT);

    private final Book.Factory factory;
    private final boolean typedPeriod;
    private final boolean typedValue;

    SpreadsheetDataSetFormatter(@NonNull Book.Factory factory) {
        this.factory = factory;
        this.typedPeriod = factory.isSupportedDataType(Date.class);
        this.typedValue = factory.isSupportedDataType(Double.class);
    }

    void format(@NonNull DataSet value, @NonNull OutputStream resource) throws IOException {
        Book book = toSheet(value.sortedByKey()).toBook();
        try {
            factory.store(resource, book);
        } catch (RuntimeException ex) {
            throw new IOException("Failed to write spreadsheet with " + factory.getName(), ex);
        }
    }

    private ArraySheet toSheet(DataSet dataSet) {
        ArraySheet.Builder result = ArraySheet.builder().name(getSheetName(dataSet));
        result.row(0, 0, "Series", "ObsAttributes", "ObsPeriod", "ObsValue");
        NumberFormat valueFormat = getValueFormat();
        int row = 1;
        for (Series series : dataSet.getData()) {
            String key = series.getKey().toString();
            for (Obs obs : series.getObs()) {
                result.row(
                        row++,
                        0,
                        key,
                        CsvUtil.DEFAULT_MAP_FORMATTER.formatAsString(obs.getMeta()),
                        toPeriodCell(obs.getPeriod().getStart()),
                        toValueCell(obs.getValue(), valueFormat));
            }
        }
        return result.build();
    }

    private Object toPeriodCell(LocalDateTime period) {
        return typedPeriod
                ? Date.from(period.atZone(ZoneId.systemDefault()).toInstant())
                : PERIOD_FORMAT.format(period);
    }

    private Object toValueCell(double value, NumberFormat valueFormat) {
        if (Double.isNaN(value)) return null;
        return typedValue ? value : valueFormat.format(value);
    }

    private static String getSheetName(DataSet dataSet) {
        String result = dataSet.getRef().getId().replaceAll("[\\[\\]:*?/\\\\]", "_");
        return result.length() > MAX_SHEET_NAME_LENGTH ? result.substring(0, MAX_SHEET_NAME_LENGTH) : result;
    }

    private static NumberFormat getValueFormat() {
        NumberFormat result = new DecimalFormat("", DecimalFormatSymbols.getInstance(Locale.ROOT));
        result.setGroupingUsed(false);
        return result;
    }
}
