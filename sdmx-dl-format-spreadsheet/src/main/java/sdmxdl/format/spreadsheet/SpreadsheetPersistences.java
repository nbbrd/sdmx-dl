package sdmxdl.format.spreadsheet;

import ec.util.spreadsheet.Book;
import ec.util.spreadsheet.BookFactoryLoader;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BinaryOperator;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.NonNull;
import nbbrd.design.VisibleForTesting;
import nbbrd.io.FileFormatter;
import nbbrd.service.ServiceProvider;
import sdmxdl.DataSet;
import sdmxdl.ext.FileFormat;
import sdmxdl.ext.FileFormatInfo;
import sdmxdl.ext.Persistence;
import sdmxdl.format.FileFormatSupport;
import sdmxdl.format.PersistenceSupport;

/**
 * Writes data sets as spreadsheets, one persistence per file format available in spreadsheet4j.
 * The content is the same as the CSV export: one row per observation.
 */
@ServiceProvider(Persistence.Batch.class)
public final class SpreadsheetPersistences implements Persistence.Batch {

    @VisibleForTesting
    static final int RANK = 50;

    @Override
    public @NonNull Stream<Persistence> getProviders() {
        return getStorableFactoriesByMediaType(BookFactoryLoader.load()).entrySet().stream()
                .map(entry -> create(entry.getKey(), entry.getValue()));
    }

    // keeps the best factory of each media type since several of them may handle the same format
    private static Map<String, Book.Factory> getStorableFactoriesByMediaType(List<Book.Factory> factories) {
        return factories.stream()
                .filter(Book.Factory::canStore)
                .sorted(Comparator.comparingInt(Book.Factory::getRank).reversed())
                .flatMap(factory -> factory.getExtensionsByMediaType().entrySet().stream()
                        .filter(entry -> !entry.getValue().isEmpty())
                        .map(entry -> new FactoryEntry(entry.getKey(), factory)))
                .collect(Collectors.toMap(
                        FactoryEntry::getMediaType, FactoryEntry::getFactory, first(), LinkedHashMap::new));
    }

    @VisibleForTesting
    static Persistence create(String mediaType, Book.Factory factory) {
        String extension = factory.getExtensionsByMediaType().get(mediaType).get(0);
        return PersistenceSupport.builder()
                .id(getPersistenceId(mediaType, extension))
                .rank(RANK)
                .dataSetFactory((meta, properties) -> createDataSet(factory, mediaType, extension))
                .dataSetFormatInfo(FileFormatInfo.builder()
                        .mediaType(mediaType)
                        .fileExtension(extension)
                        .parsingSupported(false)
                        .formattingSupported(true)
                        .description("One row per observation, as " + factory.getName())
                        .build())
                .build();
    }

    @VisibleForTesting
    static String getPersistenceId(String mediaType, String extension) {
        // avoids a clash with the XML persistence of web sources
        if (mediaType.equals("application/xml")) return "XMLSS";
        return extension
                .replaceFirst("^\\.", "")
                .replaceAll("[^A-Za-z0-9]", "_")
                .toUpperCase(Locale.ROOT);
    }

    private static FileFormat<DataSet> createDataSet(Book.Factory factory, String mediaType, String extension) {
        SpreadsheetDataSetFormatter formatter = new SpreadsheetDataSetFormatter(factory);
        return FileFormatSupport.builder(DataSet.class)
                .formatter(FileFormatter.onFormattingStream(formatter::format))
                .mediaType(mediaType)
                .extension(extension)
                .build();
    }

    private static <T> BinaryOperator<T> first() {
        return (first, ignore) -> first;
    }

    @lombok.Value
    private static class FactoryEntry {
        String mediaType;
        Book.Factory factory;
    }
}
