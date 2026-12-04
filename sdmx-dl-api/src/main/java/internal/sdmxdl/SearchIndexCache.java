package internal.sdmxdl;

import java.lang.ref.Reference;
import java.lang.ref.ReferenceQueue;
import java.lang.ref.WeakReference;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.function.Supplier;
import lombok.NonNull;
import nbbrd.design.ThreadSafe;
import sdmxdl.web.Search;

/**
 * Cache of search engines keyed by the identity of the data they index.
 *
 * <p>Keys are weakly referenced, so that an entry is dropped once its data is no longer used
 * elsewhere (typically when it is evicted from the caching layer of a connection). Keying by
 * identity avoids any staleness: new data, even if equal, always gets a new search engine.
 *
 * <p>The cached engines must not reference their key, otherwise the entry would never be dropped.
 */
@ThreadSafe
public final class SearchIndexCache {

    private final ConcurrentMap<IdentityKey, Search<?>> map = new ConcurrentHashMap<>();
    private final ReferenceQueue<Object> queue = new ReferenceQueue<>();

    /**
     * Gets the search engine of the given data, creating it if needed.
     *
     * @param key     the indexed data, compared by identity
     * @param factory a function that creates the search engine
     * @return a non-null search engine
     */
    @SuppressWarnings("unchecked")
    public <T> @NonNull Search<T> computeIfAbsent(@NonNull Object key, @NonNull Supplier<Search<T>> factory) {
        expungeStaleEntries();
        IdentityKey lookup = new IdentityKey(key, null);
        Search<?> result = map.get(lookup);
        if (result == null) {
            // built outside any lock so that slow builds of different keys don't block each other
            Search<T> created = factory.get();
            result = map.putIfAbsent(new IdentityKey(key, queue), created);
            if (result == null) {
                return created;
            }
        }
        return (Search<T>) result;
    }

    int size() {
        expungeStaleEntries();
        return map.size();
    }

    private void expungeStaleEntries() {
        Reference<?> ref;
        while ((ref = queue.poll()) != null) {
            map.remove(ref);
        }
    }

    private static final class IdentityKey extends WeakReference<Object> {

        private final int hash;

        IdentityKey(Object referent, ReferenceQueue<Object> queue) {
            super(referent, queue);
            this.hash = System.identityHashCode(referent);
        }

        @Override
        public int hashCode() {
            return hash;
        }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) return true;
            if (!(obj instanceof IdentityKey)) return false;
            Object referent = get();
            return referent != null && referent == ((IdentityKey) obj).get();
        }
    }
}
