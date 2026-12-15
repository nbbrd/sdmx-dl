package sdmxdl.ext;

import internal.sdmxdl.NoOpPersistence;
import java.util.Collection;
import java.util.Map;
import java.util.stream.Stream;
import lombok.NonNull;
import nbbrd.design.StaticFactoryMethod;
import nbbrd.design.ThreadSafe;
import nbbrd.service.Quantifier;
import nbbrd.service.ServiceDefinition;
import nbbrd.service.ServiceId;
import nbbrd.service.ServiceSorter;
import org.jspecify.annotations.Nullable;
import sdmxdl.DataRepository;
import sdmxdl.DataSet;
import sdmxdl.MetaSet;
import sdmxdl.web.MonitorReports;
import sdmxdl.web.WebSources;

/**
 * Provides the formats of the persistable types, one pair of methods per type.
 * A format info describes a format without requiring a structure: it is {@code null} if the type is unsupported,
 * otherwise the type supports parsing or formatting and the info must match the corresponding format,
 * independently of the structure and properties supplied when creating it.
 */
@ServiceDefinition(
        quantifier = Quantifier.MULTIPLE,
        loaderName = "internal.{{canonicalName}}Loader",
        batchType = Persistence.Batch.class)
@ThreadSafe
public interface Persistence {

    @ServiceId(pattern = ServiceId.SCREAMING_SNAKE_CASE)
    @NonNull String getPersistenceId();

    @ServiceSorter(reverse = true)
    int getPersistenceRank();

    /**
     * Describes the format of data repositories.
     *
     * @return the info if data repositories are supported, {@code null} otherwise
     */
    default @Nullable FileFormatInfo getDataRepositoryFormatInfoOrNull() {
        return null;
    }

    /**
     * Gets the format of data repositories.
     *
     * @param properties per-call properties, overriding the system properties
     * @return a non-null format, {@link FileFormat#noOp()} if data repositories are not supported
     */
    default @NonNull FileFormat<DataRepository> getDataRepositoryFormat(@NonNull Map<String, String> properties) {
        return FileFormat.noOp();
    }

    /**
     * Describes the format of monitor reports.
     *
     * @return the info if monitor reports are supported, {@code null} otherwise
     */
    default @Nullable FileFormatInfo getMonitorReportsFormatInfoOrNull() {
        return null;
    }

    /**
     * Gets the format of monitor reports.
     *
     * @param properties per-call properties, overriding the system properties
     * @return a non-null format, {@link FileFormat#noOp()} if monitor reports are not supported
     */
    default @NonNull FileFormat<MonitorReports> getMonitorReportsFormat(@NonNull Map<String, String> properties) {
        return FileFormat.noOp();
    }

    /**
     * Describes the format of web sources.
     *
     * @return the info if web sources are supported, {@code null} otherwise
     */
    default @Nullable FileFormatInfo getWebSourcesFormatInfoOrNull() {
        return null;
    }

    /**
     * Gets the format of web sources.
     *
     * @param properties per-call properties, overriding the system properties
     * @return a non-null format, {@link FileFormat#noOp()} if web sources are not supported
     */
    default @NonNull FileFormat<WebSources> getWebSourcesFormat(@NonNull Map<String, String> properties) {
        return FileFormat.noOp();
    }

    /**
     * Describes the format returned by {@link #getDataSetFormat(MetaSet, Map)}.
     *
     * @return the info if data sets are supported, {@code null} otherwise
     */
    default @Nullable FileFormatInfo getDataSetFormatInfoOrNull() {
        return null;
    }

    /**
     * Gets the format of the data sets that follow a structure.
     * As in SDMX, the structure is kept apart from the data and is needed by some formats in both directions.
     *
     * @param meta       the flow and the structure of the data sets
     * @param properties per-call properties, overriding the system properties
     * @return a non-null format, {@link FileFormat#noOp()} if data sets are not supported
     */
    default @NonNull FileFormat<DataSet> getDataSetFormat(
            @NonNull MetaSet meta, @NonNull Map<String, String> properties) {
        return FileFormat.noOp();
    }

    @NonNull Collection<String> getPersistencePropertyNames();

    int UNKNOWN_PERSISTENCE_RANK = -1;

    String PERSISTENCE_PROPERTY_PREFIX = "sdmxdl.persistence";

    @StaticFactoryMethod
    static @NonNull Persistence noOp() {
        return NoOpPersistence.INSTANCE;
    }

    /**
     * Provides several persistences at once, alongside the regular ones.
     * Useful to bridge another service, such as a library offering many file formats.
     */
    @FunctionalInterface
    interface Batch {

        @NonNull Stream<Persistence> getProviders();
    }
}
