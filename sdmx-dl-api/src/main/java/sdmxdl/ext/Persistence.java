package sdmxdl.ext;

import internal.sdmxdl.NoOpPersistence;
import java.util.Collection;
import java.util.Map;
import lombok.NonNull;
import nbbrd.design.StaticFactoryMethod;
import nbbrd.design.ThreadSafe;
import nbbrd.service.Quantifier;
import nbbrd.service.ServiceDefinition;
import nbbrd.service.ServiceId;
import nbbrd.service.ServiceSorter;
import sdmxdl.DataSet;
import sdmxdl.HasPersistence;
import sdmxdl.MetaSet;

@ServiceDefinition(quantifier = Quantifier.MULTIPLE, loaderName = "internal.{{canonicalName}}Loader")
@ThreadSafe
public interface Persistence {

    @ServiceId(pattern = ServiceId.SCREAMING_SNAKE_CASE)
    @NonNull String getPersistenceId();

    @ServiceSorter(reverse = true)
    int getPersistenceRank();

    /**
     * Describes the formats supported by type, without requiring a structure.
     * An absent type is unsupported; every listed type supports parsing or formatting.
     * Each description must match the corresponding format, independently of the structure
     * and properties supplied when creating it. {@link DataSet} describes the format returned
     * by {@link #getDataFormat(MetaSet, Map)}.
     *
     * @return a non-null map with non-null keys and values
     */
    @NonNull Map<Class<? extends HasPersistence>, FileFormatInfo> getFormatInfos();

    /**
     * Gets the format of a self-contained type.
     * Data sets require a structure and are handled by {@link #getDataFormat(MetaSet, Map)} instead.
     *
     * @param type       a persistable type
     * @param properties per-call properties, overriding the system properties
     * @param <T>        the persistable type
     * @return a non-null format, {@link FileFormat#noOp()} if the type is not supported
     */
    @NonNull <T extends HasPersistence> FileFormat<T> getFormat(@NonNull Class<T> type, @NonNull Map<String, String> properties);

    /**
     * Gets the format of the data sets that follow a structure.
     * As in SDMX, the structure is kept apart from the data and is needed by some formats in both directions.
     *
     * @param meta       the flow and the structure of the data sets
     * @param properties per-call properties, overriding the system properties
     * @return a non-null format, {@link FileFormat#noOp()} if data sets are not supported
     */
    @NonNull FileFormat<DataSet> getDataFormat(@NonNull MetaSet meta, @NonNull Map<String, String> properties);

    @NonNull Collection<String> getPersistencePropertyNames();

    int UNKNOWN_PERSISTENCE_RANK = -1;

    String PERSISTENCE_PROPERTY_PREFIX = "sdmxdl.persistence";

    @StaticFactoryMethod
    static @NonNull Persistence noOp() {
        return NoOpPersistence.INSTANCE;
    }
}
