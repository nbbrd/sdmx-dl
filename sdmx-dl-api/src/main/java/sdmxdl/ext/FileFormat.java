package sdmxdl.ext;

import internal.sdmxdl.NoOpFileFormat;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Path;
import lombok.NonNull;
import nbbrd.design.StaticFactoryMethod;
import nbbrd.design.ThreadSafe;
import sdmxdl.HasPersistence;

/**
 * Reads and/or writes a persistable type in a specific format.
 * <p>
 * A format might support only one direction (for example, an export format that only writes);
 * the unsupported operations then throw an {@link IOException}.
 *
 * @param <T> the persistable type
 */
@ThreadSafe
public interface FileFormat<T extends HasPersistence> {

    @NonNull T parsePath(@NonNull Path source) throws IOException;

    @NonNull T parseStream(@NonNull InputStream resource) throws IOException;

    void formatPath(@NonNull T value, @NonNull Path target) throws IOException;

    void formatStream(@NonNull T value, @NonNull OutputStream resource) throws IOException;

    /**
     * Tells whether this format can read values ({@link #parsePath(Path)}, {@link #parseStream(InputStream)}).
     *
     * @return true if parsing is supported
     */
    boolean isParsingSupported();

    /**
     * Tells whether this format can write values ({@link #formatPath(HasPersistence, Path)}, {@link #formatStream(HasPersistence, OutputStream)}).
     *
     * @return true if formatting is supported
     */
    boolean isFormattingSupported();

    /**
     * Gets the media type of this format, without parameters (e.g. {@code text/csv}).
     *
     * @return a non-null media type
     */
    @NonNull String getMediaType();

    @NonNull String getFileExtension();

    @StaticFactoryMethod
    static <T extends HasPersistence> @NonNull FileFormat<T> noOp() {
        return new NoOpFileFormat<>();
    }
}
