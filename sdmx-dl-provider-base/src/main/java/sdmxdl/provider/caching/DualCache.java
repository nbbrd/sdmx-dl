package sdmxdl.provider.caching;

import java.time.Clock;
import java.util.function.Predicate;
import java.util.function.Supplier;
import lombok.NonNull;
import org.jspecify.annotations.Nullable;
import sdmxdl.HasExpiration;
import sdmxdl.ext.Cache;

@lombok.Builder
public final class DualCache<V extends HasExpiration> implements Cache<V> {

    private final @NonNull Cache<V> first;
    private final @NonNull Cache<V> second;
    private final @NonNull Clock clock;

    @lombok.Builder.Default
    private final @NonNull Predicate<@NonNull V> nullObjectPredicate = ignore -> false;

    @lombok.Builder.Default
    private final @NonNull Supplier<@Nullable V> nullObjectSupplier = () -> null;

    /**
     * Selects the keys handled by the first cache; the others only go to the second cache.
     */
    @lombok.Builder.Default
    private final @NonNull Predicate<@NonNull String> firstKeyPredicate = ignore -> true;

    @Override
    public @NonNull Clock getClock() {
        return clock;
    }

    @Override
    public @Nullable V get(@NonNull String key) {
        boolean useFirst = firstKeyPredicate.test(key);
        V result = useFirst ? first.get(key) : null;
        if (result == null) {
            result = second.get(key);
            if (result == null) {
                result = nullObjectSupplier.get();
            }
            if (result != null && useFirst) {
                first.put(key, result);
            }
        }
        return result != null && !nullObjectPredicate.test(result) ? result : null;
    }

    @Override
    public void put(@NonNull String key, @Nullable V value) {
        if (firstKeyPredicate.test(key)) {
            first.put(key, value);
        }
        second.put(key, value);
    }
}
