package sdmxdl.format;

import static nbbrd.io.FileFormatter.*;
import static nbbrd.io.FileParser.*;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Path;
import java.util.function.UnaryOperator;
import lombok.NonNull;
import nbbrd.design.MightBePromoted;
import nbbrd.design.StaticFactoryMethod;
import nbbrd.io.FileFormatter;
import nbbrd.io.FileParser;
import sdmxdl.HasPersistence;
import sdmxdl.ext.FileFormat;
import sdmxdl.format.design.ServiceSupport;

@ServiceSupport
@lombok.Builder
public final class FileFormatSupport<T extends HasPersistence> implements FileFormat<T> {

    @lombok.NonNull @lombok.Builder.Default
    private final FileParser<T> parser = noOpParser();

    @lombok.NonNull @lombok.Builder.Default
    private final FileFormatter<T> formatter = noOpFormatter();

    @lombok.NonNull private final String mediaType;

    @lombok.NonNull private final String extension;

    @Override
    public @NonNull T parsePath(@NonNull Path source) throws IOException {
        return parser.parsePath(source);
    }

    @Override
    public @NonNull T parseStream(@NonNull InputStream resource) throws IOException {
        return parser.parseStream(resource);
    }

    @Override
    public void formatPath(@NonNull T value, @NonNull Path target) throws IOException {
        formatter.formatPath(value, target);
    }

    @Override
    public void formatStream(@NonNull T value, @NonNull OutputStream resource) throws IOException {
        formatter.formatStream(value, resource);
    }

    @Override
    public boolean isParsingSupported() {
        return (Object) parser != NO_OP_PARSER;
    }

    @Override
    public boolean isFormattingSupported() {
        return (Object) formatter != NO_OP_FORMATTER;
    }

    @Override
    public @NonNull String getMediaType() {
        return mediaType;
    }

    @Override
    public @NonNull String getFileExtension() {
        return extension;
    }

    public static @NonNull <T extends HasPersistence> Builder<T> builder(@NonNull Class<T> ignore) {
        return new Builder<T>();
    }

    @StaticFactoryMethod
    public static <T extends HasPersistence> @NonNull FileFormatSupport<T> wrap(@NonNull FileFormat<T> delegate) {
        return delegate instanceof FileFormatSupport
                ? (FileFormatSupport<T>) delegate
                : new FileFormatSupport<>(
                        delegate.isParsingSupported() ? onParsingStream(delegate::parseStream) : noOpParser(),
                        delegate.isFormattingSupported() ? onFormattingStream(delegate::formatStream) : noOpFormatter(),
                        delegate.getMediaType(),
                        delegate.getFileExtension());
    }

    @StaticFactoryMethod
    public static <T extends HasPersistence> @NonNull FileFormatSupport<T> gzip(
            @NonNull FileFormatSupport<T> delegate) {
        return new FileFormatSupport<>(
                decorateParser(delegate.parser, FileParser::onParsingGzip),
                decorateFormatter(delegate.formatter, FileFormatter::onFormattingGzip),
                "application/gzip",
                delegate.getFileExtension() + ".gz");
    }

    @StaticFactoryMethod
    public static <T extends HasPersistence> @NonNull FileFormatSupport<T> lock(
            @NonNull FileFormatSupport<T> delegate) {
        return new FileFormatSupport<>(
                decorateParser(delegate.parser, FileParser::onParsingLock),
                decorateFormatter(delegate.formatter, FileFormatter::onFormattingLock),
                delegate.getMediaType(),
                delegate.getFileExtension());
    }

    private static <T> FileParser<T> decorateParser(FileParser<T> parser, UnaryOperator<FileParser<T>> decorator) {
        return parser != NO_OP_PARSER ? decorator.apply(parser) : parser;
    }

    private static <T> FileFormatter<T> decorateFormatter(
            FileFormatter<T> formatter, UnaryOperator<FileFormatter<T>> decorator) {
        return formatter != NO_OP_FORMATTER ? decorator.apply(formatter) : formatter;
    }

    private static final FileParser<Object> NO_OP_PARSER = onParsingStream((resource) -> {
        throw new IOException("Cannot parse stream");
    });

    private static final FileFormatter<Object> NO_OP_FORMATTER = onFormattingStream((value, resource) -> {
        throw new IOException("Cannot format stream");
    });

    @SuppressWarnings("unchecked")
    @MightBePromoted
    private static <T> @NonNull FileParser<T> noOpParser() {
        return (FileParser<T>) NO_OP_PARSER;
    }

    @SuppressWarnings("unchecked")
    @MightBePromoted
    private static <T> @NonNull FileFormatter<T> noOpFormatter() {
        return (FileFormatter<T>) NO_OP_FORMATTER;
    }
}
