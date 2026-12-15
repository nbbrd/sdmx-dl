package internal.sdmxdl;

import java.util.Collection;
import java.util.Collections;
import lombok.NonNull;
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
    public @NonNull Collection<String> getPersistencePropertyNames() {
        return Collections.emptyList();
    }
}
