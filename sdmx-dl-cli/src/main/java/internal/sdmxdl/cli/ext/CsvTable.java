package internal.sdmxdl.cli.ext;

import java.io.IOException;
import java.util.Iterator;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Stream;
import nbbrd.console.picocli.csv.CsvOutput;
import nbbrd.io.function.IOConsumer;
import nbbrd.io.text.Formatter;
import nbbrd.picocsv.Csv;
import sdmxdl.format.csv.CsvUtil;

@lombok.Value
@lombok.Builder
public class CsvTable<T> {

    @lombok.Singular
    List<CsvColumn<T>> columns;

    public static <T> Builder<T> builderOf(Class<T> type) {
        return builder();
    }

    public static class Builder<T> {

        public Builder<T> columnOf(String name, Function<? super T, ? extends CharSequence> extractor) {
            return column(new CsvColumn<>(name, extractor::apply));
        }

        public <C> Builder<T> columnOf(
                String name, Function<? super T, ? extends C> extractor, Formatter<C> formatter) {
            return column(new CsvColumn<>(name, formatter.compose(extractor)));
        }
    }

    public void write(CsvOutput csv, Stream<T> rows) throws IOException {
        write(csv, rows.iterator());
    }

    public void write(CsvOutput csv, Iterable<T> rows) throws IOException {
        write(csv, rows.iterator());
    }

    public void write(CsvOutput csv, Iterator<T> rows) throws IOException {
        write(csv, this::writeNames, w -> {
            while (rows.hasNext()) {
                writeValues(w, rows.next());
            }
        });
    }

    private void writeNames(Csv.Writer writer) throws IOException {
        for (CsvColumn<T> column : columns) {
            column.writeName(writer);
        }
        writer.writeEndOfLine();
    }

    private void writeValues(Csv.Writer writer, T row) throws IOException {
        for (CsvColumn<T> column : columns) {
            column.writeValue(writer, row);
        }
        writer.writeEndOfLine();
    }

    public static void write(CsvOutput csv, IOConsumer<Csv.Writer> head, IOConsumer<Csv.Writer> body)
            throws IOException {
        try (Csv.Writer w = Csv.Writer.of(
                csv.toFormat(), CsvUtil.WRITER_OPTIONS, csv.newCharWriter(), Csv.DEFAULT_CHAR_BUFFER_SIZE)) {
            if (!csv.isAppending()) head.acceptWithIO(w);
            body.acceptWithIO(w);
        }
    }
}
