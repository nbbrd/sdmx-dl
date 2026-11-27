package internal.sdmxdl;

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

public enum NoOpPersistence implements Persistence {
    INSTANCE;

    @Override
    public @NonNull String getPersistenceId() {
        return "NO_OP";
    }

    @Override
    public int getPersistenceRank() {
        return UNKNOWN_PERSISTENCE_RANK;
    }

    @Override
    public @NonNull Map<Class<? extends HasPersistence>, FileFormatInfo> getFormatInfos() {
        return Collections.emptyMap();
    }

    @Override
    public @NonNull <T extends HasPersistence> FileFormat<T> getFormat(
            @NonNull Class<T> type, @NonNull Map<String, String> properties) {
        return FileFormat.noOp();
    }

    @Override
    public @NonNull FileFormat<DataSet> getDataFormat(@NonNull MetaSet meta, @NonNull Map<String, String> properties) {
        return FileFormat.noOp();
    }

    @Override
    public @NonNull Collection<String> getPersistencePropertyNames() {
        return Collections.emptyList();
    }
}
