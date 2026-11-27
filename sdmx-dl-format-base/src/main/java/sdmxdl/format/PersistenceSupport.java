package sdmxdl.format;

import java.util.Collection;
import java.util.Collections;
import java.util.Map;
import lombok.NonNull;
import sdmxdl.DataSet;
import sdmxdl.HasPersistence;
import sdmxdl.MetaSet;
import sdmxdl.ext.FileFormat;
import sdmxdl.ext.FileFormatInfo;
import sdmxdl.ext.Persistence;
import sdmxdl.format.design.ServiceSupport;

@ServiceSupport
@lombok.Builder(toBuilder = true)
public final class PersistenceSupport implements Persistence {

    @lombok.NonNull private final String id;

    @lombok.Builder.Default
    private final int rank = UNKNOWN_PERSISTENCE_RANK;

    @lombok.Singular
    private final Map<Class<? extends HasPersistence>, FileFormatInfo> formatInfos;

    @lombok.NonNull @lombok.Builder.Default
    private final Factory factory = Persistence.noOp()::getFormat;

    @lombok.NonNull @lombok.Builder.Default
    private final DataFactory dataFactory = Persistence.noOp()::getDataFormat;

    @lombok.Singular
    private final Collection<String> properties;

    @Override
    public @NonNull String getPersistenceId() {
        return id;
    }

    @Override
    public int getPersistenceRank() {
        return rank;
    }

    @Override
    public @NonNull Map<Class<? extends HasPersistence>, FileFormatInfo> getFormatInfos() {
        return Collections.unmodifiableMap(formatInfos);
    }

    @Override
    public @NonNull <T extends HasPersistence> FileFormat<T> getFormat(
            @NonNull Class<T> type, @NonNull Map<String, String> properties) {
        return factory.create(type, properties);
    }

    @Override
    public @NonNull FileFormat<DataSet> getDataFormat(@NonNull MetaSet meta, @NonNull Map<String, String> properties) {
        return dataFactory.create(meta, properties);
    }

    @Override
    public @NonNull Collection<String> getPersistencePropertyNames() {
        return properties;
    }

    @FunctionalInterface
    public interface Factory {
        <T extends HasPersistence> @NonNull FileFormat<T> create(
                @NonNull Class<T> type, @NonNull Map<String, String> properties);
    }

    @FunctionalInterface
    public interface DataFactory {
        @NonNull FileFormat<DataSet> create(@NonNull MetaSet meta, @NonNull Map<String, String> properties);
    }
}
