package sdmxdl.format;

import java.util.Collection;
import java.util.Map;
import lombok.NonNull;
import org.jspecify.annotations.Nullable;
import sdmxdl.DataRepository;
import sdmxdl.DataSet;
import sdmxdl.HasPersistence;
import sdmxdl.MetaSet;
import sdmxdl.ext.FileFormat;
import sdmxdl.ext.FileFormatInfo;
import sdmxdl.ext.Persistence;
import sdmxdl.format.design.ServiceSupport;
import sdmxdl.web.MonitorReports;
import sdmxdl.web.WebSources;

@ServiceSupport
@lombok.Builder(toBuilder = true)
public final class PersistenceSupport implements Persistence {

    @lombok.NonNull private final String id;

    @lombok.Builder.Default
    private final int rank = UNKNOWN_PERSISTENCE_RANK;

    private final @Nullable FileFormatInfo dataRepositoryFormatInfo;

    @lombok.NonNull @lombok.Builder.Default
    private final Factory<DataRepository> dataRepositoryFactory = ignore -> FileFormat.noOp();

    private final @Nullable FileFormatInfo monitorReportsFormatInfo;

    @lombok.NonNull @lombok.Builder.Default
    private final Factory<MonitorReports> monitorReportsFactory = ignore -> FileFormat.noOp();

    private final @Nullable FileFormatInfo webSourcesFormatInfo;

    @lombok.NonNull @lombok.Builder.Default
    private final Factory<WebSources> webSourcesFactory = ignore -> FileFormat.noOp();

    private final @Nullable FileFormatInfo dataSetFormatInfo;

    @lombok.NonNull @lombok.Builder.Default
    private final DataSetFactory dataSetFactory = (meta, properties) -> FileFormat.noOp();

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
    public @Nullable FileFormatInfo getDataRepositoryFormatInfoOrNull() {
        return dataRepositoryFormatInfo;
    }

    @Override
    public @NonNull FileFormat<DataRepository> getDataRepositoryFormat(@NonNull Map<String, String> properties) {
        return dataRepositoryFactory.create(properties);
    }

    @Override
    public @Nullable FileFormatInfo getMonitorReportsFormatInfoOrNull() {
        return monitorReportsFormatInfo;
    }

    @Override
    public @NonNull FileFormat<MonitorReports> getMonitorReportsFormat(@NonNull Map<String, String> properties) {
        return monitorReportsFactory.create(properties);
    }

    @Override
    public @Nullable FileFormatInfo getWebSourcesFormatInfoOrNull() {
        return webSourcesFormatInfo;
    }

    @Override
    public @NonNull FileFormat<WebSources> getWebSourcesFormat(@NonNull Map<String, String> properties) {
        return webSourcesFactory.create(properties);
    }

    @Override
    public @Nullable FileFormatInfo getDataSetFormatInfoOrNull() {
        return dataSetFormatInfo;
    }

    @Override
    public @NonNull FileFormat<DataSet> getDataSetFormat(
            @NonNull MetaSet meta, @NonNull Map<String, String> properties) {
        return dataSetFactory.create(meta, properties);
    }

    @Override
    public @NonNull Collection<String> getPersistencePropertyNames() {
        return properties;
    }

    @FunctionalInterface
    public interface Factory<T extends HasPersistence> {
        @NonNull FileFormat<T> create(@NonNull Map<String, String> properties);
    }

    @FunctionalInterface
    public interface DataSetFactory {
        @NonNull FileFormat<DataSet> create(@NonNull MetaSet meta, @NonNull Map<String, String> properties);
    }
}
