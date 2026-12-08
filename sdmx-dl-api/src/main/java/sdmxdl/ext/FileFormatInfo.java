package sdmxdl.ext;

import lombok.NonNull;
import nbbrd.design.StaticFactoryMethod;
import org.jspecify.annotations.Nullable;

/**
 * Describes a file format without being able to read or write values.
 * Useful to list formats that need some context, such as the data formats that need a structure.
 */
@lombok.Value
@lombok.Builder(toBuilder = true)
public class FileFormatInfo {

    /**
     * Media type without parameters (e.g. {@code text/csv}).
     */
    @NonNull String mediaType;

    @NonNull String fileExtension;

    boolean parsingSupported;

    boolean formattingSupported;

    /**
     * Short user-friendly description of the content (e.g. {@code One row per observation}), {@code null} if none.
     */
    @Nullable String description;

    @StaticFactoryMethod
    public static @NonNull FileFormatInfo of(@NonNull FileFormat<?> format) {
        return new FileFormatInfo(
                format.getMediaType(),
                format.getFileExtension(),
                format.isParsingSupported(),
                format.isFormattingSupported(),
                null);
    }
}
