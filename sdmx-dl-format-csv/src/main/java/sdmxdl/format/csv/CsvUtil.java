package sdmxdl.format.csv;

import java.io.IOException;
import java.util.Iterator;
import java.util.Map;
import nbbrd.design.MightBePromoted;
import nbbrd.io.function.IOFunction;
import nbbrd.io.picocsv.Picocsv;
import nbbrd.io.text.Formatter;
import nbbrd.picocsv.Csv;

@lombok.experimental.UtilityClass
public class CsvUtil {

    /**
     * Max number of chars per field, much larger than the picocsv default (4096) to support long values such as HTML
     * descriptions. Note that picocsv allocates a buffer of this size for each reader and writer.
     */
    public static final int MAX_CHARS_PER_FIELD = 1024 * 1024;

    public static final Csv.WriterOptions WRITER_OPTIONS = Csv.WriterOptions.DEFAULT.toBuilder()
            .maxCharsPerField(MAX_CHARS_PER_FIELD)
            .build();

    public static final Csv.ReaderOptions READER_OPTIONS = Csv.ReaderOptions.DEFAULT.toBuilder()
            .maxCharsPerField(MAX_CHARS_PER_FIELD)
            .build();

    public static final Formatter<Iterable<String>> DEFAULT_LIST_FORMATTER = fromIterable(Formatter.onString(), ',');

    public static final Formatter<Map<String, String>> DEFAULT_MAP_FORMATTER =
            CsvUtil.fromMap(Formatter.onString(), Formatter.onString(), ',', '=');

    public static <T> Formatter<Iterable<T>> fromIterable(Formatter<T> itemFormatter, char delimiter) {
        Picocsv.Formatter<Iterator<T>> formatter = elementsFormatter(itemFormatter)
                .format(Csv.Format.RFC4180.toBuilder().delimiter(delimiter).build())
                .build();
        return withLargeFieldsFallback(formatter, Iterable<T>::iterator);
    }

    public static <K, V> Formatter<Map<K, V>> fromMap(
            Formatter<K> keyFormatter, Formatter<V> valueFormatter, char listDelimiter, char entryDelimiter) {
        Picocsv.Formatter<Iterator<Map.Entry<K, V>>> formatter = mapEntriesFormatter(keyFormatter, valueFormatter)
                .format(Csv.Format.RFC4180.toBuilder()
                        .delimiter(entryDelimiter)
                        .separator(String.valueOf(listDelimiter))
                        .build())
                .build();
        return withLargeFieldsFallback(formatter, map -> map.entrySet().iterator());
    }

    // These formatters are called once per value, so the large (and eagerly allocated) buffer is only used on overflow
    private static <T, I> Formatter<T> withLargeFieldsFallback(
            Picocsv.Formatter<I> formatter, IOFunction<T, ? extends I> toIterator) {
        Formatter<T> small = formatter.compose(toIterator).asFormatter();
        Formatter<T> large = formatter.toBuilder()
                .options(WRITER_OPTIONS)
                .build()
                .compose(toIterator)
                .asFormatter();
        return value -> {
            CharSequence result = small.format(value);
            return result != null ? result : large.format(value);
        };
    }

    @MightBePromoted
    private static <T> Picocsv.Formatter.Builder<Iterator<T>> elementsFormatter(Formatter<T> element) {
        return Picocsv.Formatter.builder((iterator, csv) -> formatElements(csv, iterator, element));
    }

    private static <T> void formatElements(Csv.Writer csv, Iterator<T> iterator, Formatter<T> element)
            throws IOException {
        while (iterator.hasNext()) {
            csv.writeField(element.format(iterator.next()));
        }
    }

    @MightBePromoted
    private static <K, V> Picocsv.Formatter.Builder<Iterator<Map.Entry<K, V>>> mapEntriesFormatter(
            Formatter<K> key, Formatter<V> value) {
        return Picocsv.Formatter.builder((mapEntries, csv) -> formatMapEntries(csv, mapEntries, key, value));
    }

    private static <K, V> void formatMapEntries(
            Csv.Writer csv, Iterator<Map.Entry<K, V>> mapEntries, Formatter<K> key, Formatter<V> value)
            throws IOException {
        if (mapEntries.hasNext()) {
            Map.Entry<K, V> first = mapEntries.next();
            csv.writeField(key.format(first.getKey()));
            csv.writeField(value.format(first.getValue()));
            while (mapEntries.hasNext()) {
                csv.writeEndOfLine();
                Map.Entry<K, V> next = mapEntries.next();
                csv.writeField(key.format(next.getKey()));
                csv.writeField(value.format(next.getValue()));
            }
        }
    }
}
